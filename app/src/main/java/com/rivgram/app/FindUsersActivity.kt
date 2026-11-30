package com.rivgram.app

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import org.json.JSONObject

/** Search real people by name or @username: start a chat, or add a person to a group or channel. */
class FindUsersActivity : BaseActivity() {
    private var addTo: Chat? = null
    private var query = ""
    private var box: LinearLayout? = null
    private val handler = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null
    private var lastInvite = ""
    override val screenTitle: String get() = tr(if (addTo == null) "New Message" else "Add Member")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        addTo = Repo.find(intent.getIntExtra("addTo", -1))
        intent.getStringExtra("link")?.let { query = it }
    }

    override fun render() {
        Cloud.start(applicationContext)
        val e = EditText(this)
        e.setText(query)
        e.hint = tr("Search by name or @username")
        e.isSingleLine = true
        e.setTextColor(col(R.color.text))
        e.setHintTextColor(col(R.color.text2))
        e.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s.toString()
                pending?.let { handler.removeCallbacks(it) }
                val r = Runnable { search() }
                pending = r
                handler.postDelayed(r, 350)
            }
        })
        val card = LinearLayout(this)
        card.setBackgroundColor(col(R.color.bg))
        card.setPadding(dp(16), dp(4), dp(16), dp(4))
        card.addView(e, LinearLayout.LayoutParams(MATCH, WRAP))
        content.addView(card, LinearLayout.LayoutParams(MATCH, WRAP))
        content.divider()
        val b = LinearLayout(this)
        b.orientation = LinearLayout.VERTICAL
        box = b
        content.addView(b, LinearLayout.LayoutParams(MATCH, WRAP))
        if (Cloud.status != "online") {
            content.block(Cloud.statusText(), 15f, col(R.color.text2))
            content.row(tr("Try again"), null, R.drawable.ic_check, titleColor = col(R.color.accent)) {
                Cloud.retry(applicationContext)
                snack(this, tr("Connecting..."))
            }
        } else {
            val hint = tv(tr(if (addTo == null) "Type a name, @username or paste an invite link." else "Type at least two letters of a name or username."), 14f, col(R.color.text2))
            hint.setPadding(dp(16), dp(16), dp(16), dp(16))
            b.addView(hint)
        }
        if (query.isNotEmpty()) search()
    }

    private fun search() {
        val b = box ?: return
        if (Cloud.status != "online") return
        val inv = Regex("(?:rivgram|tgclone)://\\+([A-Za-z0-9]{8,64})").find(query)
        if (inv != null) {
            if (query != lastInvite) { lastInvite = query; openInvite(inv.groupValues[1]) }
            return
        }
        Cloud.searchUsers(query) { rows ->
            val bx = box ?: return@searchUsers
            bx.removeAllViews()
            if (addTo == null) searchPublic(bx)
            if (rows.isEmpty() && addTo != null) {
                val t = tv(tr(if (query.trim().length < 2) "Type at least two letters of a name or username." else "Nobody found"), 14f, col(R.color.text2))
                t.setPadding(dp(16), dp(16), dp(16), dp(16))
                bx.addView(t)
                return@searchUsers
            }
            if (rows.isNotEmpty()) {
                if (addTo == null) bx.addView(tv(tr("People"), 13f, col(R.color.accent), true).apply { setPadding(dp(16), dp(12), dp(16), dp(4)) })
                rows.forEach { row -> bx.addView(rowView(row), LinearLayout.LayoutParams(MATCH, WRAP)) }
            }
        }
    }

    private fun openInvite(token: String) {
        Cloud.resolveInvite(token) { info ->
            if (info == null) { snack(this, tr("This invite link is not valid or was revoked")); return@resolveInvite }
            val title = info.optString("title")
            val existing = Repo.chats.firstOrNull { it.cloudId == info.optString("chatId") }
            if (existing != null) {
                startActivity(Intent(this, ChatActivity::class.java).putExtra("id", existing.id))
                finish()
                return@resolveInvite
            }
            Sheet.confirm(this, tr("Join") + " \u00AB" + title + "\u00BB?", tr("You will be added to the chat automatically."), tr("Join"), false) {
                Cloud.joinInvite(token, info) { res ->
                    if (res == "sent") { snack(this, tr("Done. You will be added in a few seconds.")); finish() }
                    else snack(this, tr(Cloud.error.ifEmpty { "No connection" }))
                }
            }
        }
    }

    /** Public groups and channels (by name or link) with a Join button. */
    private fun searchPublic(bx: LinearLayout) {
        val text = query
        Cloud.searchChats(text) { chats ->
            if (chats.isEmpty() || text != query) return@searchChats
            bx.addView(tv(tr("Groups and channels"), 13f, col(R.color.accent), true).apply { setPadding(dp(16), dp(12), dp(16), dp(4)) }, 0)
            chats.forEachIndexed { i, c -> bx.addView(chatRowView(c), i + 1, LinearLayout.LayoutParams(MATCH, WRAP)) }
        }
    }

    private fun chatRowView(row: JSONObject): LinearLayout {
        val title = row.optString("title", "?")
        val isChannel = row.optString("type") == "channel"
        val count = row.optJSONArray("members")?.length() ?: 0
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setBackgroundColor(col(R.color.bg))
        r.setPadding(dp(16), dp(8), dp(16), dp(8))
        r.addView(avatarView(title, title.hashCode(), 44))
        val info = LinearLayout(this)
        info.orientation = LinearLayout.VERTICAL
        info.setPadding(dp(12), 0, 0, 0)
        info.addView(tv(title, 16f, col(R.color.text), true))
        info.addView(tv((if (isChannel) Lang.subscribers(count) else Lang.members(count)) + "  " + row.optString("link"), 13f, col(R.color.text2)))
        r.addView(info, LinearLayout.LayoutParams(0, WRAP, 1f))
        val join = tv(tr("JOIN"), 13f, col(R.color.accent), true)
        join.setPadding(dp(12), dp(8), dp(12), dp(8))
        r.addView(join)
        r.setOnClickListener {
            Cloud.join(row) { res ->
                when (res) {
                    "member" -> {
                        val c = Repo.chats.firstOrNull { it.cloudId == row.optString("\$id") }
                        if (c != null) { startActivity(Intent(this, ChatActivity::class.java).putExtra("id", c.id)); finish() }
                    }
                    "sent" -> { snack(this, tr("Done. You will be added in a few seconds.")); join.text = tr("SENT") }
                    else -> snack(this, tr(Cloud.error.ifEmpty { "No connection" }))
                }
            }
        }
        return r
    }

    private fun rowView(row: JSONObject): LinearLayout {
        val name = row.optString("name", "?")
        val m = Member(0, name, status = "offline")
        m.uid = row.optString("\$id")
        m.lastSeen = row.optLong("lastSeen", 0L)
        m.online = row.optBoolean("online", false)
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setBackgroundColor(col(R.color.bg))
        r.setPadding(dp(16), dp(8), dp(16), dp(8))
        r.addView(avatarView(name, name.hashCode(), 44))
        val info = LinearLayout(this)
        info.orientation = LinearLayout.VERTICAL
        info.setPadding(dp(12), 0, 0, 0)
        info.addView(tv(name, 16f, col(R.color.text), true))
        val un = row.optString("username")
        info.addView(tv((if (un.isNotEmpty()) "@$un  " else "") + m.statusText(), 13f, if (m.isOnline()) col(R.color.accent) else col(R.color.text2)))
        r.addView(info, LinearLayout.LayoutParams(0, WRAP, 1f))
        r.setOnClickListener {
            val target = addTo
            if (target == null) {
                Cloud.openPrivate(row) { chat ->
                    if (chat == null) snack(this, tr(Cloud.error.ifEmpty { "No connection" }))
                    else {
                        startActivity(Intent(this, ChatActivity::class.java).putExtra("id", chat.id))
                        finish()
                    }
                }
            } else {
                Cloud.addMember(target, row) { ok ->
                    if (ok) { snack(this, tr("Member added")); finish() }
                    else snack(this, tr(Cloud.error.ifEmpty { "No connection" }))
                }
            }
        }
        return r
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
