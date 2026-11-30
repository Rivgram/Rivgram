package com.rivgram.app

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.util.Locale

/**
 * "What's new" screen. In update mode it downloads the new APK inside the app (a ring fills around the logo)
 * and starts the installer; after the update it shows once what changed.
 */
class UpdateActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private var info: Updater.Info? = null
    private var whatsNew = false
    private lateinit var art: RivSplash
    private lateinit var action: TextView
    private lateinit var status: TextView
    private lateinit var bar: ProgressBar
    private var downloaded: File? = null
    private var working = false
    private var waitInstall = false

    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.apply(this)
        super.onCreate(savedInstanceState)
        whatsNew = intent.getBooleanExtra("whatsnew", false)
        info = if (whatsNew) Updater.whatsNew(this) else Updater.found
        val i = info
        if (i == null) { finish(); return }

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(col(R.color.bg))
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.setPadding(dp(28), dp(56), dp(28), dp(28))
        scroll.addView(box, FrameLayout.LayoutParams(MATCH, WRAP))

        art = RivSplash(this)
        box.addView(art, LinearLayout.LayoutParams(dp(150), dp(150)))
        art.fly()

        val title = tv(if (whatsNew) tr("What's new") else tr("Update available"), 28f, col(R.color.text), true)
        title.gravity = Gravity.CENTER
        title.setPadding(0, dp(22), 0, dp(6))
        box.addView(title, LinearLayout.LayoutParams(MATCH, WRAP))
        val ver = if (whatsNew) "Rivgram " + Updater.versionLabel(this)
        else Updater.versionLabel(this) + "   \u2192   " + i.version.replace("-", " ")
        val sub = tv(ver, 16f, col(R.color.accent), true)
        sub.gravity = Gravity.CENTER
        box.addView(sub, LinearLayout.LayoutParams(MATCH, WRAP))

        // what changed: every line slides in one after another
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(0, dp(26), 0, dp(10))
        box.addView(list, LinearLayout.LayoutParams(MATCH, WRAP))
        notesOf(i.notes).forEachIndexed { n, line ->
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = if (line.second) Gravity.CENTER_VERTICAL else Gravity.TOP
            row.setPadding(0, dp(7), 0, dp(7))
            if (line.second) {
                val t = tv(line.first, 15f, col(R.color.accent), true)
                row.addView(t, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
            } else {
                val ic = ImageView(this)
                ic.setImageResource(R.drawable.ic_check_circle)
                ic.imageTintList = ColorStateList.valueOf(col(R.color.accent))
                row.addView(ic, LinearLayout.LayoutParams(dp(22), dp(22)).apply { topMargin = dp(1); marginEnd = dp(12) })
                row.addView(tv(line.first, 16f, col(R.color.text)), LinearLayout.LayoutParams(0, WRAP, 1f))
            }
            row.alpha = 0f
            row.translationY = dp(26).toFloat()
            list.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
            row.animate().alpha(1f).translationY(0f).setStartDelay(900L + n * 140L).setDuration(380)
                .setInterpolator(DecelerateInterpolator()).start()
        }

        if (!whatsNew && i.size > 0) {
            val size = tv(tr("Size") + ": " + String.format(Locale.US, "%.1f", i.size / 1048576.0) + " MB", 13f, col(R.color.text2))
            size.gravity = Gravity.CENTER
            size.setPadding(0, dp(10), 0, dp(4))
            box.addView(size, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        bar.max = 100
        bar.progressTintList = ColorStateList.valueOf(col(R.color.accent))
        bar.visibility = View.GONE
        box.addView(bar, LinearLayout.LayoutParams(MATCH, dp(6)).apply { topMargin = dp(14) })
        status = tv("", 14f, col(R.color.text2))
        status.gravity = Gravity.CENTER
        status.setPadding(0, dp(8), 0, dp(10))
        box.addView(status, LinearLayout.LayoutParams(MATCH, WRAP))

        action = tv(if (whatsNew) tr("Great") else tr("Update now"), 17f, 0xFFFFFFFF.toInt(), true)
        action.gravity = Gravity.CENTER
        val bg = GradientDrawable()
        bg.setColor(col(R.color.accent))
        bg.cornerRadius = dp(14).toFloat()
        action.background = bg
        action.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            }
            false
        }
        action.setOnClickListener { if (whatsNew) finish() else start() }
        action.alpha = 0f
        action.animate().alpha(1f).setStartDelay(700).setDuration(400).start()
        box.addView(action, LinearLayout.LayoutParams(MATCH, dp(54)).apply { topMargin = dp(8) })
        if (!whatsNew) {
            val later = tv(tr("Later"), 15f, col(R.color.text2))
            later.gravity = Gravity.CENTER
            later.setPadding(0, dp(16), 0, dp(8))
            later.setOnClickListener { if (!working) finish() }
            box.addView(later, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        setContentView(scroll)
    }

    /** Release notes (markdown) to short lines: (text, isHeading). */
    private fun notesOf(body: String): List<Pair<String, Boolean>> {
        val out = ArrayList<Pair<String, Boolean>>()
        body.lines().forEach { raw ->
            var l = raw.trim()
            if (l.isEmpty() || l == "-") return@forEach
            val head = l.startsWith("#")
            l = l.trimStart('#', ' ', '-', '*', '\u2022').replace("**", "").replace("`", "").replace("__", "").trim()
            if (l.isNotEmpty()) out.add(Pair(l, head))
        }
        return out.take(14)
    }

    private fun start() {
        val i = info ?: return
        if (working) return
        downloaded?.let { install(it); return }
        working = true
        action.alpha = 0.5f
        action.text = tr("Downloading...")
        bar.visibility = View.VISIBLE
        art.setProgress(0f)
        art.setLoading(true)
        Updater.download(this, i, { p ->
            runOnUiThread { bar.progress = p; art.setProgress(p / 100f); status.text = tr("Downloading") + " " + p + "%" }
        }) { f, err ->
            runOnUiThread {
                working = false
                if (f == null) {
                    art.setProgress(-1f)
                    art.setLoading(false)
                    bar.visibility = View.GONE
                    status.text = tr("Download failed") + (if (err != null) ": $err" else "")
                    action.alpha = 1f
                    action.text = tr("Try again")
                } else {
                    downloaded = f
                    art.setProgress(1f)
                    status.text = tr("Ready to install")
                    action.alpha = 1f
                    action.text = tr("Install")
                    action.animate().scaleX(1.06f).scaleY(1.06f).setDuration(220).setInterpolator(OvershootInterpolator()).withEndAction {
                        action.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
                    }.start()
                    install(f)
                }
            }
        }
    }

    private fun install(f: File) {
        if (!Updater.canInstall(this)) {
            waitInstall = true
            status.text = tr("Allow installing from Rivgram, then come back.")
            Updater.openInstallSettings(this)
            return
        }
        Updater.install(this, f)
    }

    override fun onResume() {
        super.onResume()
        val f = downloaded
        if (waitInstall && f != null && Updater.canInstall(this)) { waitInstall = false; Updater.install(this, f) }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
