package com.rivgram.app

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ChatType { PRIVATE, BOT, GROUP, CHANNEL, SAVED }
enum class Role { OWNER, ADMIN, MEMBER }
enum class ViewMode { OWNER, ADMIN, MEMBER }
enum class MsgKind { TEXT, IMAGE, STICKER, FILE, AUDIO, VOICE, VIDEO, STICKER_IMG, PACK, GIF }

/** The 5 admin functions. */
enum class AdminRight(val label: String) {
    CHANGE_INFO("Change info"),
    DELETE("Delete messages"),
    BAN("Ban users"),
    INVITE("Invite via link"),
    PIN("Pin messages")
}

class Member(
    val id: Int,
    var name: String,
    var role: Role = Role.MEMBER,
    var title: String = "",
    val rights: MutableSet<AdminRight> = mutableSetOf(),
    val status: String = "online",
    var username: String = "",
    var phone: String = "",
    var bio: String = "",
    var lastSeen: Long = 0L,
    var uid: String? = null,
    var online: Boolean = false,
    var avatarPath: String? = null,
    var avatarFileId: String? = null
) {
    fun label(): String = when (role) {
        Role.OWNER -> "Owner"
        Role.ADMIN -> if (title.isBlank()) "Admin" else title
        Role.MEMBER -> ""
    }
}

class Profile {
    var name = ""
    var username = ""
    var bio = ""
    var emojiStatus = ""
    var phone = ""
    var avatarPath: String? = null
    var lastSeen = "Everybody"
    var addToGroups = "Everybody"
    var notifMessages = true
    var notifGroups = true
    var notifChannels = true
    var sounds = true
    var vibrate = true
    var bgColor = 0
    var textSize = 16
    var animations = true
    var bgImage: String? = null
    var corners = 14
    var language = if (java.util.Locale.getDefault().language == "ru") "ru" else "en"
}

class StickerPack(val id: Long, var name: String, val items: MutableList<String> = mutableListOf())

class Perms {
    var sendMessages = true
    var sendMedia = true
    var stickers = true
    var linkPreviews = true
    var addMembers = true
    var pin = false
    var changeInfo = false
    var slowSeconds = 0
}

class Message(
    val id: Int,
    var text: String,
    val outgoing: Boolean,
    val sender: String?,
    val time: String,
    var pinned: Boolean = false,
    var edited: Boolean = false,
    var views: Int = 0,
    val service: Boolean = false,
    var kind: MsgKind = MsgKind.TEXT,
    var path: String? = null,
    val ts: Long = System.currentTimeMillis(),
    var extra: String? = null,
    var fwd: String? = null,
    var reaction: String? = null,
    var replyTo: Int = 0,
    var read: Boolean = false,
    var cloudId: String? = null,
    var senderUid: String? = null,
    var fileId: String? = null
)

class Chat(val id: Int, var title: String, val type: ChatType) {
    var description = ""
    var isPublic = false
    var link = ""
    var notifications = true
    var signMessages = false
    var linkedGroup: String? = null
    var pinned = false
    var archived = false
    var blocked = false
    var cloudId: String? = null
    var ownerUid: String? = null
    var avatarFileId: String? = null
    var avatarPath: String? = null
    var created: Long = System.currentTimeMillis()
    val members = mutableListOf<Member>()
    val removed = mutableListOf<Member>()
    val perms = Perms()
    val messages = mutableListOf<Message>()
    val log = mutableListOf<String>()

    val kind: String get() = if (type == ChatType.CHANNEL) "channel" else "group"

    val subtitle: String
        get() = when (type) {
            ChatType.GROUP -> Lang.members(members.size)
            ChatType.CHANNEL -> Lang.subscribers(members.size)
            ChatType.BOT -> "bot"
            ChatType.SAVED -> ""
            ChatType.PRIVATE -> members.firstOrNull()?.statusText() ?: ""
            else -> ""
        }
}

