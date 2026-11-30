# Rivgram 1.0.0 beta

Open in Android Studio (Hedgehog or newer), sync Gradle, Build > Build APK.

## What's new
- Real group and channel screens: info page (blue header, description, invite link, notifications, members), edit page (name, description, type, discussion, sign messages, administrators, removed users, recent actions), permissions page (8 member toggles + slow mode), admin rights page (5 functions + custom title + dismiss).
- 5 admin functions: Change info, Delete messages, Ban users, Invite via link, Pin messages.
- Group "Beta": 5 members (Merlin owner, Alice admin "Moderator", Bob, Carol, Dave). Channels: Beta News, Updates.
- Pinned messages bar, edit / delete / copy / pin on long-press, channel posts with views and optional signature, service messages, read-only channel for subscribers (Mute button).
- Beta tool: chat menu (three dots) > "Beta: view as..." switches between Owner, Admin and Member to test rights, permissions and slow mode.
- Side menu keeps only New Group, New Channel, Settings, Night Mode.
- v1.3: data is saved to disk (state.json in app storage) after each message and when a screen pauses; it survives restarts.
- v1.3: photos from the gallery (copied into app storage), stickers (emoji panel), link previews (host + URL card, tap opens the browser).
- v1.3: member permissions are enforced: send messages, media, stickers, link previews, slow mode. Owner and admins are exempt. Test via chat menu > "Beta: view as...".
- v1.3: service messages no longer show in the chat list; new chats start empty.
- Not included: polls, GIFs, voice messages, real delivery between phones (server comes next).

## v1.4 fixes
- No crash when a chat was deleted and an old screen is restored.
- Removed a risky onNewIntent override that could break the build.
- Night mode is remembered between launches.
- Photos are copied in a background thread (no UI freeze on large files).
- Only admins can clear history in groups and channels.
- Members with the "Change group info" permission can edit name/description only, not admin tools or chat type.
- Muted chats show a bell icon in the list.

## v1.5 security fixes
- Cloud/adb backup disabled (chats and photos no longer leave the phone through backups). Cleartext traffic off.
- Private invite links are now random 16-character tokens (were guessable: name + number).
- Photos are only read/deleted inside the app's own media folder (a tampered state file can no longer point at other files).
- Image decoding is bounded in both width and height (no memory blow-up on huge images).
- State file is written atomically and a corrupt file is kept as state.json.bad instead of being wiped.
- Input length limits: messages 4096, names 64, descriptions 255.
- "Beta: view as..." role switcher is visible only in debug builds.
- Permissions screen needs "Ban users"; adding members needs "Invite via link" (or the group permission).
- Release builds are minified and shrunk.

## Known limits (need the server)
- Roles and permissions are enforced on the phone only. The server must re-check every action.
- state.json is not encrypted (it is private to the app, but readable on a rooted phone).

## v1.6 profile, settings, user info
- Settings screen (side menu > Settings, or tap the header in the menu): blue header with photo/initial and camera button; Info (name, phone, username, bio, all editable); Notifications and sound, Privacy and security, Chat background (6 colors, applied to chats), Text size, Animations, Night mode.
- User info screen (tap a member in a group/channel, or the header of a private chat): avatar, name, last seen, message button, phone, username, bio, notifications switch, groups in common, photos and links counts. Long-press a member still opens admin actions.
- Private chats: start one from the user screen (message button). They show in the list once they have messages.
- No call button, no secret chat.


## v1.7
- Russian and English interface. Settings > Language switches and restarts the app. Default follows the phone language. (Texts live in code through tr(); Russian dictionary is in Lang.kt. Seed chat names and the activity log stay in English.)
- Files (any type, 50 MB limit), audio files and voice messages (tap the mic when the input is empty, tap again to send). Audio plays inside the chat, files open in other apps.
- Shared content shows real counts: Groups in common, Photos, Files, Links, Audio files, Voice messages. Group/channel info tabs Media / Files / Links list the real items.
- Plain icons without background (like Telegram) in settings, privacy, shared content and the message box (mic / send).
- New permission: RECORD_AUDIO (asked only when you record a voice message).
- Not included: calls, secret chats (server needed / removed on request), delivery between phones.

