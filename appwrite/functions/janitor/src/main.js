// Appwrite Function "janitor": runs every night and removes old service rows, so that the tables stay small and fast.
//   activity (typing marks) > 1 day, joins > 1 day, sanctions > 2 days, reports > 7 days, notices > 30 days.
const DB = 'tg';
const DAY = 24 * 60 * 60 * 1000;
const JOBS = [['activity', 1], ['joins', 1], ['sanctions', 2], ['reports', 7], ['notices', 30]];

export default async ({ req, res, log, error }) => {
  const endpoint = process.env.APPWRITE_FUNCTION_API_ENDPOINT || 'https://fra.cloud.appwrite.io/v1';
  const project = process.env.APPWRITE_FUNCTION_PROJECT_ID;
  const key = req.headers['x-appwrite-key'];
  if (!key) { error('No dynamic API key'); return res.json({ ok: false }); }
  const api = async (method, path) => {
    const r = await fetch(endpoint + path, { method, headers: { 'Content-Type': 'application/json', 'X-Appwrite-Project': project, 'X-Appwrite-Key': key } });
    const t = await r.text();
    let json = {};
    try { json = JSON.parse(t); } catch (e) { /* empty */ }
    return { ok: r.ok, status: r.status, json };
  };
  const probe = await api('GET', `/tablesdb/${DB}`);
  const legacy = !probe.ok && probe.json.type === 'general_route_not_found';
  const base = (t) => (legacy ? `/databases/${DB}/collections/${t}/documents` : `/tablesdb/${DB}/tables/${t}/rows`);
  let removed = 0;
  for (const [table, days] of JOBS) {
    const cutoff = new Date(Date.now() - days * DAY).toISOString();
    for (let page = 0; page < 5; page++) {
      const sp = new URLSearchParams();
      sp.append('queries[]', JSON.stringify({ method: 'lessThan', attribute: '$createdAt', column: '$createdAt', values: [cutoff] }));
      sp.append('queries[]', JSON.stringify({ method: 'limit', values: [100] }));
      const r = await api('GET', base(table) + '?' + sp.toString());
      const rows = r.ok ? (r.json[legacy ? 'documents' : 'rows'] || []) : [];
      if (!rows.length) break;
      for (let i = 0; i < rows.length; i += 10) {
        await Promise.all(rows.slice(i, i + 10).map((x) => api('DELETE', base(table) + '/' + x['$id'])));
      }
      removed += rows.length;
      if (rows.length < 100) break;
    }
  }
  log('janitor removed ' + removed + ' rows');
  return res.json({ ok: true, removed });
};
