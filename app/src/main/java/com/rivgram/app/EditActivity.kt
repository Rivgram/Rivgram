package com.rivgram.app

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog

class EditActivity : BaseActivity() {
    private lateinit var chat: Chat
    private var nameVal = ""
    private var descVal = ""
    override val screenTitle: String get() = if (chat.type == ChatType.CHANNEL) tr("Edit channel") else tr("Edit group")
    override val doneMenu: Boolean get() = true

    private val pickPhoto = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri: android.net.Uri? ->
        if (uri != null) {
            Thread {
                val f = copyUriToMedia(this, uri, "jpg", 25L * 1024 * 1024)
                runOnUiThread {
                    if (isFinishing) { f?.delete(); return@runOnUiThread }
                    if (f == null) { snack(this, tr("Could not load the photo")); return@runOnUiThread }
                    Repo.deleteMedia(chat.avatarPath)
                    chat.avatarPath = f.absolutePath
                    Repo.log(chat, Repo.viewerName(chat) + " changed the photo")
                    content.removeAllViews(); render()
                }
            }.start()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        chat = Repo.find(intent.getIntExtra("id", 0)) ?: run { finish(); return }
        nameVal = chat.title
        descVal = chat.description
    }

    override fun onDone() {
        val n = nameVal.trim()
        if (n.isEmpty()) { snack(this, tr("Name can't be empty")); return }
        if (n != chat.title) { Repo.log(chat, Repo.viewerName(chat) + " renamed the " + chat.kind + " to " + n); chat.title = n }
        if (descVal != chat.description) { Repo.log(chat, Repo.viewerName(chat) + " changed the description"); chat.description = descVal }
        finish()
    }

    private fun field(text: String, hint: String, max: Int, onText: (String) -> Unit): EditText {
        val e = EditText(this)
        e.limit(max)
        e.setText(text)
        e.hint = hint
        e.setTextColor(col(R.color.text))
        e.setHintTextColor(col(R.color.text2))
        e.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { onText(s.toString()) }
        })
        return e
    }

    override fun render() {
        val isChannel = chat.type == ChatType.CHANNEL
        val role = Repo.role(chat)
        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.setBackgroundColor(col(R.color.bg))
        top.gravity = android.view.Gravity.CENTER_VERTICAL
        top.setPadding(dp(16), dp(12), dp(16), dp(4))
        val avView = photoView(chat.avatarPath, 64, avatarView(chat.title, chat.id, 64))
        avView.setOnClickListener { pickPhoto.launch("image/*") }
        top.addView(avView)
        val name = field(nameVal, if (isChannel) tr("Channel name") else tr("Group name"), 64) { nameVal = it }
        top.addView(name, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(16) })
        content.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))
        val descBox = LinearLayout(this)
        descBox.setBackgroundColor(col(R.color.bg))
        descBox.setPadding(dp(16), 0, dp(16), dp(8))
        descBox.orientation = LinearLayout.VERTICAL
        descBox.addView(field(descVal, tr("Description (optional)"), 255) { descVal = it })
        content.addView(descBox, LinearLayout.LayoutParams(MATCH, WRAP))
        if (role == Role.MEMBER) { content.gap(40); return }
        content.gap()

        content.row(tr(if (isChannel) tr("Channel type") else tr("Group type")), if (chat.isPublic) tr("Public") else tr("Private")) {
            pickList(tr("Type"), listOf(tr("Public"), tr("Private"))) { i ->
                chat.isPublic = i == 0
                chat.link = Repo.makeLink(chat.title, chat.isPublic)
                Repo.log(chat, Repo.viewerName(chat) + " changed type to " + (if (chat.isPublic) "public" else "private"))
                content.removeAllViews(); render()
            }
        }
        if (isChannel) {
            content.divider()
            content.row(tr("Discussion"), chat.linkedGroup ?: tr("Add a group")) {
                val groups = Repo.chats.filter { it.type == ChatType.GROUP }
                pickList(tr("Discussion group"), groups.map { it.title }) { i ->
                    chat.linkedGroup = groups[i].title
                    Repo.log(chat, "Discussion group set to " + groups[i].title)
                    content.removeAllViews(); render()
                }
            }
            content.divider()
            content.switchRow(tr("Sign messages"), null, chat.signMessages) { chat.signMessages = it }
        }
        content.gap()

        content.row(tr("Administrators"), chat.members.count { it.role != Role.MEMBER }.toString(), R.drawable.ic_star) { open(MembersActivity::class.java, "admins") }
        content.divider()
        content.row(if (isChannel) tr("Subscribers") else tr("Members"), chat.members.size.toString(), R.drawable.ic_group) { open(MembersActivity::class.java, "all") }
        content.divider()
        if (!isChannel && Repo.can(chat, AdminRight.BAN)) {
            content.row(tr("Permissions"), null, R.drawable.ic_lock) { open(PermissionsActivity::class.java, "") }
            content.divider()
        }
        content.row(tr("Removed users"), chat.removed.size.toString(), R.drawable.ic_block) { open(MembersActivity::class.java, "removed") }
        content.divider()
        content.row(tr("Recent actions"), null, R.drawable.ic_list) { open(LogActivity::class.java, "") }
        content.gap(40)
    }

    private fun open(cls: Class<*>, mode: String) {
        startActivity(Intent(this, cls).putExtra("id", chat.id).putExtra("mode", mode))
    }
}
