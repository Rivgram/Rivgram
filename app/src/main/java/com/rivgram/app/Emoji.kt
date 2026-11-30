package com.rivgram.app

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

/**
 * Emoji font (assets/fonts/emoji.ttf, color bitmap font). Text that contains an emoji gets this typeface
 * as its first font; Latin letters still come from the normal system fonts through fallback.
 */
/** Draws one run of emoji with the emoji font while the rest of the text keeps the normal font. */
class EmojiSpan(private val tf: android.graphics.Typeface) : android.text.style.MetricAffectingSpan() {
    override fun updateDrawState(p: android.text.TextPaint) { p.typeface = tf }
    override fun updateMeasureState(p: android.text.TextPaint) { p.typeface = tf }
}

object EmojiFont {
    private var tf: Typeface? = null
    private var tried = false

    @Synchronized
    fun typeface(ctx: Context): Typeface? {
        if (!tried) {
            tried = true
            try {
                tf = Typeface.createFromAsset(ctx.applicationContext.assets, "fonts/emoji.ttf")
            } catch (e: Throwable) {
                tf = null
            }
        }
        return tf
    }

    fun hasEmoji(cs: CharSequence?): Boolean {
        if (cs == null) return false
        var i = 0
        while (i < cs.length) {
            val cp = Character.codePointAt(cs, i)
            i += Character.charCount(cp)
            if (cp >= 0x1F000 || cp == 0xFE0F || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF || cp in 0x2300..0x23FF) return true
        }
        return false
    }

    private fun isEmojiCp(cp: Int) = cp >= 0x1F000 || cp == 0xFE0F || cp == 0x200D || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF || cp in 0x2300..0x23FF

    /** The same text where only emoji use the emoji font (times like 20:18 stay normal). */
    fun spanned(ctx: Context, cs: CharSequence?): CharSequence {
        if (cs == null) return ""
        val tf = typeface(ctx) ?: return cs
        if (!hasEmoji(cs)) return cs
        val sb = android.text.SpannableStringBuilder(cs)
        var i = 0
        var start = -1
        while (i < cs.length) {
            val cp = Character.codePointAt(cs, i)
            val n = Character.charCount(cp)
            if (isEmojiCp(cp)) { if (start < 0) start = i }
            else if (start >= 0) { sb.setSpan(EmojiSpan(tf), start, i, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); start = -1 }
            i += n
        }
        if (start >= 0) sb.setSpan(EmojiSpan(tf), start, cs.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return sb
    }

    fun apply(tv: TextView, force: Boolean = false) {
        if (tv.getTag(R.id.emoji_applied) != null) return
        if (!force && !hasEmoji(tv.text)) return
        val f = typeface(tv.context) ?: return
        val style = tv.typeface?.style ?: Typeface.NORMAL
        tv.setTypeface(f, style)
        tv.setTag(R.id.emoji_applied, true)
    }

    fun applyAll(v: View) {
        if (v is TextView) apply(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) applyAll(v.getChildAt(i))
    }

    /** Applies the emoji font to every screen, also to text that appears later (new messages, dialogs of the screen). */
    fun install(app: Application) {
        Thread { typeface(app) }.start()
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) {
                val decor = a.window.decorView
                if (decor.getTag(R.id.emoji_listener) == null) {
                    decor.setTag(R.id.emoji_listener, true)
                    decor.viewTreeObserver.addOnGlobalLayoutListener { applyAll(decor) }
                }
                decor.post { applyAll(decor) }
            }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }
}

object EmojiData {
    class Cat(val name: String, val icon: String, val items: List<String>)

    private var cats: List<Cat>? = null

    @Synchronized
    fun categories(ctx: Context): List<Cat> {
        cats?.let { return it }
        val out = mutableListOf<Cat>()
        try {
            ctx.assets.open("emoji.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { ln ->
                    val p = ln.split('\t')
                    if (p.size == 3) out.add(Cat(p[0], p[1], p[2].split(' ').filter { it.isNotEmpty() }))
                }
            }
        } catch (e: Exception) { }
        cats = out
        return out
    }

    fun recent(ctx: Context): List<String> =
        ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).getString("recent_emoji", "")!!
            .split(' ').filter { it.isNotEmpty() }

    fun addRecent(ctx: Context, e: String) {
        val list = recent(ctx).toMutableList()
        list.remove(e)
        list.add(0, e)
        ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit()
            .putString("recent_emoji", list.take(32).joinToString(" ")).apply()
    }
}

/** Rows of the emoji grid: category titles (full width) and emoji cells. */
class EmojiRowsAdapter(
    private val rows: List<Pair<Boolean, String>>,
    private val onPick: (String) -> Unit
) : RecyclerView.Adapter<EmojiRowsAdapter.VH>() {
    class VH(val tv: TextView) : RecyclerView.ViewHolder(tv)

    override fun getItemViewType(position: Int) = if (rows[position].first) 1 else 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val ctx = parent.context
        val tv = TextView(ctx)
        tv.layoutParams = RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT)
        if (viewType == 1) {
            tv.textSize = 13f
            tv.setTypeface(null, Typeface.BOLD)
            tv.setTextColor(ctx.col(R.color.text2))
            tv.setPadding(ctx.dp(12), ctx.dp(10), ctx.dp(12), ctx.dp(4))
        } else {
            tv.textSize = 26f
            tv.gravity = Gravity.CENTER
            tv.setPadding(0, ctx.dp(6), 0, ctx.dp(6))
        }
        return VH(tv)
    }

    override fun getItemCount() = rows.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val (isHeader, s) = rows[position]
        h.tv.text = s
        if (!isHeader) {
            EmojiFont.apply(h.tv, true)
            h.tv.setOnClickListener { onPick(s) }
        }
    }
}
