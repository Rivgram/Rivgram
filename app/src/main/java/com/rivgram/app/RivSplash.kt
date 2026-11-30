package com.rivgram.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.view.View
import android.view.animation.LinearInterpolator

/**
 * The Rivgram logo (your picture) flies in once like a paper plane, lands with a small settle,
 * and then a light runs around it while something is loading.
 */
class RivSplash(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val logo: Bitmap? = Bot.logo(ctx)
    private var u = 1f
    private var spin = 0f
    private var loading = false
    private var progress = -1f
    private var onLanded: (() -> Unit)? = null

    private val flight = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1500
        interpolator = LinearInterpolator()
        addUpdateListener { u = it.animatedValue as Float; invalidate() }
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(a: Animator) { u = 1f; played = true; invalidate(); onLanded?.invoke() }
        })
    }
    private val sweep = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1300
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { spin = it.animatedValue as Float; if (loading) invalidate() }
    }

    companion object { var played = false }

    /** The logo flies in and lands; [done] is called when it has landed. */
    fun fly(done: (() -> Unit)? = null) {
        onLanded = done
        u = 0f
        flight.start()
    }

    /** First welcome page: flies in only the first time, afterwards it just stands. */
    fun playOnce() { if (played) { u = 1f; invalidate() } else fly() }

    /** 0..1 fills the ring around the logo (download), -1 goes back to the running light. */
    fun setProgress(p: Float) { progress = p; invalidate() }

    fun setLoading(on: Boolean) {
        loading = on
        if (on && !sweep.isStarted) sweep.start()
        if (!on) sweep.cancel()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        flight.cancel()
        sweep.cancel()
        super.onDetachedFromWindow()
    }

    private fun bez(t: Float, a: Float, b: Float, c: Float): Float = (1 - t) * (1 - t) * a + 2 * (1 - t) * t * b + t * t * c

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        if (w <= 0f) return
        val accent = context.col(R.color.accent)
        // loading light around the logo
        if (loading) {
            val ring = Path()
            ring.addRoundRect(RectF(w * 0.03f, w * 0.03f, w * 0.97f, w * 0.97f), w * 0.26f, w * 0.26f, Path.Direction.CW)
            p.style = Paint.Style.STROKE
            p.strokeCap = Paint.Cap.ROUND
            p.strokeWidth = w * 0.03f
            p.color = (accent and 0x00FFFFFF) or 0x33000000
            c.drawPath(ring, p)
            val pm = PathMeasure(ring, false)
            val len = pm.length
            val seg = Path()
            if (progress >= 0f) {
                pm.getSegment(0f, len * Math.min(1f, progress), seg, true)
            } else {
                val start = spin * len
                val end = start + len * 0.28f
                pm.getSegment(start, Math.min(end, len), seg, true)
                if (end > len) pm.getSegment(0f, end - len, seg, true)
            }
            p.color = accent
            c.drawPath(seg, p)
            p.style = Paint.Style.FILL
        }
        val bmp = logo ?: return
        val size = w * 0.80f
        val s = 1f - Math.pow(1.0 - Math.min(1f, u / 0.75f).toDouble(), 3.0).toFloat()
        val px = bez(s, -0.85f * w, -0.05f * w, 0f)
        val py = bez(s, 0.75f * w, 0.50f * w, 0f)
        var wob = 0f
        if (u > 0.75f) {
            val v = (u - 0.75f) / 0.25f
            wob = (1f - v) * Math.sin(v * 3.0 * Math.PI).toFloat() * 3f
        }
        val alpha = (255 * Math.min(1f, u / 0.12f)).toInt()
        // trail
        if (u < 0.8f) {
            p.style = Paint.Style.FILL
            for (k in 1..6) {
                val tt = s - k * 0.045f
                if (tt <= 0f) continue
                p.color = (accent and 0x00FFFFFF) or (((alpha * (1f - k / 7f) * 0.6f).toInt()) shl 24)
                c.drawCircle(w * 0.5f + bez(tt, -0.85f * w, -0.05f * w, 0f), w * 0.5f + bez(tt, 0.75f * w, 0.50f * w, 0f), w * 0.026f * (1f - k / 8f), p)
            }
        }
        c.save()
        c.translate(px, py)
        c.rotate((1f - s) * -30f + wob, w * 0.5f, w * 0.5f)
        val sc = 0.45f + 0.55f * s
        c.scale(sc, sc, w * 0.5f, w * 0.5f)
        p.alpha = alpha
        val l = (w - size) / 2f
        c.drawBitmap(bmp, null, RectF(l, l, l + size, l + size), p)
        p.alpha = 255
        c.restore()
    }
}
