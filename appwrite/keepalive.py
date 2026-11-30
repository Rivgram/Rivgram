#!/usr/bin/env python3
"""
Keeps a free Appwrite project awake: reads and writes a row every run (Appwrite pauses free projects after
7 days without activity). Run it from a schedule (see .github/workflows/appwrite-keepalive.yml).
Needs APPWRITE_API_KEY (+ optional APPWRITE_ENDPOINT, APPWRITE_PROJECT_ID).
"""
import json, os, sys, time, urllib.request, urllib.error

ENDPOINT = os.environ.get("APPWRITE_ENDPOINT", "https://fra.cloud.appwrite.io/v1").rstrip("/")
PROJECT = os.environ.get("APPWRITE_PROJECT_ID", "6b0d2ad700371b8dcb6b")
KEY = os.environ.get("APPWRITE_API_KEY", "")
if not KEY:
    sys.exit("APPWRITE_API_KEY is missing")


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


base = "/tablesdb/tg/tables/activity/rows"
st, _ = api("GET", base + "?queries[]=" + json.dumps({"method": "limit", "values": [1]}))
if st == 404:
    base = "/databases/tg/collections/activity/documents"
    st, _ = api("GET", base + "?queries[]=" + json.dumps({"method": "limit", "values": [1]}))
print("read:", st)
data = {"chatId": "keepalive", "userId": "keepalive", "name": "keepalive", "act": "", "ts": int(time.time() * 1000)}
idkey = "documentId" if "collections" in base else "rowId"
st, _ = api("PATCH", base + "/keepalive", {"data": data})
if st == 404:
    st, _ = api("POST", base, {idkey: "keepalive", "data": data})
print("write:", st)
sys.exit(0 if st in (200, 201) else 1)
