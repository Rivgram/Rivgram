package com.rivgram.app

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Online messenger on Appwrite (REST + Realtime over OkHttp).
 * Anonymous sessions for now (no sign-up yet). Tables: users, chats, messages, activity; bucket: media.
 * Create them once with appwrite/setup.py. Local data stays as a cache, so the app also works offline.
 */
object Cloud {
    const val DB = "tg"
    const val BUCKET = "media"
    const val SETUP_HINT = "The online database is not set up yet. Run appwrite/setup.py once."

    @Volatile var me: String? = null
    @Volatile var status = "off"      // off, connecting, online, error
    @Volatile var error = ""
    @Volatile var openChat = -1       // local id of the chat that is on screen

    private lateinit var app: Context
    private var legacy = false
    private var started = false
    private var foreground = 0
    @Volatile private var freshSession = false
    private var ws: WebSocket? = null
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newFixedThreadPool(4)
    private val fetchPool = Executors.newFixedThreadPool(6)
    private val cookies = LinkedHashMap<String, String>()
    private val listeners = LinkedHashSet<() -> Unit>()
    private val users = HashMap<String, JSONObject>()
    private val readBy = HashMap<String, List<String>>()
    private val reactions = HashMap<String, JSONObject>()
    private val lastAct = HashMap<String, Long>()
    private val pushedSig = HashMap<String, String>()
    private val avatarSent = HashMap<String, String>()
    private val avatarBusy = HashSet<String>()
    private val adminSet = HashMap<String, Set<String>>()
    private val lastMembers = HashMap<String, Set<String>>()

