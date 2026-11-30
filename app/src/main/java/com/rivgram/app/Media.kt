package com.rivgram.app

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

fun fmtTime(ms: Int): String {
    val s = ms / 1000
    return String.format("%d:%02d", s / 60, s % 60)
}

/** Thin player strip under the toolbar: play/pause, title, progress, close. Follows you through the app. */
class MiniPlayerBar(activity: Activity, anchor: View) {
    private val bar = LinearLayout(activity)
    private val playBtn = ImageButton(activity)
    private val title: TextView
    private val sub: TextView
    private val progress: ProgressBar
    private val eq = EqView(activity)
    private val listener: () -> Unit = { refresh() }

    init {
        val ctx: Context = activity
        bar.orientation = LinearLayout.VERTICAL
        bar.setBackgroundColor(ctx.col(R.color.bg))
        bar.visibility = View.GONE
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(ctx.dp(4), 0, ctx.dp(4), 0)
        playBtn.background = null
        playBtn.imageTintList = ColorStateList.valueOf(ctx.col(R.color.accent))
        playBtn.setOnClickListener { Player.pauseResume() }
        row.addView(playBtn, LinearLayout.LayoutParams(ctx.dp(44), ctx.dp(44)))
        val col = LinearLayout(ctx)
        col.orientation = LinearLayout.VERTICAL
        title = ctx.tv("", 14f, ctx.col(R.color.text), true)
        title.isSingleLine = true
        sub = ctx.tv("", 12f, ctx.col(R.color.text2))
        col.addView(title)
        col.addView(sub)
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(eq, LinearLayout.LayoutParams(ctx.dp(28), ctx.dp(24)))
        val close = ImageButton(ctx)
        close.setImageResource(R.drawable.ic_close)
        close.background = null
        close.setOnClickListener { Player.stop() }
        row.addView(close, LinearLayout.LayoutParams(ctx.dp(44), ctx.dp(44)))
        bar.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
        progress = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal)
        progress.max = 1000
        progress.progressTintList = ColorStateList.valueOf(ctx.col(R.color.accent))
        bar.addView(progress, LinearLayout.LayoutParams(MATCH, ctx.dp(2)))
        val line = View(ctx)
        line.setBackgroundColor(ctx.col(R.color.divider))
        bar.addView(line, LinearLayout.LayoutParams(MATCH, 1))
        val parent = anchor.parent as? ViewGroup
        parent?.addView(bar, parent.indexOfChild(anchor) + 1)
    }

    fun onResume() { Player.addListener(listener); refresh() }
    fun onPause() { Player.removeListener(listener) }

    private fun refresh() {
        if (Player.playingPath == null) { bar.visibility = View.GONE; return }
        bar.visibility = View.VISIBLE
        title.text = Player.title
        playBtn.setImageResource(if (Player.isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
        val d = Player.duration
        sub.text = fmtTime(Player.position) + " / " + fmtTime(d)
        progress.progress = if (d > 0) Player.position * 1000 / d else 0
        eq.active = Player.isPlaying
        eq.step()
    }
}

/** Telegram-style "Deleted. UNDO" strip instead of a confirmation window. */
object UndoBar {
    private var commit: (() -> Unit)? = null
    private var view: View? = null
    private val handler = Handler(Looper.getMainLooper())

    fun show(activity: Activity, text: String, bottomDp: Int, onUndo: () -> Unit, onCommit: () -> Unit) {
        flush()
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val bar = LinearLayout(activity)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        val bg = GradientDrawable()
        bg.setColor(0xFF323232.toInt())
        bg.cornerRadius = activity.dp(8).toFloat()
        bar.background = bg
        bar.setPadding(activity.dp(16), activity.dp(4), activity.dp(8), activity.dp(4))
        bar.elevation = activity.dp(8).toFloat()
        bar.addView(activity.tv(text, 15f, Color.WHITE), LinearLayout.LayoutParams(0, WRAP, 1f))
        val undo = activity.tv(tr("UNDO"), 14f, 0xFF64B5F6.toInt(), true)
        undo.setPadding(activity.dp(12), activity.dp(12), activity.dp(12), activity.dp(12))
        undo.setOnClickListener { dismiss(); onUndo() }
        bar.addView(undo)
        val lp = FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM)
        lp.setMargins(activity.dp(12), 0, activity.dp(12), activity.dp(bottomDp))
        root.addView(bar, lp)
        view = bar
        commit = onCommit
        handler.postDelayed({ flush() }, 5000)
    }

    private fun remove() {
        handler.removeCallbacksAndMessages(null)
        (view?.parent as? ViewGroup)?.removeView(view)
        view = null
    }

    fun dismiss() { remove(); commit = null }

    /** Makes the deletion final right now (called when the screen is left or a new strip appears). */
    fun flush() {
        val c = commit
        commit = null
        remove()
        c?.invoke()
    }
}

/** Video preview frames, cut in a background thread and cached. */
object Thumbs {
    private val cache = LruCache<String, Bitmap>(24)
    private val loading = HashSet<String>()

    fun get(path: String, onReady: () -> Unit): Bitmap? {
        cache.get(path)?.let { return it }
        synchronized(loading) { if (!loading.add(path)) return null }
        Thread {
            val b = make(path)
            if (b != null) cache.put(path, b)
            synchronized(loading) { loading.remove(path) }
            if (b != null) Handler(Looper.getMainLooper()).post(onReady)
        }.start()
        return null
    }

