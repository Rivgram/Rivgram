#!/usr/bin/env python3
"""
Sets variables of the moderator function (secrets stay on the server).

    export APPWRITE_API_KEY="<server key>"
    python3 appwrite/set_vars.py ADMIN_IDS=id1,id2 AI_API_KEY=... AI_MODEL=gpt-6-luna AI_SAMPLE=0.15

ADMIN_IDS  account ids that get notices about reports (Settings > Account ID in the app)
AI_API_KEY key of the model gateway (the model then checks suspicious messages for scam, spam and abuse)
AI_MODEL   model name (default gpt-6-luna)
AI_BASE    OpenAI-compatible base url (default https://coarena.ai/api/v1)
AI_SAMPLE  share of ordinary long messages that are also checked (default 0.15)
"""
import json, os, sys, urllib.request, urllib.error

ENDPOINT = os.environ.get("APPWRITE_ENDPOINT", "https://fra.cloud.appwrite.io/v1").rstrip("/")
PROJECT = os.environ.get("APPWRITE_PROJECT_ID", "6b0d2ad700371b8dcb6b")
KEY = os.environ.get("APPWRITE_API_KEY", "")
if not KEY or len(sys.argv) < 2:
    sys.exit("Usage: APPWRITE_API_KEY=... python3 appwrite/set_vars.py NAME=value [NAME=value ...]")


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


for arg in sys.argv[1:]:
    k, _, v = arg.partition("=")
    st, res = api("POST", "/functions/moderator/variables", {"key": k, "value": v})
    if st == 409:
        st, lst = api("GET", "/functions/moderator/variables")
        for x in lst.get("variables", []):
            if x.get("key") == k:
                st, res = api("PUT", "/functions/moderator/variables/%s" % x["$id"], {"key": k, "value": v})
    print(k, "->", "set" if st in (200, 201) else (st, res.get("message")))
