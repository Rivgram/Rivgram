package com.rivgram.app

import org.json.JSONArray
import org.json.JSONObject

/** JSON (de)serialization of the whole app state. */
object Store {
    private fun JSONObject.str(k: String): String? = if (isNull(k)) null else getString(k)

    fun write(): String {
        val root = JSONObject()
        root.put("nextChat", Repo.nextChatId)
        root.put("nextMsg", Repo.nextMsgId)
        root.put("nextMember", Repo.nextMemberId)
        val arr = JSONArray()
        Repo.chats.forEach { arr.put(chatJson(it)) }
        root.put("chats", arr)
        val pk = JSONArray()
        Repo.packs.forEach { p -> pk.put(JSONObject().put("id", p.id).put("name", p.name).put("items", JSONArray(p.items))) }
        root.put("packs", pk)
        val p = Repo.profile
        root.put("profile", JSONObject()
            .put("name", p.name).put("emoji", p.emojiStatus).put("username", p.username).put("bio", p.bio).put("phone", p.phone)
            .put("avatar", p.avatarPath ?: JSONObject.NULL)
            .put("lastSeen", p.lastSeen).put("addToGroups", p.addToGroups)
            .put("nMsg", p.notifMessages).put("nGroups", p.notifGroups).put("nChannels", p.notifChannels)
            .put("sounds", p.sounds).put("vibrate", p.vibrate)
            .put("bgImage", p.bgImage ?: JSONObject.NULL).put("corners", p.corners).put("lang", p.language).put("bg", p.bgColor).put("textSize", p.textSize).put("anim", p.animations))
        return root.toString()
    }

    private fun memberJson(m: Member) = JSONObject()
        .put("id", m.id).put("name", m.name).put("role", m.role.name)
        .put("title", m.title).put("status", m.status)
        .put("rights", JSONArray(m.rights.map { it.name }))
        .put("username", m.username).put("phone", m.phone).put("bio", m.bio).put("lastSeen", m.lastSeen).put("uid", m.uid ?: JSONObject.NULL).put("online", m.online).put("avatarPath", m.avatarPath ?: JSONObject.NULL).put("avatarFileId", m.avatarFileId ?: JSONObject.NULL)

    private fun msgJson(m: Message) = JSONObject()
        .put("id", m.id).put("text", m.text).put("out", m.outgoing)
        .put("sender", m.sender ?: JSONObject.NULL).put("time", m.time)
        .put("pinned", m.pinned).put("edited", m.edited).put("views", m.views)
        .put("service", m.service).put("kind", m.kind.name).put("ts", m.ts).put("extra", m.extra ?: JSONObject.NULL).put("fwd", m.fwd ?: JSONObject.NULL).put("reaction", m.reaction ?: JSONObject.NULL).put("reply", m.replyTo).put("read", m.read).put("cloudId", m.cloudId ?: JSONObject.NULL).put("senderUid", m.senderUid ?: JSONObject.NULL).put("fileId", m.fileId ?: JSONObject.NULL)
        .put("path", m.path ?: JSONObject.NULL)

    private fun chatJson(c: Chat): JSONObject {
        val o = JSONObject()
        o.put("id", c.id).put("title", c.title).put("type", c.type.name)
        o.put("description", c.description).put("public", c.isPublic).put("link", c.link)
        o.put("notifications", c.notifications).put("sign", c.signMessages)
        o.put("linked", c.linkedGroup ?: JSONObject.NULL)
        o.put("pinned", c.pinned).put("archived", c.archived).put("blocked", c.blocked).put("cloudId", c.cloudId ?: JSONObject.NULL).put("ownerUid", c.ownerUid ?: JSONObject.NULL).put("avatarFileId", c.avatarFileId ?: JSONObject.NULL).put("avatar", c.avatarPath ?: JSONObject.NULL).put("created", c.created)
        val p = c.perms
        o.put("perms", JSONObject()
            .put("sendMessages", p.sendMessages).put("sendMedia", p.sendMedia)
            .put("stickers", p.stickers).put("linkPreviews", p.linkPreviews)
            .put("addMembers", p.addMembers).put("pin", p.pin)
            .put("changeInfo", p.changeInfo).put("slow", p.slowSeconds))
        o.put("members", JSONArray().also { a -> c.members.forEach { a.put(memberJson(it)) } })
        o.put("removed", JSONArray().also { a -> c.removed.forEach { a.put(memberJson(it)) } })
        o.put("messages", JSONArray().also { a -> c.messages.forEach { a.put(msgJson(it)) } })
        o.put("log", JSONArray(c.log))
        return o
    }