    fun durationText(path: String): String {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(path)
            fmtTime((r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION) ?: "0").toInt())
        } catch (e: Exception) {
            "0:00"
        } finally {
            try { r.release() } catch (e: Exception) { }
        }
    }

    private fun make(path: String): Bitmap? {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(path)
            val frame = r.getFrameAtTime(0) ?: return null
            val scale = Math.min(1f, 480f / Math.max(frame.width, frame.height))
            val out = Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt().coerceAtLeast(1), (frame.height * scale).toInt().coerceAtLeast(1), true)
            val b = out.copy(Bitmap.Config.ARGB_8888, true)
            val c = Canvas(b)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val cx = b.width / 2f
            val cy = b.height / 2f
            val rad = Math.min(b.width, b.height) * 0.14f
            p.color = 0x99000000.toInt()
            c.drawCircle(cx, cy, rad, p)
            p.color = Color.WHITE
            val tri = android.graphics.Path()
            tri.moveTo(cx - rad * 0.3f, cy - rad * 0.5f)
            tri.lineTo(cx - rad * 0.3f, cy + rad * 0.5f)
            tri.lineTo(cx + rad * 0.55f, cy)
            tri.close()
            c.drawPath(tri, p)
            return b
        } catch (e: Exception) {
            return null
        } finally {
            try { r.release() } catch (e: Exception) { }
        }
    }
}


/** Bars like Telegram's voice messages: played part in the accent colour; tap to seek. */
class WaveView @JvmOverloads constructor(ctx: Context, attrs: android.util.AttributeSet? = null) : View(ctx, attrs) {
    var bars: IntArray = IntArray(0)
        set(v) { field = v; invalidate() }
    var progress: Float = 0f
        set(v) { field = v; invalidate() }
    private var lastX = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    fun lastFraction(): Float = if (width > 0) (lastX / width).coerceIn(0f, 1f) else 0f

    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        lastX = e.x
        return super.onTouchEvent(e)
    }

    override fun onDraw(c: Canvas) {
        if (bars.isEmpty() || width == 0) return
        val bw = context.dp(3).toFloat()
        val gap = context.dp(2).toFloat()
        val step = bw + gap
        val n = Math.min(bars.size * 2, ((width + gap) / step).toInt())
        if (n <= 0) return
        val played = context.col(R.color.accent)
        val rest = (context.col(R.color.text2) and 0x00FFFFFF) or 0x88000000.toInt()
        for (i in 0 until n) {
            val v = bars[Math.min(bars.size - 1, i * bars.size / n)]
            val hh = Math.max(context.dp(3).toFloat(), v / 31f * height)
            val x = i * step
            p.color = if ((i + 0.5f) / n <= progress) played else rest
            c.drawRoundRect(x, (height - hh) / 2f, x + bw, (height + hh) / 2f, bw / 2f, bw / 2f, p)
        }
    }

    companion object {
        fun seeded(seed: Int, n: Int = 40): IntArray {
            val r = java.util.Random(seed.toLong())
            var prev = 14
            return IntArray(n) {
                prev = (prev + r.nextInt(15) - 7).coerceIn(5, 30)
                prev
            }
        }

        fun parse(csv: String?): IntArray? =
            csv?.split(',')?.mapNotNull { it.trim().toIntOrNull() }?.takeIf { it.size >= 8 }
                ?.map { it.coerceIn(3, 31) }?.toIntArray()
    }
}

/** Little jumping bars in the mini player while music plays. */
class EqView(ctx: Context) : View(ctx) {
    private val h = FloatArray(4) { 0.3f }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rnd = java.util.Random()
    var active = false

    fun step() {
        for (i in h.indices) h[i] = if (active) 0.25f + rnd.nextFloat() * 0.75f else 0.3f
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        p.color = context.col(R.color.accent)
        val bw = context.dp(3).toFloat()
        val gap = context.dp(3).toFloat()
        val total = h.size * bw + (h.size - 1) * gap
        var x = (width - total) / 2f
        for (v in h) {
            val hh = height * v
            c.drawRoundRect(x, height - hh - height * 0.1f, x + bw, height - height * 0.1f, bw / 2f, bw / 2f, p)
            x += bw + gap
        }
    }
}


/** Short message in a rounded bar at the top (instead of the grey system toast). */
object InfoBar {
    private var view: View? = null
    private val handler = Handler(Looper.getMainLooper())

    fun show(a: Activity, text: String) {
        remove()
        val root = a.findViewById<ViewGroup>(android.R.id.content) ?: return
        val t = TextView(a)
        t.text = text
        t.textSize = 14f
        t.setTextColor(Color.WHITE)
        t.gravity = Gravity.CENTER
        val bg = GradientDrawable()
        bg.setColor(0xE6323232.toInt())
        bg.cornerRadius = a.dp(20).toFloat()
        t.background = bg
        t.setPadding(a.dp(18), a.dp(10), a.dp(18), a.dp(10))
        t.elevation = a.dp(6).toFloat()
        val lp = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        lp.topMargin = a.dp(84)
        lp.leftMargin = a.dp(24)
        lp.rightMargin = a.dp(24)
        t.alpha = 0f
        t.translationY = -a.dp(12).toFloat()
        root.addView(t, lp)
        t.animate().alpha(1f).translationY(0f).setDuration(160).start()
        view = t
        handler.postDelayed({ hide() }, 2400)
    }

    private fun hide() {
        val v = view ?: return
        v.animate().alpha(0f).setDuration(200).withEndAction { if (view === v) remove() else (v.parent as? ViewGroup)?.removeView(v) }.start()
    }

    private fun remove() {
        handler.removeCallbacksAndMessages(null)
        (view?.parent as? ViewGroup)?.removeView(view)
        view = null
    }
}

/** Shows [text] as a bar when [ctx] is a visible screen, otherwise as a normal toast. */
fun snack(ctx: Context, text: String) {
    if (ctx is Activity && !ctx.isFinishing) InfoBar.show(ctx, text)
    else android.widget.Toast.makeText(ctx, text, android.widget.Toast.LENGTH_SHORT).show()
}
