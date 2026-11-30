package com.rivgram.app

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.view.Menu
import android.view.MenuItem
import androidx.appcompat.app.AlertDialog

class UserActivity : BaseActivity() {
    private lateinit var user: Member
    private var fromChat: Chat? = null
    override val screenTitle: String get() = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fromChat = Repo.find(intent.getIntExtra("id", -1))
        val uid = intent.getIntExtra("uid", -1)
        user = fromChat?.members?.firstOrNull { it.id == uid } ?: Repo.findMember(uid) ?: run { finish(); return }
    }

    private fun reload() { content.removeAllViews(); render() }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.user, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.findItem(R.id.action_clear_user)?.title = tr("Clear history")
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_clear_user) {
            val pc = Repo.privateChat(user)
            pc.messages.forEach { Repo.dropMedia(it) }
            pc.messages.clear()
            reload()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun copyText(text: String, what: String) {
        val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("text", text))
        snack(this, tr(what))
    }

    override fun render() {
        content.setBackgroundColor(col(R.color.screen_bg))
        val pc = Repo.privateChat(user)
        val label = user.label()
        val status = user.statusText() + (if (label.isNotEmpty() && fromChat != null) ", " + tr(label).lowercase() else "")
        val actions = listOf(
            QuickAction(R.drawable.ic_message, tr("Write")) {
                val uid = user.uid
                if (uid != null && Cloud.me != null) {
                    Cloud.openPrivate(org.json.JSONObject().put("\$id", uid).put("name", user.name)) { chat ->
                        startActivity(Intent(this, ChatActivity::class.java).putExtra("id", chat?.id ?: pc.id))
                    }
                } else startActivity(Intent(this, ChatActivity::class.java).putExtra("id", pc.id))
            },
            QuickAction(if (pc.notifications) R.drawable.ic_bell_off else R.drawable.ic_o_bell,
                if (pc.notifications) tr("Mute") else tr("Unmute")) {
                pc.notifications = !pc.notifications
                Repo.save()
                reload()
            },
            QuickAction(R.drawable.ic_arrow_forward_gray, tr("Share")) {
                copyText(user.name + (if (user.username.isBlank()) "" else "\n@" + user.username), "Contact copied")
            },
            QuickAction(R.drawable.ic_list, tr("More")) { moreSheet(pc) }
        )
        content.addView(
            profile2023(memberAvatar(user, 96), user.name, status, user.isOnline(), false, actions),
            LinearLayout.LayoutParams(MATCH, WRAP)
        )

        val info = content.card()
        info.header(tr("Info"))
        info.infoRow(if (user.phone.isBlank()) tr("Hidden") else user.phone, tr("Mobile")) {
            if (user.phone.isNotBlank()) copyText(user.phone, "Phone number copied")
        }
        if (user.username.isNotBlank()) {
            info.divider()
            info.infoRow("@" + user.username, tr("Username")) { copyText("@" + user.username, "Username copied") }
        }
        if (user.bio.isNotBlank()) {
            info.divider()
            info.infoRow(user.bio, tr("Bio")) { copyText(user.bio, "Bio copied") }
        }
        info.divider()
        info.switchRow(tr("Notifications"), if (pc.notifications) tr("On") else tr("Off"), pc.notifications) {
            pc.notifications = it
            reload()
        }

        val groups = Repo.commonGroups(user)
        val media = content.card()
        media.row(tr("Shared Media"), mediaSummary(pc.messages.filter { !it.service }), R.drawable.ic_image) {
            startActivity(Intent(this, SharedMediaActivity::class.java).putExtra("id", pc.id))
        }
        media.divider()
        media.row(tr("Groups in common"), groups.size.toString(), R.drawable.ic_group) {
            if (groups.isEmpty()) return@row
            pickList(tr("Groups in common"), groups.map { it.title }) { i ->
                startActivity(Intent(this, ChatActivity::class.java).putExtra("id", groups[i].id))
            }
        }

        val chat = fromChat
        if (chat != null && Repo.role(chat) != Role.MEMBER && user.role != Role.OWNER) {
            val adm = content.card()
            adm.row(tr("Admin actions"), titleColor = col(R.color.accent)) {
                memberActions(chat, user) { reload() }
            }
        }
        content.gap(40)
    }

    /** Report and block live behind "More". */
    private fun moreSheet(pc: Chat) {
        val uid = user.uid
        val items = mutableListOf<Sheet.Item>()
        if (uid != null) items.add(Sheet.Item(tr("Report"), R.drawable.ic_campaign, false) {
            Sheet.show(this, tr("Report") + ": " + user.name, listOf(
                Sheet.Item(tr("Spam"), R.drawable.ic_campaign, false) { Cloud.report(pc, null, uid, user.name, "spam") },
                Sheet.Item(tr("Scam"), R.drawable.ic_block, false) { Cloud.report(pc, null, uid, user.name, "scam") },
                Sheet.Item(tr("Abuse"), R.drawable.ic_block, false) { Cloud.report(pc, null, uid, user.name, "abuse") }
            ))
        })
        items.add(Sheet.Item(if (pc.blocked) tr("Unblock") else tr("Block"), R.drawable.ic_block, !pc.blocked) {
            if (pc.blocked) { pc.blocked = false; Repo.save(); reload() }
            else Sheet.confirm(this, tr("Block user?"), tr("You will not be able to send messages to this user."), tr("Block")) {
                pc.blocked = true
                Repo.save()
                reload()
            }
        })
        Sheet.show(this, null, items)
    }
}
