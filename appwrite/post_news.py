#!/usr/bin/env python3
"""
Sends a news message to everybody: it arrives in the "Rivgram" bot chat as a notification.

    export APPWRITE_API_KEY="<server key with databases scopes>"
    python3 appwrite/post_news.py "Title" "Text of the news"
"""
import json, os, sys, time, uuid, urllib.request, urllib.error

ENDPOINT = os.environ.get("APPWRITE_ENDPOINT", "https://fra.cloud.appwrite.io/v1").rstrip("/")
PROJECT = os.environ.get("APPWRITE_PROJECT_ID", "6b0d2ad700371b8dcb6b")
KEY = os.environ.get("APPWRITE_API_KEY", "")
if not KEY or len(sys.argv) < 2:
    sys.exit('Usage: APPWRITE_API_KEY=... python3 appwrite/post_news.py "Title" "Text"')
title = sys.argv[1]
text = sys.argv[2] if len(sys.argv) > 2 else ""


def api(path, body):
    req = urllib.request.Request(ENDPOINT + path, data=json.dumps(body).encode(), method="POST")
    req.add_header("X-Appwrite-Project", PROJECT)
    req.add_header("X-Appwrite-Key", KEY)
    req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            return r.status, r.read().decode()
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode()


data = {"title": title[:128], "text": text[:2000], "ts": int(time.time() * 1000)}
rid = uuid.uuid4().hex
st, res = api("/tablesdb/tg/tables/news/rows", {"rowId": rid, "data": data})
if st == 404:
    st, res = api("/databases/tg/collections/news/documents", {"documentId": rid, "data": data})
print(st, "sent" if st in (200, 201) else res)
