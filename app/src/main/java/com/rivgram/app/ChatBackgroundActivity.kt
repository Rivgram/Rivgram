package com.rivgram.app

import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts

/** Wallpaper picker: live preview, color and gradient presets, or a photo from the gallery. */
class ChatBackgroundActivity : BaseActivity() {
    override val screenTitle: String get() = tr("Chat Background")
    override val doneMenu: Boolean get() = true

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) saveImage(uri)
    }

    private fun reload() { content.removeAllViews(); render() }

    private fun saveImage(uri: Uri) {
        Thread {
            val f = copyUriToMedia(this, uri, "jpg", 25L * 1024 * 1024)
            runOnUiThread {
                if (isFinishing) { f?.delete(); return@runOnUiThread }
                if (f == null) {
                    snack(this, tr("Could not load the photo"))
                    return@runOnUiThread
                }
                val p = Repo.profile
                Repo.deleteMedia(p.bgImage)
                p.bgImage = f.absolutePath
                p.bgColor = 99
                Repo.save()
                reload()
            }
        }.start()
    }

    private fun swatch(index: Int): View {
        val p = Repo.profile
        val sel = p.bgColor == index
        val box = FrameLayout(this)
        val d = GradientDrawable()
        d.cornerRadius = dp(12).toFloat()
        if (index == 99) {
            d.setColor(0xFF607D8B.toInt())
        } else if (index == 0) {
            d.setColor(col(R.color.chat_bg))
        } else {
            d.orientation = GradientDrawable.Orientation.TL_BR
            d.colors = intArrayOf(Repo.BG_FROM[index], Repo.BG_TO[index])
        }
        if (sel) d.setStroke(dp(3), col(R.color.accent)) else d.setStroke(dp(1), col(R.color.divider))
        box.background = d
        val label = tv(if (index == 99) tr("Photo") else tr(Repo.BG_NAMES[index]), 11f, if (index == 0) col(R.color.text2) else 0xFFFFFFFF.toInt())
        box.addView(label, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.START).apply { setMargins(dp(8), 0, 0, dp(6)) })
        if (sel) {
            val iv = ImageView(this)
            iv.setImageResource(R.drawable.ic_tick_accent)
            box.addView(iv, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.TOP or Gravity.END).apply { setMargins(0, dp(6), dp(6), 0) })
        }
        box.setOnClickListener { p.bgColor = index; Repo.save(); reload() }
        return box
    }

    override fun render() {
        content.addView(previewBox(), LinearLayout.LayoutParams(MATCH, WRAP))
        content.gap()
        content.header(tr("Choose wallpaper"))
        val all = (0 until Repo.BG_NAMES.size).toMutableList()
        if (Repo.isMedia(Repo.profile.bgImage)) all.add(99)
        val holder = LinearLayout(this)
        holder.orientation = LinearLayout.VERTICAL
        holder.setBackgroundColor(col(R.color.bg))
        holder.setPadding(dp(10), dp(6), dp(10), dp(10))
        all.chunked(3).forEach { rowItems ->
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            rowItems.forEach { idx ->
                row.addView(swatch(idx), LinearLayout.LayoutParams(0, dp(96), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
            }
            repeat(3 - rowItems.size) {
                row.addView(View(this), LinearLayout.LayoutParams(0, dp(96), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
            }
            holder.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        content.addView(holder, LinearLayout.LayoutParams(MATCH, WRAP))
        content.gap()
        content.row(tr("Set from gallery"), null, R.drawable.ic_image, titleColor = col(R.color.accent)) {
            pickImage.launch("image/*")
        }
        content.gap(40)
    }
}
