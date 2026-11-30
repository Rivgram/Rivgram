package com.rivgram.app

import android.content.Intent
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout

class LanguageActivity : BaseActivity() {
    override val screenTitle: String get() = tr("Language")
    private val langs = listOf(Triple("en", "English", "English"), Triple("ru", "Русский", "Russian"))

    override fun render() {
        content.header(tr("Interface language"))
        langs.forEachIndexed { i, (code, native, english) ->
            if (i > 0) content.divider()
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER_VERTICAL
            r.setBackgroundColor(col(R.color.bg))
            r.setPadding(dp(16), dp(10), dp(16), dp(10))
            val col1 = LinearLayout(this)
            col1.orientation = LinearLayout.VERTICAL
            col1.addView(tv(native, 16f, col(R.color.text)))
            col1.addView(tv(english, 13f, col(R.color.text2)))
            r.addView(col1, LinearLayout.LayoutParams(0, WRAP, 1f))
            val sel = Repo.profile.language == code
            if (sel) {
                val iv = ImageView(this)
                iv.setImageResource(R.drawable.ic_tick_accent)
                r.addView(iv, LinearLayout.LayoutParams(dp(24), dp(24)))
            }
            r.isClickable = true
            r.setOnClickListener {
                if (!sel) {
                    Repo.profile.language = code
                    Repo.save()
                    startActivity(Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                }
            }
            content.addView(r, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        content.note(tr("The whole app switches to the chosen language."))
    }
}