    private fun readMember(o: JSONObject): Member {
        val rights = mutableSetOf<AdminRight>()
        val ra = o.getJSONArray("rights")
        for (i in 0 until ra.length()) rights.add(AdminRight.valueOf(ra.getString(i)))
        return Member(o.getInt("id"), o.getString("name"), Role.valueOf(o.getString("role")),
            o.getString("title"), rights, o.getString("status"),
            o.optString("username", ""), o.optString("phone", ""), o.optString("bio", ""), o.optLong("lastSeen", 0L), o.str("uid"), o.optBoolean("online", false), o.str("avatarPath"), o.str("avatarFileId"))
    }

    private fun readMsg(o: JSONObject) = Message(
        o.getInt("id"), o.getString("text"), o.getBoolean("out"), o.str("sender"),
        o.getString("time"), o.getBoolean("pinned"), o.getBoolean("edited"),
        o.getInt("views"), o.getBoolean("service"),
        MsgKind.valueOf(o.getString("kind")), o.str("path"), o.optLong("ts", 0L), o.str("extra"), o.str("fwd"), o.str("reaction"), o.optInt("reply", 0), o.optBoolean("read", false), o.str("cloudId"), o.str("senderUid"), o.str("fileId")
    )

    fun read(text: String) {
        val root = JSONObject(text)
        Repo.chats.clear()
        Repo.packs.clear()
        val pks = root.optJSONArray("packs")
        if (pks != null) for (i in 0 until pks.length()) {
            val o = pks.getJSONObject(i)
            val sp = StickerPack(o.getLong("id"), o.getString("name"))
            val ia = o.getJSONArray("items")
            for (j in 0 until ia.length()) sp.items.add(ia.getString(j))
            Repo.packs.add(sp)
        }
        Repo.nextChatId = root.getInt("nextChat")
        Repo.nextMsgId = root.getInt("nextMsg")
        Repo.nextMemberId = root.getInt("nextMember")
        val pr = root.optJSONObject("profile")
        if (pr != null) {
            val p = Profile()
            p.name = pr.optString("name", p.name); p.username = pr.optString("username", "")
            p.emojiStatus = pr.optString("emoji", "")
            p.bio = pr.optString("bio", ""); p.phone = pr.optString("phone", p.phone)
            p.avatarPath = pr.str("avatar")
            p.lastSeen = pr.optString("lastSeen", p.lastSeen); p.addToGroups = pr.optString("addToGroups", p.addToGroups)
            p.notifMessages = pr.optBoolean("nMsg", true); p.notifGroups = pr.optBoolean("nGroups", true)
            p.notifChannels = pr.optBoolean("nChannels", true); p.sounds = pr.optBoolean("sounds", true)
            p.vibrate = pr.optBoolean("vibrate", true); p.language = pr.optString("lang", p.language); p.bgImage = if (pr.isNull("bgImage")) null else pr.optString("bgImage"); p.corners = pr.optInt("corners", 14); p.bgColor = pr.optInt("bg", 0)
            p.textSize = pr.optInt("textSize", 16); p.animations = pr.optBoolean("anim", true)
            Repo.profile = p
        }
        val arr = root.getJSONArray("chats")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val c = Chat(o.getInt("id"), o.getString("title"), ChatType.valueOf(o.getString("type")))
            c.description = o.getString("description")
            c.isPublic = o.getBoolean("public")
            c.link = o.getString("link")
            c.notifications = o.getBoolean("notifications")
            c.signMessages = o.getBoolean("sign")
            c.linkedGroup = o.str("linked")
            c.pinned = o.optBoolean("pinned", false)
            val cr = o.optLong("created", 0L)
            if (cr > 0) c.created = cr
            c.archived = o.optBoolean("archived", false)
            c.blocked = o.optBoolean("blocked", false)
            c.cloudId = o.str("cloudId")
            c.ownerUid = o.str("ownerUid")
            c.avatarFileId = o.str("avatarFileId")
            c.avatarPath = if (o.isNull("avatar")) null else o.optString("avatar")
            val p = o.getJSONObject("perms")
            c.perms.sendMessages = p.getBoolean("sendMessages")
            c.perms.sendMedia = p.getBoolean("sendMedia")
            c.perms.stickers = p.getBoolean("stickers")
            c.perms.linkPreviews = p.getBoolean("linkPreviews")
            c.perms.addMembers = p.getBoolean("addMembers")
            c.perms.pin = p.getBoolean("pin")
            c.perms.changeInfo = p.getBoolean("changeInfo")
            c.perms.slowSeconds = p.getInt("slow")
            val ma = o.getJSONArray("members")
            for (j in 0 until ma.length()) c.members.add(readMember(ma.getJSONObject(j)))
            val rm = o.getJSONArray("removed")
            for (j in 0 until rm.length()) c.removed.add(readMember(rm.getJSONObject(j)))
            val mm = o.getJSONArray("messages")
            for (j in 0 until mm.length()) c.messages.add(readMsg(mm.getJSONObject(j)))
            val la = o.getJSONArray("log")
            for (j in 0 until la.length()) c.log.add(la.getString(j))
            Repo.chats.add(c)
        }
    }
}
