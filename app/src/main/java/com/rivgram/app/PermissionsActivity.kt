package com.rivgram.app

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.SeekBar

private class Item(val title: String, val on: Boolean, val set: (Boolean) -> Unit)

class PermissionsActivity : BaseActivity() {
    private lateinit var chat: Chat
    private val steps = intArrayOf(0, 10, 30, 60, 300, 900, 3600)
    private val labels: Array<String>
        get() = arrayOf(tr("Off"), tr("10s"), tr("30s"), tr("1m"), tr("5m"), tr("15m"), tr("1h"))
    override val screenTitle: String get() = tr("Permissions")
    override val doneMenu: Boolean get() = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        chat = Repo.find(intent.getIntExtra("id", 0)) ?: run { finish(); return }
    }

    override fun render() {
        val p = chat.perms
        content.header(tr("What can members of this group do?"))
        val items = listOf(
            Item(tr("Send messages"), p.sendMessages, { v: Boolean -> p.sendMessages = v }),
            Item(tr("Send media"), p.sendMedia, { v: Boolean -> p.sendMedia = v }),
            Item(tr("Send stickers"), p.stickers, { v: Boolean -> p.stickers = v }),
            Item(tr("Link previews"), p.linkPreviews, { v: Boolean -> p.linkPreviews = v }),
            Item(tr("Add members"), p.addMembers, { v: Boolean -> p.addMembers = v }),
            Item(tr("Pin messages"), p.pin, { v: Boolean -> p.pin = v }),
            Item(tr("Change group info"), p.changeInfo, { v: Boolean -> p.changeInfo = v })
        )
        items.forEachIndexed { i, it0 ->
            val title = it0.title; val on = it0.on; val set = it0.set
            if (i > 0) content.divider()
            content.switchRow(title, null, on) { b ->
                set(b)
                Repo.log(chat, Repo.viewerName(chat) + " changed permission \"" + title + "\" to " + (if (b) "allowed" else "denied"))
            }
        }
        content.gap()

        content.header(tr("Slow mode"))
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setBackgroundColor(col(R.color.bg))
        box.setPadding(dp(16), dp(4), dp(16), dp(12))
        val lab = LinearLayout(this)
        labels.forEach {
            val t = tv(it, 12f, col(R.color.text2))
            t.gravity = Gravity.CENTER
            lab.addView(t, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        box.addView(lab, LinearLayout.LayoutParams(MATCH, WRAP))
        val bar = SeekBar(this)
        bar.max = steps.size - 1
        bar.progress = steps.indexOf(p.slowSeconds).coerceAtLeast(0)
        box.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))
        content.addView(box, LinearLayout.LayoutParams(MATCH, WRAP))
        val hint = tv(slowText(bar.progress), 13f, col(R.color.text2))
        hint.setPadding(dp(16), dp(8), dp(16), dp(12))
        hint.setBackgroundColor(col(R.color.screen_bg))
        content.addView(hint, LinearLayout.LayoutParams(MATCH, WRAP))
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, v: Int, fromUser: Boolean) {
                p.slowSeconds = steps[v]
                hint.text = slowText(v)
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {
                Repo.log(chat, Repo.viewerName(chat) + " set slow mode to " + labels[bar.progress])
            }
        })

        content.row(tr("Blacklist"), chat.removed.size.toString()) {
            startActivity(Intent(this, MembersActivity::class.java).putExtra("id", chat.id).putExtra("mode", "removed"))
        }
        content.note(tr("Admins are not affected by these restrictions. Use \"View as\" in the chat menu to test as a member."))
    }

    private fun slowText(i: Int): String =
        if (steps[i] == 0) tr("Members can send messages without delay.")
        else tr("Members can't send more than one message per ") + labels[i] + "."
}