object Repo {
    const val ME_ID = 0
    var profile = Profile()
    val ME_NAME: String get() = profile.name
    val ME_TITLE: String get() = profile.name
    val BG_NAMES = arrayOf("Default", "Sky", "Mint", "Sand", "Lavender", "Dark", "Dusk", "Ocean", "Sunrise")
    val BG_FROM = intArrayOf(0, 0xFFDFE7EE.toInt(), 0xFFE3F4E6.toInt(), 0xFFF6EBD9.toInt(), 0xFFEDE3F4.toInt(),
        0xFF1F2933.toInt(), 0xFF6A82FB.toInt(), 0xFF2BC0E4.toInt(), 0xFFFFB347.toInt())
    val BG_TO = intArrayOf(0, 0xFFDFE7EE.toInt(), 0xFFE3F4E6.toInt(), 0xFFF6EBD9.toInt(), 0xFFEDE3F4.toInt(),
        0xFF1F2933.toInt(), 0xFFFC5C7D.toInt(), 0xFFEAECC6.toInt(), 0xFFFFCC33.toInt())

    /** Chat wallpaper: theme color, solid/gradient preset, or the photo picked from the gallery (index 99). */
    fun bgDrawable(ctx: android.content.Context): android.graphics.drawable.Drawable {
        val p = profile
        val img = p.bgImage
        if (p.bgColor == 99 && isMedia(img)) {
            val bmp = Pics.load(img!!, 1080)
            if (bmp != null) {
                val dm = ctx.resources.displayMetrics
                return android.graphics.drawable.BitmapDrawable(ctx.resources, Pics.cropFill(bmp, dm.widthPixels, dm.heightPixels))
            }
        }
        val i = p.bgColor
        if (i <= 0 || i >= BG_NAMES.size) return android.graphics.drawable.ColorDrawable(ctx.col(R.color.chat_bg))
        return android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR, intArrayOf(BG_FROM[i], BG_TO[i]))
    }
    var viewMode = ViewMode.OWNER
    val chats = mutableListOf<Chat>()
    val packs = mutableListOf<StickerPack>()
    var nextChatId = 1
    var nextMsgId = 1
    var nextMemberId = 100
    private var file: java.io.File? = null

    /** Loads saved state from disk, or seeds the default chats on first launch. */
    fun load(dir: java.io.File) {
        val f = java.io.File(dir, "state.json")
        file = f
        mediaDir = java.io.File(dir, "media").also { it.mkdirs() }
        if (f.exists()) {
            try {
                Store.read(f.readText())
                purgeDemo()
                chats.forEach {
                    if (it.link.startsWith("t.me/")) it.link = LINK + it.link.removePrefix("t.me/")
                    if (it.link.startsWith("tgclone://")) it.link = LINK + it.link.removePrefix("tgclone://")
                }
                if (chats.isEmpty()) seed()
                else if (chats.none { it.type == ChatType.SAVED }) chats.add(Chat(nextChatId++, "Saved Messages", ChatType.SAVED).also { it.pinned = true })
            } catch (e: Exception) {
                // Keep the unreadable file instead of silently wiping the user's data.
                try { f.copyTo(java.io.File(dir, "state.json.bad"), overwrite = true) } catch (e2: Exception) { }
                chats.clear(); nextChatId = 1; nextMsgId = 1; nextMemberId = 100
                seed()
            }
        } else seed()
        save()
    }

    fun save() {
        val f = file ?: return
        try {
            val tmp = java.io.File(f.parentFile, "state.json.tmp")
            tmp.writeText(Store.write())
            if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() }
        } catch (e: Exception) { }
    }

    /** What the current viewer may send. Channels: staff only. Groups: members follow permissions. */
    fun allowed(chat: Chat, what: String): Boolean {
        if (chat.type == ChatType.CHANNEL) return role(chat) != Role.MEMBER
        if (chat.type != ChatType.GROUP) return true
        if (role(chat) != Role.MEMBER) return true
        val p = chat.perms
        return when (what) {
            "text" -> p.sendMessages
            "media" -> p.sendMessages && p.sendMedia
            "sticker" -> p.sendMessages && p.stickers
            else -> true
        }
    }

    fun previewsOn(chat: Chat): Boolean = chat.type != ChatType.GROUP || chat.perms.linkPreviews

    private fun seed() {
        chats.add(Chat(nextChatId++, "Saved Messages", ChatType.SAVED).also { it.pinned = true })
    }

    /** Old builds created demo bots, fake contacts and local people. They are removed for good. */
    private fun purgeDemo() {
        chats.removeAll { c ->
            c.cloudId == null && c.type != ChatType.SAVED && c.ownerUid != Bot.ID &&
                (c.type == ChatType.BOT || c.type == ChatType.PRIVATE || c.members.any { it.id != ME_ID && it.uid == null })
        }
    }

    fun byId(id: Int): Chat = chats.first { it.id == id }
    private val rnd = java.security.SecureRandom()

    /** Public chats get a readable link, private ones an unguessable random token. */
    /** Real links of this app (open it from a message or a browser): tgclone://name for public chats, tgclone://+code for private ones. */
    const val LINK = "rivgram://"

    fun makeLink(title: String, public: Boolean): String {
        if (public) {
            val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "chat" }
            return LINK + slug
        }
        val abc = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        val sb = StringBuilder(LINK + "+")
        repeat(16) { sb.append(abc[rnd.nextInt(abc.length)]) }
        return sb.toString()
    }

    var mediaDir: java.io.File? = null

    /** True only for files inside the app's own media folder. */
    fun isMedia(path: String?): Boolean {
        val d = mediaDir ?: return false
        if (path == null) return false
        return try { java.io.File(path).canonicalFile.parentFile == d.canonicalFile } catch (e: Exception) { false }
    }

    /** Deletes the files that belong to a message (its file and, for sticker packs, the copied stickers). */
    fun dropMedia(m: Message) {
        deleteMedia(m.path)
        if (m.kind == MsgKind.PACK) m.extra?.split('\n')?.drop(1)?.forEach { deleteMedia(it) }
    }

    fun deleteMedia(path: String?) {
        if (isMedia(path)) java.io.File(path!!).delete()
    }

    fun findMember(id: Int): Member? =
        chats.flatMap { it.members + it.removed }.firstOrNull { it.id == id }

    fun commonGroups(m: Member): List<Chat> =
        chats.filter { it.type == ChatType.GROUP && it.members.any { x -> x.id == m.id } }

    /** The one-to-one chat with a user; created on first use, shown in the list once it has messages. */
    /** True when you blocked this person (their private chat is blocked). */
    fun isBlocked(m: Member): Boolean =
        chats.any { it.type == ChatType.PRIVATE && it.blocked && it.members.firstOrNull()?.id == m.id }

    fun privateChat(m: Member): Chat {
        chats.firstOrNull { it.type == ChatType.PRIVATE && it.members.firstOrNull()?.id == m.id }?.let { return it }
        val c = Chat(nextChatId++, m.name, ChatType.PRIVATE)
        c.members.add(m)
        chats.add(0, c)
        return c
    }

    fun renameMe(n: String) {
        profile.name = n
        chats.forEach { c -> (c.members + c.removed).filter { it.id == ME_ID }.forEach { it.name = n } }
    }

    /** Wipes everything and restores the default chats. */
    fun reset() {
        mediaDir?.listFiles()?.forEach { it.delete() }
        chats.clear()
        packs.clear()
        nextChatId = 1; nextMsgId = 1; nextMemberId = 100
        profile = Profile()
        viewMode = ViewMode.OWNER
        seed()
        save()
    }

    fun find(id: Int): Chat? = chats.firstOrNull { it.id == id }
    fun nextMsg(): Int = nextMsgId++
    fun now(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

    fun create(title: String, type: ChatType, desc: String, public: Boolean, front: Boolean = true): Chat {
        val c = Chat(nextChatId++, title, type)
        c.description = desc
        c.isPublic = public
        c.link = makeLink(title, public)
        c.members.add(
            Member(ME_ID, ME_NAME, Role.OWNER, "Owner", AdminRight.values().toMutableSet(), "online")
        )
        log(c, "$ME_NAME created the ${c.kind}")
        if (front) chats.add(0, c) else chats.add(c)
        return c
    }

    fun service(chat: Chat, text: String) {
        chat.messages.add(Message(nextMsg(), text, false, null, now(), service = true))
    }

    fun log(chat: Chat, text: String) { chat.log.add(0, now() + "   " + text) }

    fun admin(chat: Chat): Member? = chat.members.firstOrNull { it.role == Role.ADMIN }

    fun role(chat: Chat): Role = if (chat.cloudId != null) {
        if (chat.type == ChatType.PRIVATE) Role.OWNER
        else (chat.members.firstOrNull { it.uid == Cloud.me }?.role ?: Role.MEMBER)
    } else when (viewMode) {
        ViewMode.OWNER -> Role.OWNER
        ViewMode.MEMBER -> Role.MEMBER
        ViewMode.ADMIN -> if (admin(chat) != null) Role.ADMIN else Role.MEMBER
    }

    fun can(chat: Chat, r: AdminRight): Boolean = when (role(chat)) {
        Role.OWNER -> true
        Role.ADMIN -> if (chat.cloudId != null) chat.members.firstOrNull { it.uid == Cloud.me }?.rights?.contains(r) == true
            else admin(chat)?.rights?.contains(r) == true
        Role.MEMBER -> false
    }

    fun viewerName(chat: Chat): String =
        if (chat.cloudId == null && role(chat) == Role.ADMIN) admin(chat)?.name ?: ME_NAME else ME_NAME

    fun promote(chat: Chat, m: Member) {
        m.role = Role.ADMIN
        m.rights.clear()
        m.rights.addAll(AdminRight.values())
        service(chat, "$ME_NAME promoted ${m.name} to admin")
        log(chat, "$ME_NAME promoted ${m.name} to admin")
        Cloud.pushChat(chat)
    }

    fun demote(chat: Chat, m: Member) {
        m.role = Role.MEMBER
        m.rights.clear()
        m.title = ""
        log(chat, "$ME_NAME dismissed ${m.name} from admins")
        Cloud.pushChat(chat)
    }

    fun remove(chat: Chat, m: Member) {
        chat.members.remove(m)
        m.role = Role.MEMBER
        m.rights.clear()
        chat.removed.add(m)
        service(chat, "${m.name} was removed")
        log(chat, "${Repo.viewerName(chat)} removed ${m.name}")
        Cloud.pushChat(chat)
    }

    fun restore(chat: Chat, m: Member) {
        chat.removed.remove(m)
        chat.members.add(m)
        log(chat, "${Repo.viewerName(chat)} restored ${m.name}")
        Cloud.pushChat(chat)
    }
}