    // ---------------------------------------------------------------- http
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val b = chain.request().newBuilder().header("X-Appwrite-Project", Config.APPWRITE_PROJECT)
                synchronized(cookies) {
                    if (cookies.isNotEmpty()) b.header("Cookie", cookies.entries.joinToString("; ") { it.key + "=" + it.value })
                }
                val res = chain.proceed(b.build())
                val sc = res.headers("Set-Cookie")
                if (sc.isNotEmpty()) {
                    synchronized(cookies) {
                        sc.forEach { line ->
                            val kv = line.substringBefore(';')
                            val name = kv.substringBefore('=').trim()
                            val value = kv.substringAfter('=', "").trim()
                            if (name.startsWith("a_session")) {
                                if (value.isEmpty() || value == "deleted") cookies.remove(name) else cookies[name] = value
                            }
                        }
                    }
                    saveCookies()
                }
                res
            }
            .build()
    }

    private fun saveCookies() {
        val o = JSONObject()
        synchronized(cookies) { cookies.forEach { (k, v) -> o.put(k, v) } }
        app.getSharedPreferences("cloud", Context.MODE_PRIVATE).edit().putString("cookies", o.toString()).apply()
    }

    private fun loadCookies() {
        val s = app.getSharedPreferences("cloud", Context.MODE_PRIVATE).getString("cookies", null) ?: return
        try {
            val o = JSONObject(s)
            synchronized(cookies) { o.keys().forEach { cookies[it] = o.getString(it) } }
        } catch (e: Exception) { }
    }

    class Res(val code: Int, val json: JSONObject?, val text: String) {
        val ok: Boolean get() = code in 200..299
        val type: String get() = json?.optString("type") ?: ""
        val message: String get() = json?.optString("message") ?: text.take(120)
    }

    private fun call(method: String, path: String, body: JSONObject? = null, query: List<Pair<String, String>> = emptyList()): Res {
        return try {
            val ub = (Config.APPWRITE_ENDPOINT + path).toHttpUrl().newBuilder()
            query.forEach { ub.addQueryParameter(it.first, it.second) }
            val rb = if (method == "GET" || (method == "DELETE" && body == null)) null
            else (body?.toString() ?: "{}").toRequestBody("application/json".toMediaType())
            val req = Request.Builder().url(ub.build()).method(method, rb).build()
            client.newCall(req).execute().use { r ->
                val text = r.body?.string() ?: ""
                val j = try { if (text.startsWith("{")) JSONObject(text) else null } catch (e: Exception) { null }
                Res(r.code, j, text)
            }
        } catch (e: Exception) {
            Res(-1, null, e.message ?: "network")
        }
    }

    // ---------------------------------------------------------------- tables
    private fun rowsPath(table: String) =
        if (legacy) "/databases/$DB/collections/$table/documents" else "/tablesdb/$DB/tables/$table/rows"

    private fun rowCall(method: String, table: String, id: String?, body: () -> JSONObject?, query: List<Pair<String, String>> = emptyList()): Res {
        val tail = if (id != null) "/$id" else ""
        var r = call(method, rowsPath(table) + tail, body(), query)
        if (!legacy && r.code == 404 && r.type == "general_route_not_found") {
            legacy = true
            r = call(method, rowsPath(table) + tail, body(), query)
        }
        return r
    }

    private fun createRow(table: String, id: String, data: JSONObject, perms: List<String>): Res =
        rowCall("POST", table, null, {
            JSONObject().put(if (legacy) "documentId" else "rowId", id).put("data", data).put("permissions", JSONArray(perms))
        })

    private fun updateRow(table: String, id: String, data: JSONObject, perms: List<String>? = null): Res =
        rowCall("PATCH", table, id, {
            val o = JSONObject().put("data", data)
            if (perms != null) o.put("permissions", JSONArray(perms))
            o
        })

    private fun deleteRow(table: String, id: String): Res = rowCall("DELETE", table, id, { null })
    private fun getRow(table: String, id: String): Res = rowCall("GET", table, id, { null })

    private fun q(method: String, attr: String? = null, vararg values: Any): JSONObject {
        val o = JSONObject().put("method", method)
        if (attr != null) { o.put("attribute", attr); o.put("column", attr) }
        if (values.isNotEmpty()) o.put("values", JSONArray(values.toList()))
        return o
    }

    private fun noteError(r: Res) {
        val t = r.type
        if (t.contains("not_found") && (t.contains("table") || t.contains("database") || t.contains("collection"))) {
            error = SETUP_HINT
            status = "error"
        } else if (r.code == 401) {
            error = "Session expired"
        } else if (r.code == -1) {
            error = "No connection"
        }
    }

    private fun listRows(table: String, queries: List<JSONObject>): List<JSONObject> {
        val r = rowCall("GET", table, null, { null }, queries.map { "queries[]" to it.toString() })
        if (!r.ok) { noteError(r); return emptyList() }
        val arr = r.json?.optJSONArray(if (legacy) "documents" else "rows") ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it) }
    }

    // ---------------------------------------------------------------- helpers
    private fun newId(): String = UUID.randomUUID().toString().replace("-", "")

    private fun hash36(s: String): String {
        val d = MessageDigest.getInstance("SHA-1").digest(s.toByteArray())
        return "p" + d.joinToString("") { "%02x".format(it) }.take(35)
    }

    private fun strings(a: JSONArray?): List<String> = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }

    private fun readPerms(uids: List<String>) = uids.distinct().map { "read(\"user:$it\")" }
    private fun writePerms(uids: List<String>) = uids.distinct().map { "update(\"user:$it\")" }

    private fun memberUids(chat: Chat): List<String> {
        val l = ArrayList<String>()
        me?.let { l.add(it) }
        chat.members.forEach { m -> m.uid?.let { l.add(it) } }
        return l.distinct()
    }

    private fun timeStr(ts: Long): String =
        java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(ts))

    private fun hidden(): MutableSet<String> =
        (app.getSharedPreferences("cloud", Context.MODE_PRIVATE).getStringSet("hidden", emptySet()) ?: emptySet()).toMutableSet()

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
    private fun fire() { main.post { listeners.toList().forEach { it() } } }

    fun statusText(): String = when (status) {
        "online" -> tr("Online")
        "connecting" -> tr("Connecting...")
        "error" -> if (error.isEmpty()) tr("No connection") else tr(error)
        else -> tr("Offline")
    }

    fun isCloudChat(c: Chat) = c.cloudId != null

    /** Tells the screens that the data changed. */
    fun ping() { fire() }

    fun visible(): Boolean = foreground > 0

    // ---------------------------------------------------------------- start
    fun start(ctx: Context) {
        if (started) return
        started = true
        app = ctx.applicationContext
        loadCookies()
        if (lastEvent() == 0L) setLastEvent(System.currentTimeMillis())
        status = "connecting"
        error = ""
        fire()
        (app as Application).registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(a: Activity) {
                foreground++
                if (foreground == 1 && me != null) {
                    beat(true)
                    if (ws == null) connectRealtime()
                }
            }
            override fun onActivityStopped(a: Activity) {
                foreground--
                if (foreground <= 0) { foreground = 0; beat(false) }
            }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
        io.execute {
            if (!ensureSession()) {
                status = "error"
                if (error.isEmpty()) error = "No connection"
                started = false
                fire()
                return@execute
            }
            pushProfile()
            if (status != "error") status = "online"
            fire()
            if (SyncService.enabled(app)) SyncService.start(app)
            if (freshSession) { freshSession = false; main.post { if (Bot.chat() != null) Bot.loginNotice(app) } }
            syncAll()
            main.post {
                connectRealtime()
                main.postDelayed(beatTask, 100_000)
                main.postDelayed(pingTask, 20_000)
            }
        }
    }

    fun retry(ctx: Context) {
        if (status == "online" || status == "connecting") return
        started = false
        start(ctx)
    }

    private fun ensureSession(): Boolean {
        if (cookies.isNotEmpty()) {
            val r = call("GET", "/account")
            if (r.code == 200) { me = r.json?.optString("\$id"); if (!me.isNullOrEmpty()) return true }
            if (r.code == -1) { error = "No connection"; return false }   // offline: keep the session
            synchronized(cookies) { cookies.clear() }
            saveCookies()
        }
        val r = call("POST", "/account/sessions/anonymous", JSONObject())
        if (r.ok) {
            me = r.json?.optString("userId")
            freshSession = true
            saveCookies()
            return !me.isNullOrEmpty()
        }
        error = if (r.code == -1) "No connection" else r.message
        return false
    }

    /** True when somebody else already has this @username. */
    fun usernameTaken(username: String, cb: (Boolean) -> Unit) {
        if (status != "online") { cb(false); return }
        io.execute {
            val rows = listRows("users", listOf(q("equal", "username", username.lowercase()), q("limit", null, 2)))
            val taken = rows.any { it.optString("\$id") != me }
            main.post { cb(taken) }
        }
    }

    private val cyr = mapOf('а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "e", 'ж' to "zh", 'з' to "z", 'и' to "i",
        'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u",
        'ф' to "f", 'х' to "h", 'ц' to "c", 'ч' to "ch", 'ш' to "sh", 'щ' to "sch", 'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya")

    private fun translit(s: String): String {
        val sb = StringBuilder()
        s.lowercase().forEach { ch ->
            when {
                ch in 'a'..'z' || ch in '0'..'9' -> sb.append(ch)
                cyr.containsKey(ch) -> sb.append(cyr[ch])
                ch == ' ' || ch == '_' || ch == '-' -> sb.append('_')
            }
        }
        return sb.toString().trim('_').replace(Regex("_+"), "_")
    }

    /** Makes a free @username from the name (for example Ivan Petrov becomes ivan_petrov). */
    fun suggestUsername(name: String, cb: (String) -> Unit) {
        var base = translit(name).take(24).ifEmpty { "user" }
        if (base[0] !in 'a'..'z') base = "u$base"
        if (base.length < 5) base += "_user"
        val rnd = java.security.SecureRandom()
        io.execute {
            var pick = ""
            for (i in 0 until 5) {
                val cand = if (i == 0) base else base + (100 + rnd.nextInt(9000))
                val taken = listRows("users", listOf(q("equal", "username", cand), q("limit", null, 1))).isNotEmpty()
                if (!taken) { pick = cand; break }
            }
            if (pick.isEmpty()) pick = base + (System.currentTimeMillis() % 100000)
            main.post { cb(pick) }
        }
    }

    private fun profileData(online: Boolean): JSONObject {
        val p = Repo.profile
        return JSONObject()
            .put("name", p.name).put("username", p.username.lowercase()).put("bio", p.bio)
            .put("emoji", "").put("lastSeen", System.currentTimeMillis()).put("online", online)
    }

    /** Creates or updates my public profile row (also uploads a new profile photo). */
    fun pushProfile() {
        val u = me ?: return
        val sp = app.getSharedPreferences("cloud", Context.MODE_PRIVATE)
        val path = Repo.profile.avatarPath
        val sent = sp.getString("avatarSent", "") ?: ""
        var av: String? = null
        if (Repo.isMedia(path) && sent != path) {
            av = uploadFile(path!!, listOf("read(\"users\")"))
            if (av != null) sp.edit().putString("avatarSent", path).apply()
        } else if (!Repo.isMedia(path) && sent.isNotEmpty()) {
            av = ""
            sp.edit().putString("avatarSent", "").apply()
        }
        val data = profileData(true)
        if (av != null) data.put("avatar", av)
        val r = updateRow("users", u, data)
        if (r.code == 404) {
            val c = createRow("users", u, data, listOf("read(\"users\")", "update(\"user:$u\")", "delete(\"user:$u\")"))
            if (!c.ok) noteError(c)
        } else if (!r.ok) noteError(r)
    }

    private fun beat(online: Boolean) {
        val u = me ?: return
        io.execute { updateRow("users", u, JSONObject().put("lastSeen", System.currentTimeMillis()).put("online", online)) }
    }

    private val beatTask = object : Runnable {
        override fun run() {
            if (started) {
                if (foreground > 0) beat(true)
                main.postDelayed(this, 100_000)
            }
        }
    }

    private val pingTask = object : Runnable {
        override fun run() {
            if (started) {
                ws?.send("{\"type\":\"ping\"}")
                main.postDelayed(this, 20_000)
            }
        }
    }

    // ---------------------------------------------------------------- sync
    private fun fetchUsers(ids: Collection<String>): Map<String, JSONObject> {
        val out = HashMap<String, JSONObject>()
        ids.distinct().chunked(50).forEach { part ->
            listRows("users", listOf(q("equal", "\$id", *part.toTypedArray()), q("limit", null, 100))).forEach { out[it.optString("\$id")] = it }
        }
        return out
    }

    /** Pulls my chats and the latest messages. Runs on a background thread. */
    fun syncAll() {
        val u = me ?: return
        val cr = rowCall("GET", "chats", null, { null }, listOf(q("contains", "members", u), q("limit", null, 100)).map { "queries[]" to it.toString() })
        if (!cr.ok) { noteError(cr); fire(); return }
        val arr = cr.json?.optJSONArray(if (legacy) "documents" else "rows")
        val chatRows = if (arr == null) emptyList() else (0 until arr.length()).map { arr.getJSONObject(it) }
        val uids = HashSet<String>()
        chatRows.forEach { uids.addAll(strings(it.optJSONArray("members"))); uids.addAll(strings(it.optJSONArray("banned"))) }
        val us = fetchUsers(uids)
        val msgs = HashMap<String, List<JSONObject>>()
        val known: Set<String> = try { Repo.chats.mapNotNull { it.cloudId }.toSet() } catch (e: Exception) { emptySet() }
        // all chats are asked at the same time; chats that are already on the phone need only the newest messages
        val jobs = chatRows.map { c ->
            val id = c.optString("\$id")
            val lim = if (id in known) 30 else 60
            id to fetchPool.submit(java.util.concurrent.Callable {
                listRows("messages", listOf(q("equal", "chatId", id), q("orderDesc", "ts"), q("limit", null, lim)))
            })
        }
        jobs.forEach { (id, f) -> msgs[id] = try { f.get(30, TimeUnit.SECONDS) } catch (e: Exception) { emptyList() } }
        main.post {
            us.forEach { users[it.key] = it.value }
            chatRows.forEach { applyChatRow(it) }
            chatRows.forEach { c -> msgs[c.optString("\$id")]?.reversed()?.forEach { applyMessageRow(it) } }
            val ids = chatRows.map { it.optString("\$id") }.toSet()
            val limit = System.currentTimeMillis() - 120_000L
            Repo.chats.removeAll { it.cloudId != null && it.cloudId !in ids && it.created < limit }
            Repo.chats.filter { it.cloudId == null && (it.type == ChatType.GROUP || it.type == ChatType.CHANNEL) }.forEach { publishChat(it) }
            Repo.save()
            fire()
            val adminIds = Repo.chats.filter { it.cloudId != null && it.type != ChatType.PRIVATE && Repo.role(it) != Role.MEMBER }.mapNotNull { it.cloudId }
            io.execute { checkJoins(adminIds); checkNews(); checkNotices() }
        }
    }

    private fun ensureUsers(ids: List<String>, then: () -> Unit) {
        val missing = ids.filter { it !in users }
        if (missing.isEmpty()) { then(); return }
        io.execute {
            val got = fetchUsers(missing)
            main.post { got.forEach { users[it.key] = it.value }; then() }
        }
    }

    private fun localMember(uid: String): Member? =
        Repo.chats.asSequence().flatMap { (it.members + it.removed).asSequence() }.firstOrNull { it.uid == uid }

    private fun fillMember(m: Member, row: JSONObject?) {
        if (row == null) return
        m.name = row.optString("name", m.name)
        m.username = row.optString("username", m.username)
        m.bio = row.optString("bio", m.bio)
        m.lastSeen = row.optLong("lastSeen", m.lastSeen)
        m.online = row.optBoolean("online", false)
        val av = row.optString("avatar")
        val uid = m.uid
        if (av.isNotEmpty() && av != m.avatarFileId && uid != null) {
            m.avatarFileId = av
            if (avatarBusy.add(av)) io.execute {
                val f = downloadFile(av, "jpg")
                main.post {
                    avatarBusy.remove(av)
                    if (f != null) {
                        Repo.chats.forEach { c ->
                            (c.members + c.removed).filter { it.uid == uid }.forEach { it.avatarPath = f.absolutePath }
                            if (c.type == ChatType.PRIVATE && c.members.firstOrNull()?.uid == uid) c.avatarPath = f.absolutePath
                        }
                        Repo.save()
                        fire()
                    }
                }
            }
        } else if (av.isEmpty() && m.avatarFileId != null) {
            m.avatarFileId = null
            m.avatarPath = null
        }
    }

    private fun rightsOf(arr: JSONArray?): MutableSet<AdminRight> {
        val set = mutableSetOf<AdminRight>()
        strings(arr).forEach { n -> try { set.add(AdminRight.valueOf(n)) } catch (e: Exception) { } }
        return set
    }

    /** One Member object per chat (roles and rights differ between chats); ids stay the same for the same person. */
    private fun memberFor(c: Chat, uid: String, owner: Boolean, admins: JSONObject): Member {
        val isMe = uid == me
        var m = c.members.firstOrNull { it.uid == uid }
        if (m == null) {
            m = if (isMe) Member(Repo.ME_ID, Repo.ME_NAME, status = "online")
            else Member(localMember(uid)?.id ?: Repo.nextMemberId++, "?", status = "offline")
            m.uid = uid
        }
        if (isMe) m.name = Repo.ME_NAME else fillMember(m, users[uid])
        if (c.type != ChatType.PRIVATE) {
            val a = admins.optJSONObject(uid)
            m.rights.clear()
            when {
                owner -> { m.role = Role.OWNER; m.title = "Owner"; m.rights.addAll(AdminRight.values()) }
                a != null -> { m.role = Role.ADMIN; m.title = a.optString("t", ""); m.rights.addAll(rightsOf(a.optJSONArray("r"))) }
                else -> { m.role = Role.MEMBER; m.title = "" }
            }
        }
        return m
    }

    private fun jsonOf(s: String): JSONObject = try { JSONObject(if (s.isEmpty()) "{}" else s) } catch (e: Exception) { JSONObject() }

    private fun adminsJson(c: Chat): JSONObject {
        val o = JSONObject()
        c.members.filter { it.role == Role.ADMIN && it.uid != null }.forEach { m ->
            o.put(m.uid!!, JSONObject().put("r", JSONArray(m.rights.map { it.name })).put("t", m.title))
        }
        return o
    }

    private fun permsJson(c: Chat): JSONObject = JSONObject()
        .put("sendMessages", c.perms.sendMessages).put("sendMedia", c.perms.sendMedia).put("stickers", c.perms.stickers)
        .put("linkPreviews", c.perms.linkPreviews).put("addMembers", c.perms.addMembers).put("pin", c.perms.pin)
        .put("changeInfo", c.perms.changeInfo).put("slowSeconds", c.perms.slowSeconds)

    private fun typeName(c: Chat) = when (c.type) { ChatType.CHANNEL -> "channel"; ChatType.GROUP -> "group"; else -> "private" }

    private fun chatData(c: Chat): JSONObject = JSONObject()
        .put("type", typeName(c)).put("title", c.title).put("description", c.description)
        .put("ownerId", c.ownerUid ?: me ?: "").put("members", JSONArray(memberUids(c)))
        .put("link", c.link).put("isPublic", c.isPublic)
        .put("admins", adminsJson(c).toString()).put("perms", permsJson(c).toString())
        .put("banned", JSONArray(c.removed.mapNotNull { it.uid })).put("avatar", c.avatarFileId ?: "")

    private fun permsFrom(uids: List<String>, public: Boolean, owner: String?, staff: List<String>): List<String> {
        val read = readPerms(uids) + (if (public) listOf("read(\"users\")") else emptyList())
        return read + writePerms(staff) + listOf("delete(\"user:$owner\")")
    }

    private fun staffOf(c: Chat): List<String> =
        (listOfNotNull(c.ownerUid) + c.members.filter { it.role == Role.ADMIN }.mapNotNull { it.uid }).distinct()

    /** Who may read, edit and delete the chat row: members read, owner and admins edit, owner deletes. */
    private fun chatPerms(c: Chat): List<String> = permsFrom(memberUids(c), c.isPublic, c.ownerUid, staffOf(c))

    private fun chatSig(c: Chat): String = chatData(c).toString() + chatPerms(c).joinToString(",")

    private fun applyChatRow(r: JSONObject): Chat? {
        val id = r.optString("\$id")
        if (hidden().contains(id)) return null
        val type = when (r.optString("type")) {
            "group" -> ChatType.GROUP
            "channel" -> ChatType.CHANNEL
            else -> ChatType.PRIVATE
        }
        val uids = strings(r.optJSONArray("members"))
        val existing = Repo.chats.firstOrNull { it.cloudId == id }
        if (me !in uids) {
            if (existing != null) Repo.chats.remove(existing)
            return null
        }
        val owner = r.optString("ownerId")
        val admins = jsonOf(r.optString("admins", "{}"))
        val other = uids.firstOrNull { it != me }
        val title = if (type == ChatType.PRIVATE) (users[other]?.optString("name") ?: "?") else r.optString("title")
        val c = existing ?: Chat(Repo.nextChatId++, title, type).also { it.cloudId = id; Repo.chats.add(0, it) }
        c.title = title
        c.ownerUid = owner
        c.description = r.optString("description")
        c.isPublic = r.optBoolean("isPublic")
        c.link = r.optString("link")
        if (type != ChatType.PRIVATE) {
            val pj = jsonOf(r.optString("perms", "{}"))
            c.perms.sendMessages = pj.optBoolean("sendMessages", true)
            c.perms.sendMedia = pj.optBoolean("sendMedia", true)
            c.perms.stickers = pj.optBoolean("stickers", true)
            c.perms.linkPreviews = pj.optBoolean("linkPreviews", true)
            c.perms.addMembers = pj.optBoolean("addMembers", true)
            c.perms.pin = pj.optBoolean("pin", false)
            c.perms.changeInfo = pj.optBoolean("changeInfo", false)
            c.perms.slowSeconds = pj.optInt("slowSeconds", 0)
        }
        val list = ArrayList<Member>()
        for (u in uids) {
            if (type == ChatType.PRIVATE && u == me) continue
            list.add(memberFor(c, u, u == owner, admins))
        }
        val before = if (existing != null) existing.members.mapNotNull { it.uid }.toSet() else emptySet()
        c.members.clear()
        c.members.addAll(list)
        if (existing != null && owner == me && type != ChatType.PRIVATE) {
            uids.filter { it != me && it !in before }.forEach { Bot.joined(app, users[it]?.optString("name") ?: "?", c.title) }
        }
        if (type == ChatType.PRIVATE) c.avatarPath = list.firstOrNull()?.avatarPath
        adminSet[id] = admins.keys().asSequence().toSet()
        val banned = strings(r.optJSONArray("banned")).filter { it !in uids }
        val rem = banned.map { b ->
            c.removed.firstOrNull { it.uid == b }
                ?: Member(localMember(b)?.id ?: Repo.nextMemberId++, users[b]?.optString("name") ?: "?", status = "offline").also { it.uid = b }
        }
        c.removed.clear()
        c.removed.addAll(rem)
        val av = r.optString("avatar")
        if (av.isNotEmpty() && av != c.avatarFileId) {
            c.avatarFileId = av
            io.execute {
                val f = downloadFile(av, "jpg")
                if (f != null) main.post { c.avatarPath = f.absolutePath; avatarSent[id] = f.absolutePath; Repo.save(); fire() }
            }
        } else if (av.isEmpty() && c.avatarFileId != null && type != ChatType.PRIVATE) {
            c.avatarFileId = null
        }
        pushedSig[id] = chatSig(c)
        lastMembers[id] = uids.toSet()
        return c
    }

    private fun kindOf(s: String): MsgKind = try { MsgKind.valueOf(s) } catch (e: Exception) { MsgKind.TEXT }

    private fun pickReaction(map: JSONObject): String? {
        val mine = me?.let { map.optString(it, "") } ?: ""
        if (mine.isNotEmpty()) return mine
        val keys = map.keys()
        return if (keys.hasNext()) map.optString(keys.next(), "").ifEmpty { null } else null
    }

    private fun lastEvent(): Long = app.getSharedPreferences("cloud", Context.MODE_PRIVATE).getLong("lastEvent", 0L)
    private fun setLastEvent(ts: Long) {
        if (ts > lastEvent()) app.getSharedPreferences("cloud", Context.MODE_PRIVATE).edit().putLong("lastEvent", ts).apply()
    }

    /** Puts one message row into the local chat. Returns true when something changed. */
    private fun applyMessageRow(r: JSONObject): Boolean {
        val cid = r.optString("chatId")
        val chat = Repo.chats.firstOrNull { it.cloudId == cid }
        if (chat == null) { fetchChat(cid); return false }
        val id = r.optString("\$id")
        val sender = r.optString("senderId")
        val mine = sender == me
        if (!mine && Repo.chats.any { it.type == ChatType.PRIVATE && it.blocked && it.members.firstOrNull()?.uid == sender }) return false
        val rb = strings(r.optJSONArray("readBy"))
        readBy[id] = rb
        val rmap = jsonOf(r.optString("reactions", "{}"))
        reactions[id] = rmap
        var m = chat.messages.firstOrNull { it.cloudId == id }
        val isNew = m == null
        val kind = kindOf(r.optString("kind"))
        val rowTs = r.optLong("ts", System.currentTimeMillis())
        if (m == null) {
            val name = r.optString("senderName").ifEmpty { users[sender]?.optString("name") ?: "?" }
            m = Message(Repo.nextMsg(), r.optString("text"), mine, if (mine) null else name, timeStr(rowTs),
                views = chat.members.size, kind = kind, ts = rowTs)
            m.cloudId = id
            m.senderUid = sender
            m.fileId = r.optString("fileId").ifEmpty { null }
            chat.messages.add(m)
            chat.messages.sortBy { it.ts }
        }
        m.text = r.optString("text")
        m.edited = r.optBoolean("edited")
        m.pinned = r.optBoolean("pinned")
        m.fwd = r.optString("fwd").ifEmpty { null }
        val ex = r.optString("extra").ifEmpty { null }
        if (m.kind == MsgKind.VOICE || m.kind == MsgKind.AUDIO) m.extra = ex
        val rep = r.optString("replyTo")
        m.replyTo = if (rep.isEmpty()) 0 else (chat.messages.firstOrNull { it.cloudId == rep }?.id ?: 0)
        m.reaction = pickReaction(rmap)
        m.read = if (mine) rb.any { it != me } else rb.contains(me)
        if (isNew) {
            if (kind == MsgKind.PACK) {
                val lines = (ex ?: "").split('\n')
                m.extra = lines.firstOrNull() ?: ""
                downloadPack(m, lines.firstOrNull() ?: "", lines.drop(1).filter { it.isNotEmpty() })
            } else if (m.fileId != null && m.path == null) downloadFor(m, r.optString("ext", "bin"))
            if (!mine && openChat == chat.id && foreground > 0) markRead(chat)
            if (!mine && foreground > 0 && chat.notifications) Sfx.play(app)
            if (!mine && foreground == 0 && rowTs > lastEvent()) Notifier.show(app, chat, m)
            setLastEvent(rowTs)
        }
        return true
    }

    private fun downloadPack(m: Message, name: String, ids: List<String>) {
        if (ids.isEmpty()) return
        io.execute {
            val paths = ids.mapNotNull { downloadFile(it, "png")?.absolutePath }
            main.post { m.extra = name + "\n" + paths.joinToString("\n"); Repo.save(); fire() }
        }
    }

    private fun fetchChat(cid: String) {
        io.execute {
            val r = getRow("chats", cid)
            val row = r.json
            if (!r.ok || row == null) return@execute
            val uids = strings(row.optJSONArray("members"))
            val got = fetchUsers(uids.filter { it !in users })
            val msgs = listRows("messages", listOf(q("equal", "chatId", cid), q("orderDesc", "ts"), q("limit", null, 60)))
            main.post {
                got.forEach { users[it.key] = it.value }
                applyChatRow(row)
                msgs.reversed().forEach { applyMessageRow(it) }
                Repo.save()
                fire()
            }
        }
    }

    // ---------------------------------------------------------------- realtime
    private fun connectRealtime() {
        if (!started || ws != null) return
        val ch = if (legacy) "documents" else "rows"
        val url = Config.APPWRITE_ENDPOINT.replace("https://", "wss://") + "/realtime?project=" + Config.APPWRITE_PROJECT + "&channels[]=" + ch
        try {
            val req = Request.Builder().url(url).build()
            ws = client.newWebSocket(req, object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) { handleSocket(text) }
                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { dropSocket(webSocket) }
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { dropSocket(webSocket) }
            })
        } catch (e: Exception) { ws = null }
    }

    private fun dropSocket(s: WebSocket) {
        main.post {
            if (ws === s) ws = null
            if (started) main.postDelayed({
                if (started && ws == null && foreground > 0) {
                    connectRealtime()
                    io.execute { syncAll() }
                }
            }, 5000)
        }
    }

    private fun handleSocket(text: String) {
        val j = try { JSONObject(text) } catch (e: Exception) { return }
        if (j.optString("type") != "event") return
        val d = j.optJSONObject("data") ?: return
        val payload = d.optJSONObject("payload") ?: return
        val events = strings(d.optJSONArray("events"))
        val ev = events.firstOrNull { it.contains(".tables.") || it.contains(".collections.") } ?: return
        val parts = ev.split('.')
        val ti = parts.indexOfFirst { it == "tables" || it == "collections" }
        if (ti < 0 || ti + 1 >= parts.size) return
        val table = parts[ti + 1]
        val action = parts.last()
        main.post { onRow(table, action, payload) }
    }

    private fun onRow(table: String, action: String, p: JSONObject) {
        when (table) {
            "messages" -> {
                if (action == "delete") {
                    val id = p.optString("\$id")
                    Repo.chats.forEach { c -> c.messages.removeAll { it.cloudId == id } }
                    Repo.save()
                    fire()
                } else if (applyMessageRow(p)) {
                    Repo.save()
                    fire()
                }
            }
            "chats" -> {
                if (action == "delete") {
                    Repo.chats.removeAll { it.cloudId == p.optString("\$id") }
                    fire()
                } else ensureUsers(strings(p.optJSONArray("members")) + strings(p.optJSONArray("banned"))) {
                    val had = Repo.chats.any { it.cloudId == p.optString("\$id") }
                    applyChatRow(p)
                    Repo.save()
                    fire()
                    if (!had) fetchChat(p.optString("\$id"))
                }
            }
            "users" -> {
                val id = p.optString("\$id")
                users[id] = p
                Repo.chats.forEach { c -> (c.members + c.removed).filter { it.uid == id }.forEach { fillMember(it, p) } }
                if (id != me) fire()
            }
            "activity" -> {
                if (p.optString("userId") == me) return
                val chat = Repo.chats.firstOrNull { it.cloudId == p.optString("chatId") } ?: return
                val act = try { Act.valueOf(p.optString("act")) } catch (e: Exception) { return }
                Presence.set(chat.id, p.optString("name", "?"), act, 5000L)
            }
            "joins" -> if (action == "create") approveJoin(p)
            "notices" -> if (action == "create") handleNotice(p)
            "news" -> if (action == "create" && p.optLong("ts") > newsSeen()) {
                Bot.news(app, p.optString("title"), p.optString("text"))
                setNewsSeen(p.optLong("ts"))
            }
        }
    }

    // ---------------------------------------------------------------- send
    private fun uploadFile(path: String, perms: List<String>): String? {
        val f = File(path)
        if (!f.exists()) return null
        val total = f.length()
        if (total == 0L) return null
        val fileId = newId()
        val chunk = 5 * 1024 * 1024
        val buf = ByteArray(chunk)
        var start = 0L
        try {
            f.inputStream().use { ins ->
                while (start < total) {
                    var n = 0
                    while (n < chunk) {
                        val k = ins.read(buf, n, chunk - n)
                        if (k < 0) break
                        n += k
                    }
                    if (n == 0) break
                    val body = MultipartBody.Builder().setType(MultipartBody.FORM)
                        .addFormDataPart("fileId", fileId)
                        .addFormDataPart("file", f.name, buf.copyOf(n).toRequestBody("application/octet-stream".toMediaType()))
                    perms.forEach { body.addFormDataPart("permissions[]", it) }
                    val req = Request.Builder()
                        .url(Config.APPWRITE_ENDPOINT + "/storage/buckets/$BUCKET/files")
                        .header("X-Appwrite-ID", fileId)
                        .header("Content-Range", "bytes $start-${start + n - 1}/$total")
                        .post(body.build()).build()
                    val ok = client.newCall(req).execute().use { it.isSuccessful }
                    if (!ok) return null
                    start += n
                }
            }
        } catch (e: Exception) { return null }
        return fileId
    }

    /** Downloads a stored file into the media folder (blocking, call from a background thread). */
    private fun downloadFile(fid: String, ext: String): File? {
        val dir = Repo.mediaDir ?: return null
        val f = File(dir, "c_" + fid + "." + ext.ifEmpty { "bin" })
        if (f.exists() && f.length() > 0) return f
        return try {
            val req = Request.Builder().url(Config.APPWRITE_ENDPOINT + "/storage/buckets/$BUCKET/files/$fid/download").build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                res.body!!.byteStream().use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            }
            f
        } catch (e: Exception) {
            f.delete()
            null
        }
    }

    private fun downloadFor(m: Message, ext: String) {
        val fid = m.fileId ?: return
        io.execute {
            val f = downloadFile(fid, ext) ?: return@execute
            main.post { m.path = f.absolutePath; Repo.save(); fire() }
        }
    }

    private val fileKinds = setOf(MsgKind.IMAGE, MsgKind.VIDEO, MsgKind.FILE, MsgKind.AUDIO, MsgKind.VOICE, MsgKind.STICKER_IMG, MsgKind.GIF)

    /** Sends a message that is already in the local chat. */
    fun send(chat: Chat, m: Message) {
        val cid = chat.cloudId ?: return
        val u = me ?: return
        if (m.service) return
        val id = newId()
        m.cloudId = id
        m.senderUid = u
        val uids = memberUids(chat)
        val staff = (listOfNotNull(chat.ownerUid) + chat.members.filter { it.role == Role.ADMIN }.mapNotNull { it.uid } + u).distinct()
        val replyCloud = chat.messages.firstOrNull { it.id == m.replyTo }?.cloudId ?: ""
        val path = m.path
        val kind = m.kind
        val text = m.text
        val extra = m.extra
        val fwd = m.fwd
        val ts = m.ts
        io.execute {
            var fileId: String? = null
            var ext = ""
            var extraOut = extra ?: ""
            if (kind == MsgKind.PACK) {
                val lines = extraOut.split('\n')
                val ids = lines.drop(1).take(30).mapNotNull { uploadFile(it, readPerms(uids)) }
                if (ids.isEmpty()) { main.post { snack(app, tr("Could not send the file")) }; return@execute }
                extraOut = (lines.firstOrNull() ?: "") + "\n" + ids.joinToString("\n")
            } else if (path != null && kind in fileKinds) {
                ext = path.substringAfterLast('.', "").take(8)
                act(chat, kindAct(kind))
                fileId = uploadFile(path, readPerms(uids))
                if (fileId == null) { main.post { snack(app, tr("Could not send the file")) }; return@execute }
            }
            val data = JSONObject()
                .put("chatId", cid).put("senderId", u).put("senderName", Repo.profile.name)
                .put("text", text.take(4000)).put("kind", kind.name).put("fileId", fileId ?: "").put("ext", ext)
                .put("extra", extraOut.take(1500)).put("replyTo", replyCloud).put("fwd", fwd ?: "")
                .put("reactions", "{}").put("readBy", JSONArray()).put("ts", ts).put("edited", false).put("pinned", false)
            val perms = readPerms(uids) + writePerms(uids) + staff.map { "delete(\"user:$it\")" }
            val r = createRow("messages", id, data, perms)
            if (!r.ok) {
                noteError(r)
                main.post { snack(app, if (error.isNotEmpty()) tr(error) else tr("Message was not delivered")); fire() }
            } else if (fileId != null) {
                main.post { m.fileId = fileId }
            }
        }
    }

    private fun kindAct(k: MsgKind): Act = when (k) {
        MsgKind.IMAGE, MsgKind.STICKER_IMG, MsgKind.GIF -> Act.PHOTO
        MsgKind.VIDEO -> Act.VIDEO
        MsgKind.AUDIO -> Act.AUDIO
        MsgKind.VOICE -> Act.VOICE
        else -> Act.FILE
    }

    /** "Typing..." and friends for everybody in the chat. Rate limited. */
    fun act(chat: Chat, a: Act) {
        val cid = chat.cloudId ?: return
        val u = me ?: return
        val now = System.currentTimeMillis()
        val key = cid + a.name
        if (now - (lastAct[key] ?: 0L) < 3000L) return
        lastAct[key] = now
        val uids = memberUids(chat)
        io.execute {
            val id = hash36(cid + "|" + u)
            val data = JSONObject().put("chatId", cid).put("userId", u).put("name", Repo.profile.name).put("act", a.name).put("ts", now)
            val r = updateRow("activity", id, data)
            if (r.code == 404) createRow("activity", id, data, readPerms(uids) + listOf("update(\"user:$u\")", "delete(\"user:$u\")"))
        }
    }

    fun updateMessage(chat: Chat, m: Message) {
        val id = m.cloudId ?: return
        val u = me ?: return
        val map = reactions[id] ?: JSONObject()
        if (m.reaction.isNullOrEmpty()) map.remove(u) else map.put(u, m.reaction)
        reactions[id] = map
        val data = JSONObject().put("text", m.text.take(4000)).put("edited", m.edited).put("pinned", m.pinned).put("reactions", map.toString())
        io.execute { updateRow("messages", id, data) }
    }

    /** The sender, the owner and admins (with the delete right) may delete a message. */
    fun deleteMessage(chat: Chat, m: Message) {
        val id = m.cloudId ?: return
        if (m.senderUid != me && !Repo.can(chat, AdminRight.DELETE)) return
        io.execute { deleteRow("messages", id) }
    }

    /** A new admin may also delete the older messages (the last 600): the owner adds the permission to them. */
    private fun grantDelete(cid: String, admins: Set<String>) {
        var cursor: String? = null
        var total = 0
        while (total < 600) {
            val qs = mutableListOf(q("equal", "chatId", cid), q("orderDesc", "ts"), q("limit", null, 100))
            if (cursor != null) qs.add(q("cursorAfter", null, cursor))
            val rows = listRows("messages", qs)
            if (rows.isEmpty()) break
            rows.forEach { row ->
                val perms = ArrayList<String>()
                val pa = row.optJSONArray("\$permissions")
                if (pa != null) for (i in 0 until pa.length()) perms.add(pa.getString(i))
                val add = admins.map { "delete(\"user:$it\")" }.filter { it !in perms }
                if (add.isNotEmpty()) updateRow("messages", row.optString("\$id"), JSONObject(), perms + add)
            }
            total += rows.size
            cursor = rows.last().optString("\$id")
            if (rows.size < 100) break
        }
    }

    /** Tells the senders that I read their messages (double ticks on their side). */
    fun markRead(chat: Chat) {
        if (chat.ownerUid == Bot.ID) {
            var changed = false
            chat.messages.forEach { if (!it.outgoing && !it.read) { it.read = true; changed = true } }
            if (changed) { Repo.save(); fire() }
            return
        }
        val u = me ?: return
        val todo = chat.messages.filter { !it.outgoing && !it.read && it.cloudId != null }.take(40)
        if (todo.isEmpty()) return
        todo.forEach { it.read = true }
        io.execute {
            todo.forEach { m ->
                val id = m.cloudId ?: return@forEach
                val cur = readBy[id] ?: emptyList()
                if (u !in cur) {
                    val next = cur + u
                    readBy[id] = next
                    updateRow("messages", id, JSONObject().put("readBy", JSONArray(next)))
                }
            }
        }
    }

    // ---------------------------------------------------------------- people and chats
    fun searchUsers(text: String, cb: (List<JSONObject>) -> Unit) {
        val t = text.trim().removePrefix("@").lowercase()
        io.execute {
            val rows = if (t.length < 2) emptyList() else listRows("users", listOf(
                JSONObject().put("method", "or").put("values", JSONArray(listOf(q("startsWith", "username", t), q("startsWith", "name", text.trim())))),
                q("limit", null, 25)
            ))
            val res = rows.filter { it.optString("\$id") != me }
            main.post { res.forEach { users[it.optString("\$id")] = it }; cb(res) }
        }
    }

    /** Opens (or creates) the private chat with a person found by search. */
    fun openPrivate(user: JSONObject, cb: (Chat?) -> Unit) {
        val u = me ?: run { cb(null); return }
        val other = user.optString("\$id")
        val cid = hash36(listOf(u, other).sorted().joinToString("|"))
        io.execute {
            var row = getRow("chats", cid).json
            if (row == null || row.optString("\$id").isEmpty()) {
                val data = JSONObject().put("type", "private").put("title", "").put("description", "").put("ownerId", u)
                    .put("members", JSONArray(listOf(u, other))).put("link", "").put("isPublic", false).put("created", System.currentTimeMillis())
                val perms = readPerms(listOf(u, other)) + writePerms(listOf(u, other))
                val r = createRow("chats", cid, data, perms)
                if (!r.ok) { noteError(r); main.post { cb(null) }; return@execute }
                row = r.json
            }
            val finalRow = row
            main.post {
                if (!users.containsKey(other)) users[other] = user
                hidden().let { h -> if (h.remove(cid)) app.getSharedPreferences("cloud", Context.MODE_PRIVATE).edit().putStringSet("hidden", h).apply() }
                val chat = finalRow?.let { applyChatRow(it) }
                Repo.save()
                fire()
                cb(chat)
            }
        }
    }

    /** Publishes a group or channel created in the app. */
    fun publishChat(chat: Chat) {
        val u = me ?: return
        if (chat.type != ChatType.GROUP && chat.type != ChatType.CHANNEL) return
        if (chat.cloudId != null) return
        val cid = newId()
        chat.cloudId = cid
        chat.ownerUid = u
        chat.members.removeAll { it.id != Repo.ME_ID }
        chat.members.firstOrNull { it.id == Repo.ME_ID }?.uid = u
        val data = chatData(chat).put("created", System.currentTimeMillis())
        val perms = chatPerms(chat)
        val path = chat.avatarPath
        io.execute {
            var av = ""
            if (path != null) uploadFile(path, listOf("read(\"users\")"))?.let { av = it; avatarSent[cid] = path }
            data.put("avatar", av)
            val r = createRow("chats", cid, data, perms)
            if (!r.ok) {
                noteError(r)
                main.post { chat.cloudId = null; chat.ownerUid = null; snack(app, tr("The chat is saved on this phone only")) }
            } else main.post { chat.avatarFileId = av.ifEmpty { null }; pushedSig[cid] = chatSig(chat); adminSet[cid] = emptySet(); lastMembers[cid] = setOf(u); Repo.save(); ensureInvite(chat) }
        }
    }

    /** Sends changes of title, description, rights, admins, banned people, permissions and photo to the server (owner and admins). */
    fun pushChat(chat: Chat) {
        val cid = chat.cloudId ?: return
        if (me == null || chat.type == ChatType.PRIVATE || Repo.role(chat) == Role.MEMBER) return
        if (pushedSig[cid] == chatSig(chat) && avatarSent[cid] == chat.avatarPath) return
        pushChatNow(chat) { }
    }

    fun pushAll() {
        Repo.chats.filter { it.cloudId != null && it.type != ChatType.PRIVATE }.forEach { pushChat(it) }
    }

    /**
     * Saves my version of the chat. Members are merged with the server list: people who joined meanwhile (through the
     * join function or another admin) stay, only the changes made on this phone are applied.
     */
    private fun pushChatNow(chat: Chat, cb: (Boolean) -> Unit) {
        val cid = chat.cloudId ?: run { cb(false); return }
        val data = chatData(chat)
        val sig = chatSig(chat)
        val path = chat.avatarPath
        val localSet = memberUids(chat).toSet()
        val last = lastMembers[cid] ?: localSet
        val banned = chat.removed.mapNotNull { it.uid }.toSet()
        val pub = chat.isPublic
        val owner = chat.ownerUid
        val staff = staffOf(chat)
        val newAdmins = chat.members.filter { it.role == Role.ADMIN }.mapNotNull { it.uid }.toSet()
        val grant = if (chat.ownerUid == me) newAdmins - (adminSet[cid] ?: emptySet()) else emptySet()
        io.execute {
            if (path != null && avatarSent[cid] != path) {
                val fid = uploadFile(path, listOf("read(\"users\")"))
                if (fid != null) {
                    avatarSent[cid] = path
                    data.put("avatar", fid)
                    main.post { chat.avatarFileId = fid }
                }
            }
            val cur = getRow("chats", cid).json
            var merged = localSet.toList()
            if (cur != null && cur.optString("\$id") == cid) {
                val server = strings(cur.optJSONArray("members"))
                val adds = localSet - last
                val rems = last - localSet
                merged = (server + adds).distinct().filter { it !in rems && it !in banned }
            }
            data.put("members", JSONArray(merged))
            val r = updateRow("chats", cid, data, permsFrom(merged, pub, owner, staff))
            if (r.ok) {
                pushedSig[cid] = sig
                lastMembers[cid] = merged.toSet()
                adminSet[cid] = newAdmins
                if (grant.isNotEmpty()) grantDelete(cid, grant)
            } else noteError(r)
            main.post { if (r.ok) ensureInvite(chat); cb(r.ok) }
        }
    }

    fun addMember(chat: Chat, user: JSONObject, done: (Boolean) -> Unit) {
        if (chat.cloudId == null) { error = "Connect to the server first"; done(false); return }
        val uid = user.optString("\$id")
        if (chat.members.any { it.uid == uid }) { done(true); return }
        users[uid] = user
        val m = memberFor(chat, uid, false, adminsJson(chat))
        chat.members.add(m)
        chat.removed.removeAll { it.uid == uid }
        pushChatNow(chat) { ok ->
            if (ok) {
                Repo.service(chat, Repo.ME_NAME + " added " + m.name)
                Repo.save()
                fire()
            } else chat.members.remove(m)
            done(ok)
        }
    }

    /** Hides a chat for me; leaves it, or deletes it for everybody when I am the owner. */
    fun forget(chat: Chat) {
        val cid = chat.cloudId ?: return
        val sp = app.getSharedPreferences("cloud", Context.MODE_PRIVATE)
        val h = hidden()
        h.add(cid)
        sp.edit().putStringSet("hidden", h).apply()
        val u = me ?: return
        if (chat.type == ChatType.PRIVATE) return
        if (chat.ownerUid == u) {
            io.execute { deleteRow("chats", cid) }
        } else {
            val uids = memberUids(chat).filter { it != u }
            val staff = (listOfNotNull(chat.ownerUid) + chat.members.filter { it.role == Role.ADMIN }.mapNotNull { it.uid }).distinct()
            io.execute { updateRow("chats", cid, JSONObject().put("members", JSONArray(uids)), readPerms(uids) + writePerms(staff) + listOf("delete(\"user:${chat.ownerUid}\")")) }
        }
    }

    fun linkTaken(link: String, cb: (Boolean) -> Unit) {
        if (status != "online") { cb(false); return }
        io.execute {
            val rows = listRows("chats", listOf(q("equal", "link", link), q("limit", null, 1)))
            main.post { cb(rows.isNotEmpty()) }
        }
    }

    /** Public groups and channels by name or by link. */
    fun searchChats(text: String, cb: (List<JSONObject>) -> Unit) {
        val t = text.trim()
        io.execute {
            val rows = if (t.length < 3) emptyList() else {
                val slug = t.removePrefix(Repo.LINK).removePrefix("tgclone://").removePrefix("@").lowercase()
                listRows("chats", listOf(
                    q("equal", "isPublic", true),
                    JSONObject().put("method", "or").put("values", JSONArray(listOf(q("startsWith", "title", t), q("equal", "link", Repo.LINK + slug)))),
                    q("limit", null, 20)
                ))
            }
            main.post { cb(rows.filter { it.optString("type") != "private" }) }
        }
    }

    // ---------------------------------------------------------------- invite links (rivgram://+code)
    private fun inviteToken(link: String): String? = if (link.startsWith(Repo.LINK + "+")) link.removePrefix(Repo.LINK + "+") else null
    private fun inviteId(token: String) = hash36("i|$token")
    private fun inviteKey(token: String) = MessageDigest.getInstance("SHA-256").digest(("k|$token").toByteArray()).copyOf(16)

    /** The invite row is readable by everybody, so its content is encrypted with the secret code of the link. */
    private fun seal(token: String, json: String): String {
        val iv = ByteArray(12)
        java.security.SecureRandom().nextBytes(iv)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(inviteKey(token), "AES"), GCMParameterSpec(128, iv))
        return android.util.Base64.encodeToString(iv + c.doFinal(json.toByteArray()), android.util.Base64.NO_WRAP)
    }

    private fun unseal(token: String, blob: String): String? = try {
        val raw = android.util.Base64.decode(blob, android.util.Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(inviteKey(token), "AES"), GCMParameterSpec(128, raw.copyOfRange(0, 12)))
        String(c.doFinal(raw, 12, raw.size - 12))
    } catch (e: Exception) { null }

    /** Publishes (or refreshes) the invite row of a private group or channel. */
    private fun ensureInvite(chat: Chat) {
        val cid = chat.cloudId ?: return
        val token = inviteToken(chat.link) ?: return
        if (chat.isPublic || chat.type == ChatType.PRIVATE) return
        val owner = chat.ownerUid ?: return
        val staff = (listOf(owner) + chat.members.filter { it.role == Role.ADMIN }.mapNotNull { it.uid }).distinct()
        val payload = JSONObject().put("chatId", cid).put("title", chat.title).put("type", typeName(chat))
            .put("staff", JSONArray(staff)).put("members", chat.members.size).toString()
        val data = JSONObject().put("blob", seal(token, payload))
        io.execute {
            val id = inviteId(token)
            val r = createRow("invites", id, data, listOf("read(\"users\")", "update(\"user:$owner\")", "delete(\"user:$owner\")"))
            if (r.code == 409) updateRow("invites", id, data)
        }
    }

    /** Makes a new secret link; the old one stops working. */
    fun resetInvite(chat: Chat) {
        if (chat.cloudId == null || chat.ownerUid != me) return
        val old = inviteToken(chat.link)
        chat.link = Repo.makeLink(chat.title, false)
        if (old != null) io.execute { deleteRow("invites", inviteId(old)) }
        Repo.save()
        pushChat(chat)
    }

    /** Reads an invite link: who owns the chat and what it is called. Null when the link is wrong or was revoked. */
    fun resolveInvite(token: String, cb: (JSONObject?) -> Unit) {
        io.execute {
            val r = getRow("invites", inviteId(token))
            val blob = if (r.ok) r.json?.optString("blob") else null
            val plain = if (blob.isNullOrEmpty()) null else unseal(token, blob)
            val info = try { if (plain == null) null else JSONObject(plain) } catch (e: Exception) { null }
            main.post { cb(info) }
        }
    }

    fun joinInvite(token: String, info: JSONObject, cb: (String) -> Unit) {
        val cid = info.optString("chatId")
        if (Repo.chats.any { it.cloudId == cid }) { cb("member"); return }
        requestJoin(cid, strings(info.optJSONArray("staff")), cb, token)
    }

    /** Joins a public chat: the owner or an admin with the invite right accepts the request (their phone does it automatically). */
    fun join(row: JSONObject, cb: (String) -> Unit) {
        val u = me ?: run { cb("error"); return }
        val cid = row.optString("\$id")
        if (strings(row.optJSONArray("members")).contains(u)) { cb("member"); return }
        val staff = (listOf(row.optString("ownerId")) + jsonOf(row.optString("admins", "{}")).keys().asSequence().toList()).distinct()
        requestJoin(cid, staff, cb, "")
    }

    private fun requestJoin(cid: String, staff: List<String>, cb: (String) -> Unit, proof: String) {
        val u = me ?: run { cb("error"); return }
        io.execute {
            val id = hash36("j|$cid|$u")
            val data = JSONObject().put("chatId", cid).put("userId", u).put("name", Repo.profile.name).put("proof", proof)
            val perms = readPerms(listOf(u) + staff) + staff.map { "delete(\"user:$it\")" } + listOf("delete(\"user:$u\")")
            val r = createRow("joins", id, data, perms)
            main.post {
                if (r.ok || r.code == 409) {
                    cb("sent")
                    listOf(2500L, 8000L, 25000L, 90000L).forEach { d -> main.postDelayed({ io.execute { syncAll() } }, d) }
                } else { noteError(r); cb("error") }
            }
        }
    }

    private fun approveJoin(p: JSONObject) {
        val chat = Repo.chats.firstOrNull { it.cloudId == p.optString("chatId") } ?: return
        val role = Repo.role(chat)
        if (role == Role.MEMBER || (role == Role.ADMIN && !Repo.can(chat, AdminRight.INVITE))) return
        val uid = p.optString("userId")
        val rowId = p.optString("\$id")
        if (chat.members.any { it.uid == uid } || chat.removed.any { it.uid == uid }) {
            io.execute { deleteRow("joins", rowId) }
            return
        }
        ensureUsers(listOf(uid)) {
            val row = users[uid] ?: JSONObject().put("\$id", uid).put("name", p.optString("name", "?"))
            addMember(chat, row) { ok -> if (ok) io.execute { deleteRow("joins", rowId) } }
        }
    }

    private fun newsSeen(): Long = app.getSharedPreferences("cloud", Context.MODE_PRIVATE).getLong("newsSeen", 0L)
    private fun setNewsSeen(ts: Long) {
        if (ts > newsSeen()) app.getSharedPreferences("cloud", Context.MODE_PRIVATE).edit().putLong("newsSeen", ts).apply()
    }

    /** News written by the Rivgram team (table news) are delivered by the bot, oldest first. */
    private fun checkNews() {
        val seen = newsSeen()
        val rows = listRows("news", listOf(q("orderDesc", "ts"), q("limit", null, 5)))
        val fresh = rows.filter { it.optLong("ts") > seen }.sortedBy { it.optLong("ts") }
        val todo = if (seen == 0L) fresh.takeLast(1) else fresh
        if (todo.isEmpty()) return
        main.post {
            todo.forEach { Bot.news(app, it.optString("title"), it.optString("text")); setNewsSeen(it.optLong("ts")) }
        }
    }

    // ---------------------------------------------------------------- moderation: reports and notices
    private fun noticeSeen(): Long = app.getSharedPreferences("cloud", Context.MODE_PRIVATE).getLong("noticeSeen", 0L)
    private fun setNoticeSeen(ts: Long) {
        if (ts > noticeSeen()) app.getSharedPreferences("cloud", Context.MODE_PRIVATE).edit().putLong("noticeSeen", ts).apply()
    }

    private fun reasonText(code: String): String = when (code) {
        "flood" -> tr("too many messages in a short time")
        "repeat" -> tr("the same message repeated many times")
        "links" -> tr("too many links in one message")
        "reports" -> tr("many complaints from other users")
        "scam" -> tr("Scam")
        "abuse" -> tr("Abuse")
        else -> tr("Spam")
    }

    /** A notice written by the moderator function: shown by the Rivgram bot. */
    private fun handleNotice(p: JSONObject) {
        val ts = p.optLong("ts")
        if (ts <= noticeSeen()) return
        setNoticeSeen(ts)
        val code = p.optString("code")
        val name = p.optString("name")
        when (p.optString("kind")) {
            "limit" -> {
                val secs = p.optInt("secs")
                SpamGuard.lockFor(secs * 1000L)
                Bot.warn(app, reasonText(code), secs)
            }
            "removed" -> Bot.say(app, tr("Message removed") + "\n\n" + tr("Your message was removed because of") + ": " + reasonText(code) + ".\n\n" +
                tr("Please do not send repeated, mass or link-only messages. Repeated violations lead to longer pauses."))
            "suspect" -> Bot.say(app, tr("Suspicious message") + "\n\n" + name + " (" + p.optString("ref") + ")\n" + reasonText(code) +
                (p.optString("text").let { if (it.isNotBlank()) "\n" + it else "" }))
            "warn" -> Bot.say(app, tr("Spam warning") + "\n\n" + tr("Several users reported your messages as spam.") + " (" + p.optInt("count") + ")\n\n" +
                tr("Please do not send repeated, mass or link-only messages. Repeated violations lead to longer pauses."))
            "thanks" -> Bot.say(app, tr("Report received") + "\n\n" + tr("Thank you. We will check the report about") + " " + name + ".", false)
            "report" -> Bot.say(app, tr("Report") + "\n\n" + name + " (" + p.optString("ref") + ")\n" + tr("Reason") + ": " + reasonText(code) + "\n" +
                tr("Reports in 24 hours") + ": " + p.optInt("count") + (p.optString("text").let { if (it.isNotBlank()) "\n" + it else "" }))
            "auto" -> Bot.say(app, tr("Auto-moderation") + "\n\n" + name + " (" + p.optString("ref") + ")\n" + reasonText(code) + ". " + tr("Pause") + ": " + p.optInt("secs") + " " + tr("s") +
                (p.optString("text").let { if (it.isNotBlank()) "\n" + it else "" }))
        }
    }

    private fun checkNotices() {
        val u = me ?: return
        val rows = listRows("notices", listOf(q("equal", "userId", u), q("greaterThan", "ts", noticeSeen()), q("orderAsc", "ts"), q("limit", null, 20)))
        if (rows.isNotEmpty()) main.post { rows.forEach { handleNotice(it) } }
    }

    /** Complains about a person (for spam, scam or abuse). The server counts reports and tells the admins. */
    fun report(chat: Chat, m: Message?, targetUid: String?, targetName: String, reason: String) {
        val u = me
        val target = targetUid ?: m?.senderUid
        if (u == null || target == null) { snack(app, tr("No connection")); return }
        if (target == u) return
        val data = JSONObject().put("reporterId", u).put("reporterName", Repo.profile.name).put("targetId", target)
            .put("targetName", targetName.take(64)).put("chatId", chat.cloudId ?: "").put("chatTitle", chat.title.take(60))
            .put("messageId", m?.cloudId ?: "").put("text", (m?.text ?: "").take(300)).put("reason", reason)
            .put("ts", System.currentTimeMillis())
        io.execute {
            val r = createRow("reports", newId(), data, listOf("read(\"user:$u\")"))
            main.post { snack(app, if (r.ok) tr("Report sent. Thank you.") else tr("Could not send the report")) }
        }
    }

    private fun checkJoins(ids: List<String>) {
        if (ids.isEmpty()) return
        val rows = listRows("joins", listOf(q("equal", "chatId", *ids.take(50).toTypedArray()), q("limit", null, 100)))
        main.post { rows.forEach { approveJoin(it) } }
    }

    fun userRowToName(row: JSONObject): String = row.optString("name", "?")
}
