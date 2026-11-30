#!/usr/bin/env python3
"""
Tells the moderator function who the admins are: they get bot notices about reports and auto-moderation.

    export APPWRITE_API_KEY="<server key>"
    python3 appwrite/set_admins.py "<account id>,<another id>"

Your account id is in the app: Settings > Account ID (tap to copy).
"""
import json, os, sys, urllib.request, urllib.error

ENDPOINT = os.environ.get("APPWRITE_ENDPOINT", "https://fra.cloud.appwrite.io/v1").rstrip("/")
PROJECT = os.environ.get("APPWRITE_PROJECT_ID", "6b0d2ad700371b8dcb6b")
KEY = os.environ.get("APPWRITE_API_KEY", "")
if not KEY or len(sys.argv) < 2:
    sys.exit('Usage: APPWRITE_API_KEY=... python3 appwrite/set_admins.py "id1,id2"')
ids = sys.argv[1]


def api(method, path, body=None):
    req = urllib.request.Request(ENDPOINT + path, data=json.dumps(body).encode() if body is not None else None, method=method)
    req.add_header("X-Appwrite-Project", PROJECT)
    req.add_header("X-Appwrite-Key", KEY)
    req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            t = r.read().decode()
            return r.status, (json.loads(t) if t else {})
    except urllib.error.HTTPError as e:
        t = e.read().decode()
        try:
            return e.code, json.loads(t)
        except Exception:
            return e.code, {"message": t}


st, res = api("POST", "/functions/moderator/variables", {"key": "ADMIN_IDS", "value": ids})
if st == 409:
    st, lst = api("GET", "/functions/moderator/variables")
    for v in lst.get("variables", []):
        if v.get("key") == "ADMIN_IDS":
            st, res = api("PUT", "/functions/moderator/variables/%s" % v["$id"], {"key": "ADMIN_IDS", "value": ids})
print("admins ->", "set" if st in (200, 201) else (st, res.get("message")))