fun Member.isOnline(): Boolean =
    (uid != null && uid == Cloud.me) ||
    (if (uid != null) online && System.currentTimeMillis() - lastSeen < 240_000L else status == "online") && !Repo.isBlocked(this)

/** When the person was last online (a stable made-up time until the server tells the real one). */
fun Member.seenAt(): Long {
    if (lastSeen == 0L && uid == null) lastSeen = System.currentTimeMillis() - 5 * 60_000L - (Math.abs(id.toLong() * 7919L) % (70L * 3600_000L))
    return lastSeen
}

/** "online", "last seen just now", "last seen 12 minutes ago", "last seen today at 14:30", "last seen yesterday at 09:10", "last seen 28.11.26". */
fun Member.statusText(): String {
    if (Repo.isBlocked(this)) return tr("last seen a long time ago")
    if (isOnline()) return tr("online")
    if (uid != null && lastSeen == 0L) return tr("last seen a long time ago")
    val t = seenAt()
    val diff = System.currentTimeMillis() - t
    if (diff < 60_000L) return tr("last seen just now")
    if (diff < 3_600_000L) return tr("last seen") + " " + Lang.minutesAgo((diff / 60_000L).toInt())
    val hm = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(t))
    val cal = java.util.Calendar.getInstance()
    cal.timeInMillis = t
    val today = java.util.Calendar.getInstance()
    fun same(a: java.util.Calendar, b: java.util.Calendar) =
        a.get(java.util.Calendar.YEAR) == b.get(java.util.Calendar.YEAR) && a.get(java.util.Calendar.DAY_OF_YEAR) == b.get(java.util.Calendar.DAY_OF_YEAR)
    if (same(cal, today)) return tr("last seen today at") + " " + hm
    today.add(java.util.Calendar.DAY_OF_YEAR, -1)
    if (same(cal, today)) return tr("last seen yesterday at") + " " + hm
    return tr("last seen") + " " + java.text.SimpleDateFormat("dd.MM.yy", java.util.Locale.getDefault()).format(java.util.Date(t))
}
