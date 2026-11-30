package com.rivgram.app

import android.content.Intent
import android.view.Gravity
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog

class ArchiveActivity : BaseActivity() {
    override val screenTitle: String get() = tr("Archived Chats")

    override fun render() {
        val list = Repo.chats.filter { it.archived }
        if (list.isEmpty()) content.block(tr("No archived chats"), 15f, col(R.color.text2))
        list.forEachIndexed { i, c ->
            if (i > 0) content.divider()
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER_VERTICAL
            r.setBackgroundColor(col(R.color.bg))
            r.setPadding(dp(14), dp(10), dp(14), dp(10))
            val av = avatarView(c.title, c.id, 48)
            bindAvatar(av, null, c)
            r.addView(av)
            val info = LinearLayout(this)
            info.orientation = LinearLayout.VERTICAL
            info.setPadding(dp(12), 0, 0, 0)
            info.addView(tv(chatTitle(c), 16f, col(R.color.text), true))
            val prev = tv("", 14f, col(R.color.text2))
            prev.text = previewOf(this, c.messages.lastOrNull { !it.service }, c)
            prev.isSingleLine = true
            info.addView(prev)
            r.addView(info, LinearLayout.LayoutParams(0, WRAP, 1f))
            r.setOnClickListener { startActivity(Intent(this, ChatActivity::class.java).putExtra("id", c.id)) }
            r.setOnLongClickListener {
                Sheet.show(this, chatTitle(c), listOf(
                    Sheet.Item(tr("Unarchive"), R.drawable.ic_archive_gray) {
                        c.archived = false
                        Repo.save()
                        content.removeAllViews(); render()
                    }
                ))
                true
            }
            content.addView(r, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        content.note(tr("Long press a chat to move it back."))
    }
}
