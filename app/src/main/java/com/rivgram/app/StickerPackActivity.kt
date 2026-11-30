package com.rivgram.app

import android.content.Intent
import android.os.Bundle
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog

class StickerPackActivity : BaseActivity() {
    private lateinit var pack: StickerPack
    override val screenTitle: String get() = pack.name

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pack = Stickers.pack(intent.getLongExtra("pack", -1L)) ?: run { finish(); return }
    }

    private fun reload() { supportActionBar?.title = pack.name; content.removeAllViews(); render() }

    override fun render() {
        if (pack.items.isEmpty()) content.block(tr("This pack is empty"), 15f, col(R.color.text2))
        val holder = LinearLayout(this)
        holder.orientation = LinearLayout.VERTICAL
        holder.setBackgroundColor(col(R.color.bg))
        holder.setPadding(dp(8), dp(8), dp(8), dp(8))
        pack.items.chunked(4).forEach { rowItems ->
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            rowItems.forEach { path ->
                val iv = ImageView(this)
                iv.setImageBitmap(Pics.load(path, 256))
                iv.scaleType = ImageView.ScaleType.FIT_CENTER
                iv.setPadding(dp(6), dp(6), dp(6), dp(6))
                iv.setOnClickListener {
                    pickList(pack.name, listOf(tr("Send to chat"), tr("Delete sticker"))) { i ->
                        if (i == 0) Stickers.sendStickerTo(this, path)
                        else {
                            pack.items.remove(path)
                            Repo.deleteMedia(path)
                            Repo.save()
                            reload()
                        }
                    }
                }
                row.addView(iv, LinearLayout.LayoutParams(0, dp(84), 1f))
            }
            repeat(4 - rowItems.size) { row.addView(android.view.View(this), LinearLayout.LayoutParams(0, dp(84), 1f)) }
            holder.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        content.addView(holder, LinearLayout.LayoutParams(MATCH, WRAP))
        content.gap()
        content.row(tr("Add sticker"), null, R.drawable.ic_image, titleColor = col(R.color.accent)) {
            startActivity(Intent(this, StickerCreateActivity::class.java).putExtra("pack", pack.id))
        }
        content.divider()
        content.row(tr("Share pack"), null, R.drawable.ic_arrow_forward_gray, titleColor = col(R.color.accent)) {
            Stickers.sharePack(this, pack)
        }
        content.divider()
        content.row(tr("Rename"), null, R.drawable.ic_edit_gray) {
            promptText(tr("Rename"), pack.name, 40) { n -> if (n.isNotEmpty()) { pack.name = n; Repo.save(); reload() } }
        }
        content.divider()
        content.row(tr("Delete pack"), null, R.drawable.ic_delete, titleColor = col(R.color.danger)) {
            Sheet.confirm(this, tr("Delete pack?"), null, tr("Delete")) { Stickers.deletePack(pack); finish() }
        }
        content.gap(40)
    }
}