## v1.8 Telegram look
- Chat list like Telegram: blue toolbar (menu, title, search), rows with round avatar, bold title, time, green tick on your last message, preview line with the sender name in blue (groups), bell-off icon for muted chats, thin dividers. Tabs All/Groups/Channels/Bots removed.
- Side menu like Telegram: blue header (photo, name, phone, moon button for night mode), then New Group, New Channel, Saved Messages, Settings. Removed items stay removed.
- Saved Messages: a chat with yourself.
- Chat header: avatar, name and status; tap it to open the group, channel or user page.
- No emoji in the UI: titles are plain, and the eye, pin, photo, file, audio and mic markers are drawn icons. (Only stickers use emoji, by design.)
- Settings like Telegram: Info (Phone, Username, Bio), then Notifications and Sounds, Privacy and Security, Chat Settings (text size, animations, night mode), Chat Background, Language. Three-dot menu: Edit name.
- User page: three-dot menu with Clear history.

## v1.9
- New Group / New Channel are full screens: group = pick members, then name and photo; channel = name, photo and description, then type (public link or private invite link), then subscribers. Round blue button moves to the next step.
- Edit profile screen (photo, name, bio with counter, username, phone). Three-dot menu in Settings.
- Language screen (list with native and English names, tick on the current one). Chat Background screen (live preview, 9 presets, your own photo). Chat Settings like Telegram (text size slider with preview, wallpaper, message corners, day/night).
- Settings like Telegram: Account, then Notifications and Sounds, Privacy and Security, Data and Storage (real disk usage), Chat Settings, Language, Help.
- Message bar like Telegram: smiley on the left opens an emoji panel (tap to insert, backspace key, Emoji / Stickers tabs; the smiley turns into a keyboard icon), paperclip opens a sheet with Gallery / File / Audio, mic or send on the right.
- Chat list: pinned chats (long press), mute, archive (Archived Chats row), delete; sorted by pinned and latest activity.
- Group and channel photos.

## v2.0 iOS emoji
- app/src/main/assets/fonts/emoji.ttf is the iOS 26.4 color emoji font (from Magisk_iOS_Emoji_26.4.zip). Any text that contains an emoji gets this font: messages, input field, chat list, profile, groups, channels, bio, titles. Latin text keeps the normal system font.
- Emoji picker with categories (Recent, Smileys, People, Animals and Nature, Food and Drink, Activities, Travel and Places, Objects, Symbols, Flags: about 1500 emoji and 221 flags, only those that exist in the font). Icons on top jump to a section. Recent emoji are remembered.
- NOTE: these emoji are Apple's artwork. Fine for a private build on your own phone; do not publish the app (Play Store etc.) with this font inside.
- The font file is 35 MB, so the APK grows by about that much.

## v2.1
- Deleting messages: long press selects (more messages by tapping), the top bar shows count and Copy / Pin / Edit / Delete. Delete is instant and shows "Message deleted  UNDO" for 5 seconds (no confirmation window). Same for deleting chats from the list.
- Music: audio files and voice messages keep playing when you leave the chat. A thin player strip (play/pause, title, time, progress, close) sits under the toolbar on every screen; a notification with a Stop button keeps it alive in the background (foreground service).
- Video (beta): attach > Video (up to 100 MB), preview with play button, full-screen player (VideoActivity). Videos count in shared content.
- Stickers: the old emoji stickers are gone. Settings > Stickers: make your own from a photo (square / rounded / circle, optional caption), packs, send a sticker, share a whole pack as a card, take a pack someone sent (ADD STICKERS), save a sticker from a chat (tap it). The Stickers tab of the message panel shows your packs.

