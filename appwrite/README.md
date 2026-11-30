# Online backend (Appwrite)

The app talks to Appwrite Cloud (Frankfurt). The project id and endpoint are in `Config.kt` (they are public by design).
The secret server key is **not** in the app and must never be: it is used only by the scripts in this folder.

1. Create a server API key in the Appwrite console (Project > Overview > API keys) with Databases and Storage scopes (read and write for everything).
2. On your computer: `export APPWRITE_API_KEY=...` then `python3 appwrite/setup.py` (creates database `tg`, tables `users`, `chats`, `messages`, `activity`, bucket `media`).
3. Start the app, press "Start Messaging". It signs in anonymously (no registration yet) and appears in search by name or @username.
4. Keep the free project awake: push this repo to GitHub, add the secret `APPWRITE_API_KEY`, the workflow `.github/workflows/appwrite-keepalive.yml` runs every 3 days. (Appwrite pauses Free projects with no activity for 7 days; a paid plan is the only guarantee.)
5. The key was shared in a chat once: revoke it in the console after step 2 and create a new one only for keepalive (Databases scopes only).

Security notes (MVP): chat members can edit each other's messages through the API (needed for read receipts and reactions); anonymous accounts are tied to the phone (reinstall = new account) until registration is added.

## Join requests without the owner's phone
`setup.py` also creates and deploys the server function `joiner` (folder `functions/join`). When somebody taps JOIN or opens a private invite link, the function adds them to the chat within seconds, even if the owner is offline: public chats are always open, private ones only with a valid secret invite code. If the automatic deployment fails, create a function in the console (Node runtime, entrypoint `src/main.js`, event "row created in table joins", scopes for databases) and upload the folder.
