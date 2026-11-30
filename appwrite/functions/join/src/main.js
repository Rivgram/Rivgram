// Appwrite Function "joiner".
// Runs on the server when somebody creates a row in the `joins` table (a request to join a public chat or
// to join with a private invite link). It adds that person to the chat, so the owner's phone is not needed.
import crypto from 'node:crypto';

const DB = 'tg';

export default async ({ req, res, log, error }) => {
  const endpoint = process.env.APPWRITE_FUNCTION_API_ENDPOINT || 'https://fra.cloud.appwrite.io/v1';
  const project = process.env.APPWRITE_FUNCTION_PROJECT_ID;
  const key = req.headers['x-appwrite-key'];
  if (!key) {
    error('No dynamic API key: give the function the scopes for databases.');
    return res.json({ ok: false });
  }

  let legacy = false;
  const api = async (method, path, body) => {
    const r = await fetch(endpoint + path, {
      method,
      headers: { 'Content-Type': 'application/json', 'X-Appwrite-Project': project, 'X-Appwrite-Key': key },
      body: body ? JSON.stringify(body) : undefined,
    });
    const text = await r.text();
    let json = {};
    try { json = JSON.parse(text); } catch (e) { /* empty */ }
    return { ok: r.ok, status: r.status, json };
  };
  const rowPath = (table, id) => legacy
    ? `/databases/${DB}/collections/${table}/documents${id ? '/' + id : ''}`
    : `/tablesdb/${DB}/tables/${table}/rows${id ? '/' + id : ''}`;
  const row = async (method, table, id, body) => {
    let r = await api(method, rowPath(table, id), body);
    if (!legacy && r.status === 404 && r.json.type === 'general_route_not_found') {
      legacy = true;
      r = await api(method, rowPath(table, id), body);
    }
    return r;
  };

  // A private chat can only be joined with the secret code of its invite link.
  const validInvite = async (token, chatId) => {
    const id = 'p' + crypto.createHash('sha1').update('i|' + token).digest('hex').slice(0, 35);
    const r = await row('GET', 'invites', id);
    if (!r.ok || !r.json.blob) return false;
    try {
      const raw = Buffer.from(r.json.blob, 'base64');
      const k = crypto.createHash('sha256').update('k|' + token).digest().subarray(0, 16);
      const d = crypto.createDecipheriv('aes-128-gcm', k, raw.subarray(0, 12));
      d.setAuthTag(raw.subarray(raw.length - 16));
      const plain = Buffer.concat([d.update(raw.subarray(12, raw.length - 16)), d.final()]).toString('utf8');
      return JSON.parse(plain).chatId === chatId;
    } catch (e) {
      return false;
    }
  };

  const join = req.bodyJson || {};
  const chatId = join.chatId;
  const userId = join.userId;
  const joinId = join['$id'];
  if (!chatId || !userId) return res.json({ ok: false });
  const drop = () => (joinId ? row('DELETE', 'joins', joinId) : null);

  const chat = await row('GET', 'chats', chatId);
  if (!chat.ok) { await drop(); return res.json({ ok: false, why: 'no chat' }); }
  const c = chat.json;
  if ((c.members || []).includes(userId)) { await drop(); return res.json({ ok: true, why: 'already' }); }
  if ((c.banned || []).includes(userId)) { await drop(); return res.json({ ok: false, why: 'banned' }); }

  let allowed = c.isPublic === true;
  if (!allowed && join.proof) allowed = await validInvite(join.proof, chatId);
  if (!allowed) { await drop(); return res.json({ ok: false, why: 'not allowed' }); }

  for (let attempt = 0; attempt < 4; attempt++) {
    const cur = attempt === 0 ? c : (await row('GET', 'chats', chatId)).json;
    const members = Array.from(new Set([...(cur.members || []), userId]));
    const perms = Array.from(new Set([...(cur['$permissions'] || []), `read("user:${userId}")`]));
    const up = await row('PATCH', 'chats', chatId, { data: { members }, permissions: perms });
    if (!up.ok) { error('update failed ' + up.status); continue; }
    const check = await row('GET', 'chats', chatId);
    if (check.ok && (check.json.members || []).includes(userId)) break;
  }
  await drop();
  log('added ' + userId + ' to ' + chatId);
  return res.json({ ok: true });
};
