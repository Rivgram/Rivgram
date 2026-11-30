package com.rivgram.app

import android.os.Bundle
import androidx.appcompat.app.AlertDialog

class MembersActivity : BaseActivity() {
    private lateinit var chat: Chat
    private var mode = "all"
    override val screenTitle: String
        get() = when (mode) {
            "admins" -> tr("Administrators")
            "removed" -> tr("Removed users")
            else -> if (chat.type == ChatType.CHANNEL) tr("Subscribers") else tr("Members")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        chat = Repo.find(intent.getIntExtra("id", 0)) ?: run { finish(); return }
        mode = intent.getStringExtra("mode") ?: "all"
    }

    override fun render() {
        when (mode) {
            "removed" -> {
                if (chat.removed.isEmpty()) content.block(tr("No removed users"), 15f, col(R.color.text2))
                chat.removed.toList().forEach { m ->
                    content.memberRow(m, onClick = {
                        if (Repo.can(chat, AdminRight.BAN)) {
                            Sheet.show(this, m.name, listOf(
                                Sheet.Item(tr("Restore"), R.drawable.ic_person_add) {
                                    Repo.restore(chat, m); content.removeAllViews(); render()
                                }
                            ))
                        }
                    })
                }
            }
            "admins" -> {
                if (Repo.role(chat) == Role.OWNER) {
                    content.row(tr("Add Administrator"), null, R.drawable.ic_person_add, titleColor = col(R.color.accent)) {
                        val cands = chat.members.filter { it.role == Role.MEMBER }
                        if (cands.isEmpty()) return@row
                        pickList(tr("Add Administrator"), cands.map { it.name }) { i ->
                            memberActions(chat, cands[i]) { content.removeAllViews(); render() }
                        }
                    }
                    content.gap()
                }
                chat.members.filter { it.role != Role.MEMBER }.sortedBy { it.role.ordinal }.forEach { m ->
                    content.memberRow(m, onClick = { openUser(chat, m) }) { memberActions(chat, m) { content.removeAllViews(); render() } }
                }
                content.note(tr("Admins have up to 5 functions: change info, delete messages, ban users, invite via link, pin messages."))
            }
            else -> {
                chat.members.sortedBy { it.role.ordinal }.forEach { m ->
                    content.memberRow(m, onClick = { openUser(chat, m) }) { memberActions(chat, m) { content.removeAllViews(); render() } }
                }
            }
        }
    }
}
