package com.rivgram.app

import android.content.Intent
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout

/** All your sticker packs. */
class StickersActivity : BaseActivity() {
    override val screenTitle: String get() = tr("Stickers")

    private fun reload() { content.removeAllViews(); render() }

    override fun render() {
        if (Repo.packs.isEmpty()) content.block(tr("You have no stickers yet. Make your own from any photo."), 15f, col(R.color.text2))
        Repo.packs.forEachIndexed { i, p ->
            if (i > 0) content.divider()
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER_VERTICAL
            r.setBackgroundColor(col(R.color.bg))
            r.setPadding(dp(16), dp(10), dp(16), dp(10))
            val cover = ImageView(this)
            val bmp = p.items.firstOrNull()?.let { Pics.load(it, 128) }
            if (bmp != null) cover.setImageBitmap(bmp) else cover.setImageResource(R.drawable.ic_emoji)
            r.addView(cover, LinearLayout.LayoutParams(dp(48), dp(48)))
            val info = LinearLayout(this)
            info.orientation = LinearLayout.VERTICAL
            info.setPadding(dp(14), 0, 0, 0)
            info.addView(tv(p.name, 16f, col(R.color.text), true))
            info.addView(tv(p.items.size.toString() + " " + tr("stickers"), 13f, col(R.color.text2)))
            r.addView(info, LinearLayout.LayoutParams(0, WRAP, 1f))
            r.setOnClickListener {
                startActivity(Intent(this, StickerPackActivity::class.java).putExtra("pack", p.id))
            }
            content.addView(r, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        content.gap()
        content.row(tr("Create sticker"), null, R.drawable.ic_image, titleColor = col(R.color.accent)) {
            if (Repo.packs.isEmpty()) startActivity(Intent(this, StickerCreateActivity::class.java))
            else pickList(tr("Add to pack"), Repo.packs.map { it.name }) { i ->
                startActivity(Intent(this, StickerCreateActivity::class.java).putExtra("pack", Repo.packs[i].id))
            }
        }
        content.divider()
        content.row(tr("New sticker pack"), null, R.drawable.ic_person_add, titleColor = col(R.color.accent)) {
            promptText(tr("New sticker pack"), "", 40) { n ->
                if (n.isNotEmpty()) { Stickers.createPack(Stickers.uniqueName(n)); reload() }
            }
        }
        content.note(tr("Stickers are made from your photos. Send them in a chat, share a whole pack, or take a pack someone sent you."))
    }
}
