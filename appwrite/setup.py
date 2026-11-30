#!/usr/bin/env python3
"""
One-time setup of the Appwrite backend for the messenger (database tg, 4 tables, bucket media).

    export APPWRITE_API_KEY="<a server API key with databases + storage scopes>"
    python3 appwrite/setup.py

The key stays on your computer. NEVER put it into the Android app. Safe to run again: existing things are skipped.
"""
import json, os, sys, time, urllib.request, urllib.error

ENDPOINT = os.environ.get("APPWRITE_ENDPOINT", "https://fra.cloud.appwrite.io/v1").rstrip("/")
PROJECT = os.environ.get("APPWRITE_PROJECT_ID", "6b0d2ad700371b8dcb6b")
KEY = os.environ.get("APPWRITE_API_KEY", "")
DB = "tg"
BUCKET = "media"

if not KEY:
    sys.exit("Set the environment variable APPWRITE_API_KEY first.")


def api(method, path, body=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(ENDPOINT + path, data=data, method=method)
    req.add_header("X-Appwrite-Project", PROJECT)
    req.add_header("X-Appwrite-Key", KEY)
    req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            txt = r.read().decode()
            return r.status, (json.loads(txt) if txt else {})
    except urllib.error.HTTPError as e:
        txt = e.read().decode()
        try:
            return e.code, json.loads(txt)
        except Exception:
            return e.code, {"message": txt}


LEGACY = False
st, res = api("POST", "/tablesdb", {"databaseId": DB, "name": "Messenger"})
if st == 404 and res.get("type") == "general_route_not_found":
    LEGACY = True
    st, res = api("POST", "/databases", {"databaseId": DB, "name": "Messenger"})
if st not in (200, 201, 409):
    sys.exit("Cannot create the database: %s %s" % (st, res.get("message")))
print("database:", "ready" if st in (200, 201, 409) else st, "(legacy API)" if LEGACY else "(TablesDB)")

T = "/databases/%s/collections" % DB if LEGACY else "/tablesdb/%s/tables" % DB
COL = "attributes" if LEGACY else "columns"

TABLES = {
    "users": {
        "cols": [("name", "string", 64, True), ("username", "string", 40, False), ("bio", "string", 256, False),
                 ("emoji", "string", 16, False), ("lastSeen", "integer", 0, False), ("online", "boolean", 0, False),
                 ("avatar", "string", 40, False)],
        "idx": [("by_username", ["username"]), ("by_name", ["name"])],
    },
    "chats": {
        "cols": [("type", "string", 12, True), ("title", "string", 128, False), ("description", "string", 512, False),
                 ("ownerId", "string", 40, True), ("members", "string[]", 40, True), ("link", "string", 80, False),
                 ("isPublic", "boolean", 0, False), ("created", "integer", 0, False),
                 ("admins", "string", 3000, False), ("perms", "string", 600, False),
                 ("banned", "string[]", 40, False), ("avatar", "string", 40, False)],
        "idx": [("by_members", ["members"]), ("by_title", ["title"]), ("by_link", ["link"])],
    },
    "invites": {
        "cols": [("blob", "string", 1200, True)],
        "idx": [],
    },
    "joins": {
        "cols": [("chatId", "string", 40, True), ("userId", "string", 40, True), ("name", "string", 64, False), ("proof", "string", 64, False)],
        "idx": [("by_chat", ["chatId"])],
    },
    "messages": {
        "cols": [("chatId", "string", 40, True), ("senderId", "string", 40, True), ("senderName", "string", 64, False),
                 ("text", "string", 4000, False), ("kind", "string", 16, False), ("fileId", "string", 40, False),
                 ("ext", "string", 10, False), ("extra", "string", 1500, False), ("replyTo", "string", 40, False),
                 ("fwd", "string", 80, False), ("reactions", "string", 1500, False), ("readBy", "string[]", 40, False),
                 ("ts", "integer", 0, True), ("edited", "boolean", 0, False), ("pinned", "boolean", 0, False)],
        "idx": [("by_chat_ts", ["chatId", "ts"]), ("by_sender_ts", ["senderId", "ts"])],
    },
    "reports": {
        "cols": [("reporterId", "string", 40, True), ("reporterName", "string", 64, False), ("targetId", "string", 40, True),
                 ("targetName", "string", 64, False), ("chatId", "string", 40, False), ("chatTitle", "string", 64, False),
                 ("messageId", "string", 40, False), ("text", "string", 320, False), ("reason", "string", 16, False),
                 ("ts", "integer", 0, True)],
        "idx": [("by_target", ["targetId", "ts"]), ("by_pair", ["reporterId", "targetId"])],
    },
    "notices": {
        "cols": [("userId", "string", 40, True), ("kind", "string", 12, False), ("code", "string", 16, False),
                 ("name", "string", 64, False), ("ref", "string", 40, False), ("count", "integer", 0, False),
                 ("secs", "integer", 0, False), ("until", "integer", 0, False), ("text", "string", 600, False),
                 ("ts", "integer", 0, True)],
        "idx": [("by_user", ["userId", "ts"])],
    },
    "sanctions": {
        "perms": [],
        "cols": [("userId", "string", 40, True), ("kind", "string", 12, False), ("until", "integer", 0, True),
                 ("reason", "string", 16, False), ("ts", "integer", 0, True)],
        "idx": [("by_user", ["userId", "until"])],
    },
    "news": {
        "perms": ['read("users")'],
        "rowsec": False,
        "cols": [("title", "string", 128, True), ("text", "string", 2000, True), ("ts", "integer", 0, True)],
        "idx": [("by_ts", ["ts"])],
    },
    "activity": {
        "cols": [("chatId", "string", 40, True), ("userId", "string", 40, True), ("name", "string", 64, False),
                 ("act", "string", 12, False), ("ts", "integer", 0, False)],
        "idx": [],
    },
}

for table, spec in TABLES.items():
    body = {("collectionId" if LEGACY else "tableId"): table, "name": table,
            "permissions": spec.get("perms", ['create("users")']), ("documentSecurity" if LEGACY else "rowSecurity"): spec.get("rowsec", True)}
    st, res = api("POST", T, body)
    print("table", table, "->", "created" if st in (200, 201) else ("exists" if st == 409 else (st, res.get("message"))))
    if st not in (200, 201, 409):
        sys.exit(1)
    for key, typ, size, required in spec["cols"]:
        arr = typ.endswith("[]")
        base = typ.rstrip("[]")
        payload = {"key": key, "required": required}
        if arr:
            payload["array"] = True
        if base == "string":
            payload["size"] = size
        st, res = api("POST", "%s/%s/%s/%s" % (T, table, COL, base), payload)
        if st not in (200, 201, 202, 409):
            print("  column", key, "FAILED", st, res.get("message"))

# wait until all columns are available, then create indexes
for table, spec in TABLES.items():
    for _ in range(60):
        st, res = api("GET", "%s/%s/%s" % (T, table, COL))
        items = res.get(COL, [])
        if items and all(i.get("status") == "available" for i in items):
            break
        time.sleep(2)
    for key, cols in spec["idx"]:
        payload = {"key": key, "type": "key", ("attributes" if LEGACY else "columns"): cols}
        st, res = api("POST", "%s/%s/indexes" % (T, table), payload)
        print("index", table, key, "->", "ok" if st in (200, 201, 202) else ("exists" if st == 409 else (st, res.get("message"))))

st, res = api("POST", "/storage/buckets", {
    "bucketId": BUCKET, "name": "media", "permissions": ['create("users")'], "fileSecurity": True,
    "maximumFileSize": 50000000, "enabled": True})
print("bucket media ->", "created" if st in (200, 201) else ("exists" if st == 409 else (st, res.get("message"))))

# ---- server functions: joiner (accepts join requests) and moderator (spam, reports, notices)
import io, tarfile, uuid
HERE = os.path.dirname(os.path.abspath(__file__))
SCOPES = ["databases.read", "databases.write", "collections.read", "collections.write", "documents.read", "documents.write",
          "tables.read", "tables.write", "rows.read", "rows.write"]


def deploy(fn, name, folder, events, schedule=""):
    created = False
    st, res = 0, {}
    for rt in ("node-22", "node-20.0", "node-18.0"):
        for ev in (events, events[1::2]):
            st, res = api("POST", "/functions", {"functionId": fn, "name": name, "runtime": rt, "execute": [],
                                                 "events": ev, "schedule": schedule, "timeout": 30, "enabled": True, "logging": True,
                                                 "entrypoint": "src/main.js", "commands": "", "scopes": SCOPES})
            if st in (200, 201, 409):
                created = True
                break
        if created:
            break
    print("function", fn, "->", "ready" if created else (st, res.get("message")))
    if not created:
        return
    fdir = os.path.join(HERE, "functions", folder)
    buf = io.BytesIO()
    with tarfile.open(fileobj=buf, mode="w:gz") as tar:
        tar.add(os.path.join(fdir, "package.json"), arcname="package.json")
        tar.add(os.path.join(fdir, "src", "main.js"), arcname="src/main.js")
    boundary = uuid.uuid4().hex
    parts = []
    for k, v in (("entrypoint", "src/main.js"), ("commands", ""), ("activate", "true")):
        parts.append(('--%s\r\nContent-Disposition: form-data; name="%s"\r\n\r\n%s\r\n' % (boundary, k, v)).encode())
    parts.append(('--%s\r\nContent-Disposition: form-data; name="code"; filename="code.tar.gz"\r\nContent-Type: application/gzip\r\n\r\n' % boundary).encode() + buf.getvalue() + b"\r\n")
    parts.append(("--%s--\r\n" % boundary).encode())
    req = urllib.request.Request(ENDPOINT + "/functions/%s/deployments" % fn, data=b"".join(parts), method="POST")
    req.add_header("X-Appwrite-Project", PROJECT)
    req.add_header("X-Appwrite-Key", KEY)
    req.add_header("Content-Type", "multipart/form-data; boundary=" + boundary)
    try:
        with urllib.request.urlopen(req, timeout=120) as r:
            dep = json.loads(r.read().decode())
        print("  deployment uploaded:", dep.get("$id"))
        for _ in range(60):
            st, d = api("GET", "/functions/%s/deployments/%s" % (fn, dep.get("$id")))
            if d.get("status") in ("ready", "failed"):
                print("  deployment status:", d.get("status"))
                break
            time.sleep(3)
    except urllib.error.HTTPError as e:
        print("  deployment failed:", e.code, e.read().decode()[:300])
        print("  Deploy it by hand: appwrite/functions/%s (entrypoint src/main.js, runtime Node)." % folder)


deploy("joiner", "Join requests", "join",
       ["databases.tg.tables.joins.rows.*.create", "databases.tg.collections.joins.documents.*.create"])
deploy("moderator", "Moderator", "moderator",
       ["databases.tg.tables.messages.rows.*.create", "databases.tg.collections.messages.documents.*.create",
        "databases.tg.tables.reports.rows.*.create", "databases.tg.collections.reports.documents.*.create"])

deploy("janitor", "Janitor", "janitor", [], "0 3 * * *")


def setvar(fn, key, value):
    st, res = api("POST", "/functions/%s/variables" % fn, {"key": key, "value": value})
    if st == 409:
        st, lst = api("GET", "/functions/%s/variables" % fn)
        for v in lst.get("variables", []):
            if v.get("key") == key:
                st, res = api("PUT", "/functions/%s/variables/%s" % (fn, v["$id"]), {"key": key, "value": value})
    print("variable", fn, key, "->", "set" if st in (200, 201) else (st, res.get("message")))


ai_key = os.environ.get("COARENA_API_KEY", "").strip()
if ai_key:
    setvar("moderator", "AI_API_KEY", ai_key)
    setvar("moderator", "AI_MODEL", os.environ.get("RIVGRAM_AI_MODEL", "gpt-6-luna"))
else:
    print("AI moderation: off. Set COARENA_API_KEY and run setup.py again (or python3 appwrite/set_vars.py AI_API_KEY=...).")

admin_ids = os.environ.get("RIVGRAM_ADMIN_IDS", "").strip()
if admin_ids:
    st, res = api("POST", "/functions/moderator/variables", {"key": "ADMIN_IDS", "value": admin_ids})
    if st == 409:
        st, lst = api("GET", "/functions/moderator/variables")
        for v in lst.get("variables", []):
            if v.get("key") == "ADMIN_IDS":
                st, res = api("PUT", "/functions/moderator/variables/%s" % v["$id"], {"key": "ADMIN_IDS", "value": admin_ids})
    print("admins ->", "set" if st in (200, 201) else (st, res.get("message")))
else:
    print("admins: not set. Run: RIVGRAM_ADMIN_IDS=<your account id> python3 appwrite/set_admins.py  (Settings > Account ID in the app)")

print("\nDone. Open the app: it connects by itself. Now you can revoke or restrict this API key in the Appwrite console.")
