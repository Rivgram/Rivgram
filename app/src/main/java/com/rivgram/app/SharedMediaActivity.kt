package com.rivgram.app

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout

/** Shared Media: photos and videos as a grid, then files, music, voice messages and links. */
class SharedMediaActivity : BaseActivity() {
    private lateinit var chat: Chat
    private var tab = 0
    override val screenTitle: String get() = tr("Shared Media")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        chat = Repo.find(intent.getIntExtra("id", -1)) ?: run { finish(); return }
    }

    private fun reload() { content.removeAllViews(); render() }

    override fun render() {
        val tabs = LinearLayout(this)
        tabs.orientation = LinearLayout.HORIZONTAL
        tabs.setBackgroundColor(col(R.color.bg))
        listOf(tr("Media"), tr("Files"), tr("Music"), tr("Voice"), tr("Links")).forEachIndexed { i, label ->
            val t = tv(label, 13f, if (i == tab) col(R.color.accent) else col(R.color.text2), i == tab)
            t.gravity = Gravity.CENTER
            t.setPadding(0, dp(14), 0, dp(14))
            t.setOnClickListener { tab = i; reload() }
            tabs.addView(t, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        content.addView(tabs, LinearLayout.LayoutParams(MATCH, WRAP))
        content.divider()
        val msgs = chat.messages.filter { !it.service }
        when (tab) {
            0 -> {
                val media = msgs.filter { (it.kind == MsgKind.IMAGE || it.kind == MsgKind.VIDEO) && Repo.isMedia(it.path) }
                if (media.isEmpty()) content.block(tr("No media"), 15f, col(R.color.text2))
                val cell = resources.displayMetrics.widthPixels / 3
                media.chunked(3).forEach { rowItems ->
                    val row = LinearLayout(this)
                    row.orientation = LinearLayout.HORIZONTAL
                    row.setBackgroundColor(col(R.color.bg))
                    rowItems.forEach { m ->
                        val iv = ImageView(this)
                        iv.scaleType = ImageView.ScaleType.CENTER_CROP
                        val bmp = if (m.kind == MsgKind.IMAGE) Pics.load(m.path!!, 300) else Thumbs.get(m.path!!) { reload() }
                        if (bmp != null) iv.setImageBitmap(bmp) else iv.setBackgroundColor(0xFF263238.toInt())
                        iv.setOnClickListener {
                            if (m.kind == MsgKind.IMAGE) startActivity(Intent(this, ImageViewerActivity::class.java).putExtra("chat", chat.id).putExtra("msg", m.id))
                            else startActivity(Intent(this, VideoActivity::class.java).putExtra("path", m.path))
                        }
                        row.addView(iv, LinearLayout.LayoutParams(cell - 2, cell - 2).apply { setMargins(1, 1, 1, 1) })
                    }
                    content.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
                }
            }
            1 -> {
                val files = msgs.filter { it.kind == MsgKind.FILE && Repo.isMedia(it.path) }
                if (files.isEmpty()) content.block(tr("No files"), 15f, col(R.color.text2))
                files.forEachIndexed { i, m ->
                    if (i > 0) content.divider()
                    content.row(m.text, android.text.format.Formatter.formatShortFileSize(this, java.io.File(m.path!!).length()) + "  " + m.time, R.drawable.ic_file) {
                        openFile(this, m.path!!)
                    }
                }
            }
            2 -> {
                val list = msgs.filter { it.kind == MsgKind.AUDIO && Repo.isMedia(it.path) }
                if (list.isEmpty()) content.block(tr("No music"), 15f, col(R.color.text2))
                list.forEachIndexed { i, m ->
                    if (i > 0) content.divider()
                    content.row(m.text, m.time, R.drawable.ic_play) { Player.play(this, m.path!!, m.text) }
                }
            }
            3 -> {
                val list = msgs.filter { it.kind == MsgKind.VOICE && Repo.isMedia(it.path) }
                if (list.isEmpty()) content.block(tr("No voice messages"), 15f, col(R.color.text2))
                list.forEachIndexed { i, m ->
                    if (i > 0) content.divider()
                    content.row(tr("Voice message"), m.text + "  " + m.time, R.drawable.ic_mic) { Player.play(this, m.path!!, tr("Voice message")) }
                }
            }
            else -> {
                val urls = msgs.mapNotNull { m -> firstUrl(m)?.let { it to m.time } }
                if (urls.isEmpty()) content.block(tr("No links"), 15f, col(R.color.text2))
                urls.forEachIndexed { i, (u, time) ->
                    if (i > 0) content.divider()
                    content.row(u, time, R.drawable.ic_link) { openUrl(this, u) }
                }
            }
        }
        content.gap(40)
    }
}
