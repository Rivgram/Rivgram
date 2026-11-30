package com.rivgram.app

import android.app.Activity
import android.content.Context
import android.view.View

/** Colour themes (Classic, Cold, Dark, Graphite, AMOLED) and accent colours, chosen in Chat Settings. */
object Themes {
    var theme = 0
    var accent = 0
    var version = 0
    private val applied = java.util.WeakHashMap<Activity, Int>()
    private val idx = HashMap<Int, Int>()

    fun load(ctx: Context) {
        val p = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE)
        theme = p.getInt("theme", 0).coerceIn(0, ThemeData.THEME_NAMES.size - 1)
        accent = p.getInt("accent", 0).coerceIn(0, ThemeData.ACCENTS.size - 1)
    }

    fun styleRes(ctx: Context): Int = ctx.resources.getIdentifier("T${theme}A${accent}", "style", ctx.packageName)

    /** Call before super.onCreate of every screen. */
    fun apply(a: Activity) {
        a.setTheme(styleRes(a))
        applied[a] = version
    }

    /** Recreates a screen that was built with an older theme. */
    fun check(a: Activity) {
        val v = applied[a]
        if (v != null && v != version) a.recreate()
    }

    fun set(a: Activity, t: Int, ac: Int) {
        if (t == theme && ac == accent) return
        theme = t
        accent = ac
        a.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putInt("theme", t).putInt("accent", ac).apply()
        version++
        a.recreate()
    }

    fun isDark(): Boolean = ThemeData.DARK[theme]

    fun index(ctx: Context, resId: Int): Int {
        idx[resId]?.let { return it }
        val name = try { ctx.resources.getResourceEntryName(resId) } catch (e: Exception) { "" }
        val i = ThemeData.NAMES.indexOf(name)
        idx[resId] = i
        return i
    }

    fun color(i: Int): Int = ThemeData.COLORS[theme][accent][i]
    fun colorOf(t: Int, ac: Int, name: String): Int = ThemeData.COLORS[t][ac][ThemeData.NAMES.indexOf(name)]
}

/** Mini phone preview of a theme: top bar, chat background and two bubbles. */
class ThemePreview(ctx: Context, private val t: Int, private val a: Int) : View(ctx) {
    private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: android.graphics.Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = context.dp(10).toFloat()
        val clip = android.graphics.Path()
        clip.addRoundRect(android.graphics.RectF(0f, 0f, w, h), r, r, android.graphics.Path.Direction.CW)
        c.save()
        c.clipPath(clip)
        p.color = Themes.colorOf(t, a, "chat_bg")
        c.drawRect(0f, 0f, w, h, p)
        p.color = Themes.colorOf(t, a, "primary")
        c.drawRect(0f, 0f, w, h * 0.16f, p)
        val bubbleH = h * 0.14f
        val rr = bubbleH / 2.2f
        p.color = Themes.colorOf(t, a, "bubble_in")
        c.drawRoundRect(w * 0.10f, h * 0.30f, w * 0.68f, h * 0.30f + bubbleH, rr, rr, p)
        p.color = Themes.colorOf(t, a, "bubble_out")
        c.drawRoundRect(w * 0.32f, h * 0.50f, w * 0.90f, h * 0.50f + bubbleH, rr, rr, p)
        p.color = Themes.colorOf(t, a, "bubble_in")
        c.drawRoundRect(w * 0.10f, h * 0.70f, w * 0.52f, h * 0.70f + bubbleH, rr, rr, p)
        // tiny text lines
        p.color = Themes.colorOf(t, a, "text2") and 0x00FFFFFF or 0x66000000
        c.drawRoundRect(w * 0.16f, h * 0.345f, w * 0.52f, h * 0.365f, rr, rr, p)
        c.drawRoundRect(w * 0.38f, h * 0.545f, w * 0.74f, h * 0.565f, rr, rr, p)
        c.restore()
        p.style = android.graphics.Paint.Style.STROKE
        p.strokeWidth = context.dp(1).toFloat()
        p.color = Themes.colorOf(t, a, "divider")
        c.drawRoundRect(android.graphics.RectF(0.5f, 0.5f, w - 0.5f, h - 0.5f), r, r, p)
        p.style = android.graphics.Paint.Style.FILL
    }
}

/** Small reusable icon animations. */
object Anim {
    fun pulse(v: View) {
        v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(90).withEndAction {
            v.animate().scaleX(1f).scaleY(1f).setDuration(140)
                .setInterpolator(android.view.animation.OvershootInterpolator(3f)).start()
        }.start()
    }

    fun spin(v: View, then: (() -> Unit)? = null) {
        v.animate().rotationBy(360f).setDuration(380)
            .setInterpolator(android.view.animation.AccelerateDecelerateInterpolator())
            .withEndAction { then?.invoke() }.start()
    }

    fun pop(v: View) {
        v.scaleX = 0f
        v.scaleY = 0f
        v.animate().scaleX(1f).scaleY(1f).setDuration(260)
            .setInterpolator(android.view.animation.OvershootInterpolator(2.5f)).start()
    }
}
