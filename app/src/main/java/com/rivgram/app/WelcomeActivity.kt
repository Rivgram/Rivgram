package com.rivgram.app

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView

/** Animated pictures for the welcome pages: plane, speed, heart, bolt, lock, cloud. Drawn in code, no image files. */
class WelcomeArt(ctx: Context, private val kind: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = 0f
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2600
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    private fun poly(w: Float, vararg xy: Float): Path {
        val path = Path()
        for (i in 0 until xy.size / 2) {
            if (i == 0) path.moveTo(xy[0] * w, xy[1] * w) else path.lineTo(xy[i * 2] * w, xy[i * 2 + 1] * w)
        }
        path.close()
        return path
    }

    private fun shade(color: Int, f: Float): Int {
        val r = ((color shr 16 and 0xFF) * f).toInt().coerceIn(0, 255)
        val g = ((color shr 8 and 0xFF) * f).toInt().coerceIn(0, 255)
        val b = ((color and 0xFF) * f).toInt().coerceIn(0, 255)
        return (color and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
    }

    /** Folded paper plane: three facets, a different shape from the usual messenger logos. */
    private fun plane(c: Canvas, w: Float, color: Int) {
        p.style = Paint.Style.FILL
        p.color = color
        c.drawPath(poly(w, 0.78f, 0.24f, 0.22f, 0.46f, 0.46f, 0.54f), p)
        p.color = shade(color, 0.88f)
        c.drawPath(poly(w, 0.78f, 0.24f, 0.46f, 0.54f, 0.57f, 0.78f), p)
        p.color = shade(color, 0.72f)
        c.drawPath(poly(w, 0.46f, 0.54f, 0.57f, 0.78f, 0.41f, 0.69f), p)
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = w * 0.028f
        p.color = (color and 0x00FFFFFF) or 0x99000000.toInt()
        val tail = Path()
        tail.moveTo(w * 0.15f, w * 0.78f)
        tail.cubicTo(w * 0.26f, w * 0.87f, w * 0.37f, w * 0.83f, w * 0.43f, w * 0.76f)
        c.drawPath(tail, p)
        p.style = Paint.Style.FILL
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        if (w <= 0f) return
        val accent = context.col(R.color.accent)
        val k = Math.sin(t * 2.0 * Math.PI).toFloat()
        p.style = Paint.Style.FILL
        p.color = if (kind == 0) accent else (accent and 0x00FFFFFF) or 0x22000000
        c.drawCircle(w / 2f, w / 2f, w * 0.46f, p)
        when (kind) {
            0 -> {
                c.save()
                c.translate(w * 0.015f * k, -w * 0.02f * k)
                c.rotate(3f * k, w / 2f, w / 2f)
                plane(c, w, 0xFFFFFFFF.toInt())
                c.restore()
            }
            1 -> {
                for (i in 0..2) {
                    val f = (t + i * 0.33f) % 1f
                    p.color = (accent and 0x00FFFFFF) or ((200 * (1f - f)).toInt() shl 24)
                    val y = w * (0.40f + i * 0.09f)
                    c.drawRoundRect(RectF(w * (0.38f - 0.28f * f), y, w * (0.38f - 0.28f * f + 0.16f), y + w * 0.022f), w * 0.01f, w * 0.01f, p)
                }
                c.save()
                c.translate(w * 0.04f * k, -w * 0.015f * k)
                plane(c, w, accent)
                c.restore()
            }
            2 -> {
                val sc = 1f + 0.09f * Math.max(0f, k)
                c.save()
                c.scale(sc, sc, w / 2f, w * 0.52f)
                val h = Path()
                h.moveTo(w * 0.5f, w * 0.76f)
                h.cubicTo(w * 0.12f, w * 0.50f, w * 0.20f, w * 0.20f, w * 0.5f, w * 0.34f)
                h.cubicTo(w * 0.80f, w * 0.20f, w * 0.88f, w * 0.50f, w * 0.5f, w * 0.76f)
                p.color = accent
                c.drawPath(h, p)
                c.restore()
            }
            3 -> {
                val sc = 1f + 0.07f * Math.abs(k)
                c.save()
                c.scale(sc, sc, w / 2f, w / 2f)
                p.color = accent
                c.drawPath(poly(w, 0.57f, 0.14f, 0.30f, 0.56f, 0.47f, 0.56f, 0.40f, 0.88f, 0.72f, 0.42f, 0.54f, 0.42f, 0.64f, 0.14f), p)
                c.restore()
            }
            4 -> {
                val lift = (0.5f + 0.5f * k) * 0.07f * w
                p.color = accent
                p.style = Paint.Style.STROKE
                p.strokeWidth = w * 0.06f
                p.strokeCap = Paint.Cap.ROUND
                val sh = Path()
                sh.moveTo(w * 0.38f, w * 0.46f - lift)
                sh.lineTo(w * 0.38f, w * 0.36f - lift)
                sh.cubicTo(w * 0.38f, w * 0.20f - lift, w * 0.62f, w * 0.20f - lift, w * 0.62f, w * 0.36f - lift)
                sh.lineTo(w * 0.62f, w * 0.46f - lift)
                c.drawPath(sh, p)
                p.style = Paint.Style.FILL
                c.drawRoundRect(RectF(w * 0.28f, w * 0.46f, w * 0.72f, w * 0.82f), w * 0.05f, w * 0.05f, p)
                p.color = 0xFFFFFFFF.toInt()
                c.drawCircle(w * 0.5f, w * 0.62f, w * 0.04f, p)
                c.drawRect(w * 0.485f, w * 0.62f, w * 0.515f, w * 0.72f, p)
            }
            else -> {
                val dy = w * 0.03f * k
                p.color = accent
                c.drawCircle(w * 0.38f, w * 0.52f + dy, w * 0.14f, p)
                c.drawCircle(w * 0.55f, w * 0.46f + dy, w * 0.18f, p)
                c.drawCircle(w * 0.70f, w * 0.54f + dy, w * 0.12f, p)
                c.drawRoundRect(RectF(w * 0.30f, w * 0.52f + dy, w * 0.76f, w * 0.66f + dy), w * 0.07f, w * 0.07f, p)
                p.color = 0xFFFFFFFF.toInt()
                val up = (t % 1f)
                c.drawPath(poly(w, 0.44f, 0.60f - 0.08f * up, 0.40f, 0.65f - 0.08f * up, 0.48f, 0.65f - 0.08f * up), p)
                val dn = ((t + 0.5f) % 1f)
                c.drawPath(poly(w, 0.62f, 0.66f + 0.08f * dn, 0.58f, 0.61f + 0.08f * dn, 0.66f, 0.61f + 0.08f * dn), p)
            }
        }
    }
}

/** First screen: six animated pages and a "Start Messaging" button. Phone sign-up comes later. */
class WelcomeActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var rv: RecyclerView
    private val dots = ArrayList<View>()
    private var page = 0

    private val pages = listOf(
        "Rivgram" to "The world's fastest messaging app.\nIt is free and secure.",
        "Fast" to "Rivgram delivers messages faster than any other application.",
        "Free" to "Rivgram is free forever. No ads. No subscription fees.",
        "Powerful" to "Rivgram has no limits on the size of your chats and media.",
        "Secure" to "Rivgram keeps your messages safe from hacker attacks.",
        "Cloud-Based" to "Rivgram lets you access your messages from multiple devices."
    )

    private val auto = object : Runnable {
        override fun run() {
            val next = (page + 1) % pages.size
            rv.smoothScrollToPosition(next)
            handler.postDelayed(this, 3800)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.apply(this)
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(col(R.color.bg))
        rv = RecyclerView(this)
        val lm = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rv.layoutManager = lm
        PagerSnapHelper().attachToRecyclerView(rv)
        rv.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount() = pages.size
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val col = LinearLayout(parent.context)
                col.orientation = LinearLayout.VERTICAL
                col.gravity = Gravity.CENTER_HORIZONTAL
                col.layoutParams = RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.MATCH_PARENT)
                col.setPadding(dp(32), dp(70), dp(32), 0)
                return object : RecyclerView.ViewHolder(col) {}
            }
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, position: Int) {
                val box = h.itemView as LinearLayout
                box.removeAllViews()
                if (position == 0) {
                    val logo = RivSplash(box.context)
                    box.addView(logo, LinearLayout.LayoutParams(dp(190), dp(190)))
                    logo.playOnce()
                } else box.addView(WelcomeArt(box.context, position), LinearLayout.LayoutParams(dp(190), dp(190)))
                val title = tv(tr(pages[position].first), 30f, col(R.color.text), true)
                title.gravity = Gravity.CENTER
                title.setPadding(0, dp(36), 0, dp(10))
                box.addView(title, LinearLayout.LayoutParams(MATCH, WRAP))
                val sub = tv(tr(pages[position].second), 17f, col(R.color.text))
                sub.gravity = Gravity.CENTER
                box.addView(sub, LinearLayout.LayoutParams(MATCH, WRAP))
            }
        }
        root.addView(rv, LinearLayout.LayoutParams(MATCH, 0, 1f))
        val dotRow = LinearLayout(this)
        dotRow.orientation = LinearLayout.HORIZONTAL
        dotRow.gravity = Gravity.CENTER
        for (i in pages.indices) {
            val d = View(this)
            dots.add(d)
            dotRow.addView(d, LinearLayout.LayoutParams(dp(14), dp(14)))
        }
        root.addView(dotRow, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(36) })
        val start = tv(tr("Start Messaging"), 17f, 0xFFFFFFFF.toInt(), true)
        start.gravity = Gravity.CENTER
        val bg = GradientDrawable()
        bg.setColor(col(R.color.accent))
        bg.cornerRadius = dp(14).toFloat()
        start.background = bg
        start.setOnClickListener { begin() }
        root.addView(start, LinearLayout.LayoutParams(MATCH, dp(54)).apply { setMargins(dp(24), 0, dp(24), dp(34)) })
        setContentView(root)
        paintDots()
        rv.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(r: RecyclerView, dx: Int, dy: Int) {
                val p = lm.findFirstCompletelyVisibleItemPosition()
                if (p >= 0 && p != page) { page = p; paintDots() }
            }
            override fun onScrollStateChanged(r: RecyclerView, state: Int) {
                if (state == RecyclerView.SCROLL_STATE_DRAGGING) handler.removeCallbacks(auto)
            }
        })
    }

    private fun paintDots() {
        dots.forEachIndexed { i, d ->
            val g = GradientDrawable()
            g.shape = GradientDrawable.OVAL
            g.setColor(if (i == page) col(R.color.accent) else col(R.color.divider))
            g.setSize(dp(7), dp(7))
            d.background = android.graphics.drawable.InsetDrawable(g, dp(3))
            d.animate().scaleX(if (i == page) 1.25f else 1f).scaleY(if (i == page) 1.25f else 1f).setDuration(160).start()
        }
    }

    override fun onResume() {
        super.onResume()
        handler.postDelayed(auto, 3800)
    }

    override fun onPause() {
        handler.removeCallbacks(auto)
        super.onPause()
    }

    /** Sign-up with a phone number comes next. */
    private fun begin() {
        startActivity(Intent(this, RegisterActivity::class.java))
    }
}
