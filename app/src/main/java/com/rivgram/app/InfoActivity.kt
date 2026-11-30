package com.rivgram.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog

class InfoActivity : BaseActivity() {
    private lateinit var chat: Chat
    private var tab = 0
    override val screenTitle: String get() = if (chat.type == ChatType.CHANNEL) tr("Channel info") else tr("Group info")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        chat = Repo.find(intent.getIntExtra("id", 0)) ?: run { finish(); return }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.info, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.findItem(R.id.action_edit)?.isVisible = Repo.can(chat, AdminRight.CHANGE_INFO) ||
            (chat.type == ChatType.GROUP && chat.perms.changeInfo)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_edit) {
            startActivity(Intent(this, EditActivity::class.java).putExtra("id", chat.id))
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun render() {
        invalidateOptionsMenu()
        content.setBackgroundColor(col(R.color.screen_bg))
        val role = Repo.role(chat)
        val isChannel = chat.type == ChatType.CHANNEL

        val online = chat.members.count { it.isOnline() }
        val sub = if (isChannel) (if (chat.isPublic) tr("public channel") else tr("private channel")) + ", " + Lang.subscribers(chat.members.size)
        else Lang.members(chat.members.size) + ", " + Lang.online(online)
        content.addView(
            profile2023(photoView(chat.avatarPath, 96, avatarView(chat.title, chat.id, 96)), chat.title, sub, false, false, quickActions()),
            LinearLayout.LayoutParams(MATCH, WRAP)
        )

        val info = content.card()
        info.header(if (isChannel) tr("Description") else tr("Info"))
        info.block(if (chat.description.isBlank()) tr("No description") else chat.description)
        if (chat.isPublic || Repo.can(chat, AdminRight.INVITE)) {
            info.divider()
            info.row(chat.link, tr("Copy")) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("link", chat.link))
                snack(this, tr("Link copied"))
            }
            if (!chat.isPublic && chat.link.startsWith(Repo.LINK + "+") && Repo.role(chat) == Role.OWNER) {
                info.divider()
                info.row(tr("Revoke invite link"), tr("The old link stops working"), R.drawable.ic_block, titleColor = col(R.color.danger)) {
                    Sheet.confirm(this, tr("Revoke invite link") + "?", tr("The old link stops working and a new one is created."), tr("Revoke")) {
                        Cloud.resetInvite(chat)
                        render0()
                    }
                }
            }
        }
        info.divider()
        info.switchRow(tr("Notifications"), if (chat.notifications) tr("On") else tr("Off"), chat.notifications) {
            chat.notifications = it
            render0()
        }

        val media = content.card()
        media.row(tr("Shared Media"), mediaSummary(chat.messages.filter { !it.service }), R.drawable.ic_image) {
            startActivity(Intent(this, SharedMediaActivity::class.java).putExtra("id", chat.id))
        }

        val people = content.card()
        if (isChannel) {
            people.header(tr("Members"))
            people.row(tr("Administrators"), chat.members.count { it.role != Role.MEMBER }.toString(), R.drawable.ic_star) { open("admins") }
            people.divider()
            people.row(tr("Subscribers"), chat.members.size.toString(), R.drawable.ic_group) { open("all") }
            if (Repo.can(chat, AdminRight.INVITE)) {
                people.divider()
                people.row(tr("Add Subscriber"), null, R.drawable.ic_person_add, valueColor = col(R.color.accent)) {
                    addMembersDialog(chat) { render0() }
                }
            }
        } else {
            people.header(Lang.members(chat.members.size))
            if (Repo.can(chat, AdminRight.INVITE) || chat.perms.addMembers) {
                people.row(tr("Add Member"), null, R.drawable.ic_person_add, titleColor = col(R.color.accent)) {
                    addMembersDialog(chat) { render0() }
                }
                people.divider()
            }
            chat.members.sortedBy { it.role.ordinal }.forEach { m ->
                people.memberRow(m, onClick = { openUser(chat, m) }) { memberActions(chat, m) { render0() } }
            }
        }

        val leave = tr(if (role == Role.OWNER) "Delete " + chat.kind else "Leave " + chat.kind)
        val danger = content.card()
        danger.row(leave, titleColor = col(R.color.danger)) {
            Sheet.confirm(this, leave + "?", null, tr("Yes")) {
                Cloud.forget(chat)
                Repo.chats.remove(chat)
                startActivity(Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            }
        }
        content.gap(40)
    }

    private fun quickActions(): List<QuickAction> {
        val l = mutableListOf<QuickAction>()
        val canAdd = Repo.can(chat, AdminRight.INVITE) || (chat.type == ChatType.GROUP && chat.perms.addMembers)
        if (canAdd) l.add(QuickAction(R.drawable.ic_person_add, tr(if (chat.type == ChatType.CHANNEL) "Add Subscriber" else "Add Member")) {
            addMembersDialog(chat) { render0() }
        })
        l.add(QuickAction(if (chat.notifications) R.drawable.ic_bell_off else R.drawable.ic_o_bell,
            if (chat.notifications) tr("Mute") else tr("Unmute")) {
            chat.notifications = !chat.notifications
            render0()
        })
        if (chat.link.isNotBlank()) l.add(QuickAction(R.drawable.ic_arrow_forward_gray, tr("Share link")) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("link", chat.link))
            snack(this, tr("Link copied"))
        })
        return l
    }

    private fun sharedTab() {
        val msgs = chat.messages
        var any = false
        when (tab) {
            1 -> msgs.filter { it.kind == MsgKind.IMAGE || it.kind == MsgKind.VIDEO }.forEach { m ->
                any = true
                content.row(if (m.kind == MsgKind.VIDEO) tr("Video") else tr("Photo"), m.time,
                    if (m.kind == MsgKind.VIDEO) R.drawable.ic_video else R.drawable.ic_image)
            }
            2 -> msgs.filter { it.kind == MsgKind.FILE || it.kind == MsgKind.AUDIO || it.kind == MsgKind.VOICE }.forEach { m ->
                any = true
                val icon = when (m.kind) {
                    MsgKind.FILE -> R.drawable.ic_file
                    MsgKind.AUDIO -> R.drawable.ic_headset
                    else -> R.drawable.ic_mic
                }
                content.row(if (m.kind == MsgKind.VOICE) tr("Voice message") else m.text, m.time, icon) {
                    val path = m.path
                    if (Repo.isMedia(path)) {
                        if (m.kind == MsgKind.FILE) openFile(this, path!!) else Player.play(this, path!!, if (m.kind == MsgKind.VOICE) tr("Voice message") else m.text)
                    }
                }
            }
            else -> msgs.forEach { m ->
                val u = firstUrl(m) ?: return@forEach
                any = true
                content.row(u, null, R.drawable.ic_link) { openUrl(this, u) }
            }
        }
        if (!any) content.block(tr("Nothing here yet"), 15f, col(R.color.text2))
    }

    private fun render0() { content.removeAllViews(); render() }
    private fun open(mode: String) {
        startActivity(Intent(this, MembersActivity::class.java).putExtra("id", chat.id).putExtra("mode", mode))
    }
}