## v2.2
- Android 13+: the app asks once for notification permission (needed for the player's Stop button). Notifications screen shows "Allow notifications" when they are off.
- Full-screen photos: tap a photo in a chat; swipe between the photos of the chat, pinch or double-tap to zoom, pan when zoomed. Caption and counter shown.
- Forward: select messages, tap the arrow, pick a chat. Messages (text, photos, video, files, voice, sticker packs) are copied with a "Forwarded from" line.
- Editing happens in the message field like Telegram: a bar "Edit message" shows the original, the button turns into a check, back or X cancels.
- Image cache is now sized by memory (not by item count).

## v2.3 GIFs (GIPHY)
- The message panel has a third tab, GIF: search field, categories (Trending + GIPHY categories) and an endless grid. Tap a GIF to send it; it is saved into the chat as a message (animated on Android 9+, a still picture on older phones).
- The GIPHY API key is in app/src/main/java/com/example/telegramclone/Config.kt (GIPHY_API_KEY). Keep it there; Giphy.kt reads it for /v1/gifs/trending, /search and /categories, and fires GIPHY's analytics pings (onclick / onsent) with a random customer id.
- "Powered by GIPHY" is shown in the tab, as GIPHY's guidelines ask. A beta key allows about 100 requests per hour; when it runs out the tab says so.
- New permission: INTERNET (only api.giphy.com and *.giphy.com media are contacted). GIF cache is limited to about 60 MB; Data and Storage can clear it.
- The key is inside the app, so anyone who gets the APK can read it. Do not publish the APK with a key you want to keep private.

## v2.4
- Long press on a message opens a Telegram-style popup next to it: reactions row, then Reply, Copy, Forward, Pin, Edit, Delete, Select. Replies show a quote in the bubble and a reply bar above the input. A reaction is shown by the time.
- Audio and voice messages show bars (waveform). The played part is coloured, tap the bars to jump. Voice messages store the real loudness while recording. The mini player has jumping bars while music plays.
- Pencil button: tap and it turns into a cross while "New Group" and "New Channel" fly out with an animation (dimmed background). Back or a tap outside closes it.
- Emoji status: Edit profile > Emoji status. Shown next to your name in the profile and the side menu.
- Plain system dialogs were replaced with bottom sheets (slide up, icons): chat menu, member actions, pick lists, choices, text input, confirmations, add members, emoji status.

## v2.5
- Read receipts: one tick = sent, two blue ticks = read; in bubbles and in the chat list (not in channels and Saved Messages).
- "typing..." with animated dots in the chat header and in the chat list; "sending a photo / a video / music / a file", "recording a voice message". In groups with names: "Anna is typing", "Anna, Bob are typing", "Anna, Bob and 2 more are sending photos".
- Without a server nobody else can type or read, so Chat Settings > "Simulate other users (beta)" (on by default) makes sent messages turn read after a moment and adds "Beta: show activity..." to the chat menu to test the animations. Presence.set(chatId, name, Act, ms) is the hook for the server.
- Profile (Settings): name, phone, username, bio (live counter) and emoji status are edited in bottom sheets with checks (error line, shake); photo button opens a sheet (choose / remove).
- System toasts were replaced by a rounded bar at the top of the screen.

## v2.6
- Online status: a green dot on the avatar (chat list, chat header, member lists) when the person is online, no dot when not. Status text like Telegram: "online", "last seen just now", "last seen 12 minutes ago", "last seen today at 14:30", "last seen yesterday at 09:10", "last seen 28.11.26". Until the server tells real times, offline contacts get a stable made-up time.
- Info screens redone in the Telegram 2019-2020 style: big header with avatar, name and status; round action buttons (Write, Mute, Share, Block; for groups Add member, Mute, Share link); Info rows that copy on tap; Notifications; Shared Media (new screen: photo/video grid, files, music, voice, links); Groups in common; members list with Add Member first.
- Block / Unblock a user: the chat shows an UNBLOCK bar instead of the message field.

## v2.7 Blocking like Telegram
When you block a person: the avatar turns grey (photo hidden, in lists, the header and the profile), the green dot disappears, the status becomes "last seen a long time ago", "typing" and read ticks stop, the message field is replaced by the UNBLOCK bar, and the chat is no longer offered in Forward / Share. Unblock brings everything back.

## v3.0 Online (Appwrite), themes, welcome screen
- **Online messenger** on Appwrite Cloud (project id in Config.kt, the secret server key is NOT in the app): anonymous sign-in (no registration yet), search people by name or @username (pencil > New Message), private chats, groups and channels (create, add people by search), text, photos, video, files, music, voice, GIFs, stickers, replies, forwards, edits, deletes, reactions, pins, two blue ticks when the other person read it, "typing..." / "sending a photo...", green online dot and "last seen". Everything is also cached on the phone.
- First run: `python3 appwrite/setup.py` (see appwrite/README.md). Keepalive: `.github/workflows/appwrite-keepalive.yml`.
- **Themes** (Chat Settings): Classic, Cold, Dark, Graphite, AMOLED with a mini preview, plus 7 accent colours. The moon in the side menu flips Classic/Dark with a spin.
- **Welcome screen** with six animated pages and "Start Messaging" (asks for a name, no phone sign-up yet).
- Not done yet: system notifications while the app is closed (needs a push service), admin rights online, joining public groups by link, media packs in online chats.

## v3.1 Everything online, clean start
- Removed for good: the demo bot, the demo groups and channels (Beta, Beta News, Updates), fake contacts (Alice, Bob...), fake members, the "simulate other users" switch, "Beta: view as" and "show activity" menus, the fake default name and phone. Old demo chats are deleted automatically on the first start. Only Saved Messages is created locally.
- Notifications with the app closed: a small foreground service keeps the connection (Settings > Notifications and Sounds > Keep connection). New messages show as system notifications (title, sender, text or "Photo / Video / Voice message...", tap opens the chat; respects mute and the private / groups / channels switches). Unread counter on chats. The service restarts after a reboot. No Firebase is needed.
- Admin rights online: promote and dismiss admins, their 5 rights and titles, remove and restore people (banned list), group permissions, title, description, photo and public link are saved on the server. Owners and admins edit; members only read.
- Public groups and channels: search by name or t.me/link in New Message; JOIN sends a request that the owner's or admin's phone accepts automatically (owner or admin needs to be online or have the service running). Groups can be public when created.
- Sticker packs are uploaded, so the other side can tap ADD STICKERS.
- Run appwrite/setup.py again once: it adds the new columns and the joins table.
- Still not done: private invite links (t.me/+...), profile photos of other people, admins deleting messages that were sent before they became admins.

## v3.2
- The fake t.me links are gone. Links are real links of this app: `rivgram://name` for public chats and `rivgram://+code` for private invites. They are clickable in messages, open from a browser, and can be pasted into New Message > search. Old saved links are converted automatically.
- Private invites: the invite row on the server is encrypted with the secret code of the link, so nobody can list private chats. Joining sends a request that the owner's phone accepts automatically. "Revoke invite link" (owner, in the group or channel info) kills the old link and creates a new one.
- Profile photos of other people: your photo is uploaded, others see it in chat lists, member lists and profiles (blocked people stay grey).
- Admins can delete older messages: when the owner promotes an admin, the delete permission is added to the last 600 messages; new messages include it from the start.
- Run appwrite/setup.py once more: it adds the `invites` table and the `avatar` column of users.

## v3.3
- Joining a public chat or a private invite no longer waits for the owner: the server function `joiner` (appwrite/functions/join, deployed by appwrite/setup.py) adds the person within seconds. The owner's phone is still a fallback.
- Saving a chat now merges the member list with the server, so people who joined meanwhile are never lost.
- Run appwrite/setup.py once more (adds the `proof` column and deploys the function).

## Logo
New paper plane icon (violet to cyan, three folded facets and a swoosh tail): res/drawable/ic_launcher.xml. The same plane is drawn on the first welcome page.

## v3.4 Rivgram
- The app is now called **Rivgram** everywhere: name, package `com.rivgram.app`, notifications, settings, links `rivgram://name` and `rivgram://+code` (old `tgclone://` links still open and are converted).
- New logo (your file): launcher icon at all sizes + adaptive icon.
- Welcome and start: on the first page the paper plane flies in once and lands with a small settle; after the name is entered the same plane flies in once again and the orbit runs a loading sweep while the app connects (it opens the chats when connected, at most 10 seconds).
- Open the project folder `Rivgram` in Android Studio (it reads the new package name; do a Gradle sync and Build > Clean Project once).

## v3.5
- Notification sound: your file (water-single-voiced-close.mp3) is the sound of message notifications (res/raw/notify.mp3) and also plays inside the app for incoming messages (switch "In-app sounds").
- Logo animation uses your real picture: it flies in once like a plane, lands with a small settle, then a light runs around it while loading.
- "Rivgram" bot chat (with the logo as the avatar): login code, "New login" notice (date, device, system), "X joined «group»" for groups you own, and a conversation with the assistant model gpt-6-luna (OpenAI protocol with streaming through OkHttp SSE; falls back to the non-streaming OpenAI call, then to the Anthropic protocol). Key and endpoints are in Config.kt (AI_API_KEY ...). Do not publish the source with the key: move it to a server function first.

## v3.6 (replaces the sign-up and bot parts of v3.5)
- The model (gpt-6-luna) does the checking at sign-up: after the number is entered it checks that it is a plausible real Russian number (unused codes, fake patterns), and it writes the confirmation message with the code. The code digits are made by the app (secure random generator, not by the model, so they cannot be guessed). The message is shown on the screen, as a card and as a notification with your sound. If the model cannot be reached, only local rules (length, first digit, fake patterns) are applied.
- The "Rivgram" bot is now only for notifications (new login, who joined your groups, welcome). You cannot write to it and it has no model inside. The streaming chat code was removed (the okhttp-sse dependency too).

## v3.7
- The "Rivgram" bot: logo avatar, blue verified mark next to the name (chat list, chat header, profile), a profile screen with the description (tap the header). You cannot write to it (the bottom bar says so), it cannot be deleted, its unread counter works.
- Spam warnings: sending is paused (1 minute, 10 minutes after repeated violations) for: 8 messages in 10 seconds, the same text 4 times in a minute, 3 or more links in one message. The bot explains the reason and the pause.
- News like in big messengers: appwrite/post_news.py "Title" "Text" sends a news message to everybody; it arrives in the bot chat with a notification. Run appwrite/setup.py once more (it creates the `news` table).
- Fixes: the old demo-bot echo is gone, the "sending is not allowed" message is translated correctly, a "Play notification sound" test row in Notifications and Sounds.

## v3.8 Server-side moderation
- Reports: long-press an incoming message > Report, or a profile > Report (Spam, Scam, Abuse). The report goes to the server table `reports`.
- Server function `moderator` (appwrite/functions/moderator, deployed by appwrite/setup.py, runs on every new message and every report):
  - spoofed sender: the message is deleted;
  - flood (8 in 10 s), repeats (4 in a minute) or 3+ links: the spam is deleted on the server, the sender is paused (1 minute, 10 minutes for a second violation within 30 minutes) and the bot tells them why;
  - reports: duplicates are removed, the reporter gets a thank-you, 3 different reporters in 24 hours warn the person, 5 pause them for 1 hour, 10 for 24 hours;
  - the paused person cannot bypass it: while the pause is active every message they create is deleted by the server.
- Admins: the bot tells you who was reported and what the automatic moderation did. Open Settings > Account ID (tap to copy), then run `RIVGRAM_ADMIN_IDS=<id> python3 appwrite/setup.py` or `python3 appwrite/set_admins.py "<id>,<id>"`. Admins are never moderated.
- The phone-side SpamGuard stays as a fast first layer.
- Run appwrite/setup.py once more (new tables reports, notices, sanctions; moderator function). The function runs once per message: mind the execution limit of your Appwrite plan.

## v3.9 AI moderation and speed
- The server function `moderator` now also asks the model (gpt-6-luna) about texts: scam, spam and abuse are removed. The model sees only the text (no names or ids), only for: accounts with up to 10 messages, suspicious texts (links, long numbers, money and crypto words, ALL CAPS) and a 15% random sample of other long texts. Everything else skips the model, so most messages cost nothing. The call has a 7 second limit and fails open (if the model is slow or down the message stays). Verdicts are cached while the function is warm.
- Sure verdicts (score 0.85, or 0.8 for scam and spam): the message is deleted. First offence of abuse or spam: a notice from the bot only. Scam: 10 minute pause at once. Repeated violations within 30 minutes: 1 minute, then 10 minutes. Doubtful verdicts (0.5-0.85) are not deleted, the admins get a "Suspicious message" notice.
- Key for the server: `COARENA_API_KEY=... python3 appwrite/setup.py` or `python3 appwrite/set_vars.py AI_API_KEY=... ADMIN_IDS=...`. The key stays in the function variables, not in the repository.
- Speed: the two database lookups of the moderator run in parallel, no repeated probe; all chats sync at the same time and chats already on the phone load only the newest 30 messages; the online heartbeat is every 100 s instead of 40 s (much less realtime traffic for everybody); the new function `janitor` runs every night and deletes old service rows (typing marks, joins, sanctions, reports, notices).
- Run appwrite/setup.py once more.

## v3.9.1 build fixes
- Cloud.kt: the helper `rightsOf` (reads admin rights from the chat row) was lost in an earlier edit and is back.
- Ui.kt: the `verified` mark was wired into the wrong header; `profileHeader` now has the optional parameter `verified` (default false, existing calls still compile) and `infoHeader` really shows the check mark.

## v4.0
- Times in messages were drawn with wide digits ("2 0 : 1 8") because the emoji font was applied to the whole line; now only the emoji use it.
- No emoji decorations: the emoji status is gone (menu, profile, edit screens). Reactions and the emoji panel remain.
- Sign-up: +7 number and name. The assistant checks the number and writes the confirmation message with the code (card, notification with the Rivgram sound). Every step slides in, a wrong code shakes the field, after the code the logo flies in once, a light runs around it while connecting, a check mark pops in and the chats open.
- @username: made from the name at sign-up (Ivan Petrov becomes ivan_petrov, or with digits when taken), 5-32 letters, digits or _, starting with a letter, unique on the server; shown in the menu; the phone number is read-only in the profile.
- Profiles in the 2023 look (people, the Rivgram bot, groups and channels): big centered avatar, name with the verified mark, status, rounded action buttons, rounded cards on a grey background. Report and Block moved to "More".
- Fixes: you are always "online" in your own member list (it said "was seen long ago"); a lost connection no longer logs you out.

## 1.0.0 beta (first numbered release)
- The version is now 1.0.0 beta (versionName 1.0.0-beta, versionCode 1); the old internal numbers 3.x and 4.0 are history.
- Three dots on the main screen > "Check for updates" (also Settings > About). An update shows a "What's new" screen with the release notes sliding in; "Update now" downloads the APK inside the app (a ring fills around the logo, no browser, no GitHub page) and starts the installer. After the update the "What's new" screen is shown once. Twice a day the app also looks for updates by itself and the Rivgram bot tells you.
- Setup: see RELEASING.md (set GITHUB_REPO in Config.kt, publish releases with an APK).
- Profile (Settings) in the new look: photo, name, @username and number in the header, "Set photo / Edit / Share", cards for account, settings and "About" (version, updates, server, account id).
