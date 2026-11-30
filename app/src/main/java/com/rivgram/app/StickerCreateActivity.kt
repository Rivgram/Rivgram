package com.rivgram.app

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import java.io.FileOutputStream

/** Make a sticker from your own photo: shape and an optional caption. */
class StickerCreateActivity : BaseActivity() {
    private var packId = -1L
    private var srcPath: String? = null
    private var src: Bitmap? = null
    private var shape = 1
    private var caption = ""
    private var preview: ImageView? = null
    override val screenTitle: String get() = tr("Create sticker")

    private val pick = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) { if (src == null) finish() } else load(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        packId = intent.getLongExtra("pack", -1L)
        if (savedInstanceState == null) pick.launch("image/*")
    }

    override fun onDestroy() {
        Repo.deleteMedia(srcPath)
        super.onDestroy()
    }

    private fun reload() { content.removeAllViews(); render() }

    private fun load(uri: Uri) {
        Thread {
            val f = copyUriToMedia(this, uri, "jpg", 25L * 1024 * 1024)
            runOnUiThread {
                if (isFinishing) { f?.delete(); return@runOnUiThread }
                if (f == null) {
                    snack(this, tr("Could not load the photo"))
                    if (src == null) finish()
                    return@runOnUiThread
                }
                Repo.deleteMedia(srcPath)
                srcPath = f.absolutePath
                src = Pics.load(f.absolutePath, 1024)
                reload()
            }
        }.start()
    }

    private fun save() {
        val bmp = src ?: return
        val out = Stickers.render(bmp, shape, caption)
        Thread {
            try {
                val f = Stickers.newFile("png")
                FileOutputStream(f).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
                runOnUiThread {
                    val pack = Stickers.pack(packId) ?: Stickers.createPack(Stickers.uniqueName(tr("My stickers")))
                    pack.items.add(f.absolutePath)
                    Repo.save()
                    snack(this, tr("Sticker added"))
                    finish()
                }
            } catch (e: Exception) {
                runOnUiThread { snack(this, tr("Could not save the sticker")) }
            }
        }.start()
    }

    override fun render() {
        val bmp = src
        if (bmp == null) {
            content.block(tr("Choose a photo for your sticker."), 15f, col(R.color.text2))
            content.row(tr("Choose photo"), null, R.drawable.ic_image, titleColor = col(R.color.accent)) { pick.launch("image/*") }
            return
        }
        val box = FrameLayout(this)
        box.setBackgroundColor(col(R.color.bg))
        val iv = ImageView(this)
        iv.setImageBitmap(Stickers.render(bmp, shape, caption))
        preview = iv
        box.addView(iv, FrameLayout.LayoutParams(dp(240), dp(240), Gravity.CENTER).apply { setMargins(0, dp(16), 0, dp(16)) })
        content.addView(box, LinearLayout.LayoutParams(MATCH, WRAP))
        content.row(tr("Change photo"), null, R.drawable.ic_image, titleColor = col(R.color.accent)) { pick.launch("image/*") }
        content.gap()

        content.header(tr("Shape"))
        listOf(tr("Square"), tr("Rounded"), tr("Circle")).forEachIndexed { i, label ->
            if (i > 0) content.divider()
            content.row(label, null, if (shape == i) R.drawable.ic_tick_accent else R.drawable.ic_circle_o) { shape = i; reload() }
        }
        content.gap()

        content.header(tr("Caption"))
        val e = EditText(this)
        e.setText(caption)
        e.hint = tr("Text on the sticker (optional)")
        e.limit(40)
        e.setTextColor(col(R.color.text))
        e.setHintTextColor(col(R.color.text2))
        e.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                caption = s.toString()
                preview?.setImageBitmap(Stickers.render(bmp, shape, caption))
            }
        })
        val card = LinearLayout(this)
        card.setBackgroundColor(col(R.color.bg))
        card.setPadding(dp(16), 0, dp(16), dp(8))
        card.addView(e, LinearLayout.LayoutParams(MATCH, WRAP))
        content.addView(card, LinearLayout.LayoutParams(MATCH, WRAP))
        content.gap(80)
        setFab(R.drawable.ic_check) { save() }
    }
}
