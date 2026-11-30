package com.rivgram.app

import android.content.Intent
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate

/** Chat appearance, like Telegram's "Chat Settings": text size, wallpaper, message corners, day/night. */
class ChatSettingsActivity : BaseActivity() {
    override val screenTitle: String get() = tr("Chat Settings")
    private lateinit var holder: LinearLayout

    private fun fillPreview() {
        holder.removeAllViews()
        holder.addView(previewBox(), LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun slider(min: Int, max: Int, value: Int, onChange: (Int) -> Unit) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setBackgroundColor(col(R.color.bg))
        row.setPadding(dp(16), dp(6), dp(16), dp(10))
        val bar = SeekBar(this)
        bar.max = max - min
        bar.progress = value - min
        val label: TextView = tv(value.toString(), 15f, col(R.color.text2))
        label.gravity = Gravity.END
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, v: Int, fromUser: Boolean) {
                label.text = (min + v).toString()
                onChange(min + v)
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) { Repo.save() }
        })
        row.addView(bar, LinearLayout.LayoutParams(0, WRAP, 1f))
        row.addView(label, LinearLayout.LayoutParams(dp(44), WRAP))
        content.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun themeSection() {
        val p = Repo.profile
        content.header(tr("Color theme"))
        val sv = android.widget.HorizontalScrollView(this)
        sv.isHorizontalScrollBarEnabled = false
        sv.setBackgroundColor(col(R.color.bg))
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(dp(12), dp(8), dp(12), dp(8))
        ThemeData.THEME_NAMES.forEachIndexed { i, name ->
            val card = LinearLayout(this)
            card.orientation = LinearLayout.VERTICAL
            card.gravity = Gravity.CENTER_HORIZONTAL
            card.setPadding(dp(6), dp(4), dp(6), dp(4))
            val pv = ThemePreview(this, i, Themes.accent)
            card.addView(pv, LinearLayout.LayoutParams(dp(78), dp(118)))
            val sel = i == Themes.theme
            val radio = android.widget.ImageView(this)
            radio.setImageResource(if (sel) R.drawable.ic_tick_accent else R.drawable.ic_circle_o)
            card.addView(radio, LinearLayout.LayoutParams(dp(24), dp(24)).apply { topMargin = dp(8) })
            if (sel) Anim.pop(radio)
            card.addView(tv(tr(name), 13f, if (sel) col(R.color.accent) else col(R.color.text), sel).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, 0)
            })
            card.setOnClickListener { Anim.pulse(card); card.postDelayed({ Themes.set(this, i, Themes.accent) }, 160) }
            row.addView(card)
        }
        sv.addView(row)
        content.addView(sv, LinearLayout.LayoutParams(MATCH, WRAP))
        content.divider()
        val acc = LinearLayout(this)
        acc.orientation = LinearLayout.HORIZONTAL
        acc.gravity = Gravity.CENTER_VERTICAL
        acc.setBackgroundColor(col(R.color.bg))
        acc.setPadding(dp(14), dp(12), dp(14), dp(14))
        ThemeData.ACCENTS.forEachIndexed { i, color ->
            val holder = android.widget.FrameLayout(this)
            val dot = android.view.View(this)
            val bg = android.graphics.drawable.GradientDrawable()
            bg.shape = android.graphics.drawable.GradientDrawable.OVAL
            bg.setColor(color)
            dot.background = bg
            holder.addView(dot, android.widget.FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER))
            if (i == Themes.accent) {
                val ring = android.view.View(this)
                val rb = android.graphics.drawable.GradientDrawable()
                rb.shape = android.graphics.drawable.GradientDrawable.OVAL
                rb.setColor(0)
                rb.setStroke(dp(2), color)
                ring.background = rb
                holder.addView(ring, android.widget.FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER))
                Anim.pop(ring)
            }
            holder.setOnClickListener { Anim.pulse(dot); holder.postDelayed({ Themes.set(this, Themes.theme, i) }, 140) }
            acc.addView(holder, LinearLayout.LayoutParams(0, dp(48), 1f))
        }
        content.addView(acc, LinearLayout.LayoutParams(MATCH, WRAP))
        content.gap()
    }

    override fun render() {
        val p = Repo.profile
        content.header(tr("Message text size"))
        slider(12, 24, p.textSize) { v -> p.textSize = v; fillPreview() }
        holder = LinearLayout(this)
        content.addView(holder, LinearLayout.LayoutParams(MATCH, WRAP))
        fillPreview()
        content.row(tr("Change Chat Wallpaper"), null, R.drawable.ic_image, titleColor = col(R.color.accent)) {
            startActivity(Intent(this, ChatBackgroundActivity::class.java))
        }
        content.gap()

        themeSection()

        content.header(tr("Message corners"))
        slider(0, 20, p.corners) { v -> p.corners = v; fillPreview() }
        content.gap()

        content.switchRow(tr("Animations"), null, p.animations) { p.animations = it }
        content.gap(40)
    }
}
