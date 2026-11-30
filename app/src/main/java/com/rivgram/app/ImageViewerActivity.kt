package com.rivgram.app

import android.content.Context
import android.graphics.Matrix
import android.graphics.RectF
import android.os.Bundle
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatImageView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView

/** Full-screen photos of a chat: swipe left and right, pinch or double-tap to zoom. */
class ImageViewerActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val chat = Repo.find(intent.getIntExtra("chat", -1)) ?: run { finish(); return }
        val imgs = chat.messages.filter { it.kind == MsgKind.IMAGE && Repo.isMedia(it.path) }
        if (imgs.isEmpty()) { finish(); return }
        val start = imgs.indexOfFirst { it.id == intent.getIntExtra("msg", -1) }.coerceAtLeast(0)

        val root = FrameLayout(this)
        root.setBackgroundColor(0xFF000000.toInt())
        val rv = RecyclerView(this)
        val lm = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rv.layoutManager = lm
        PagerSnapHelper().attachToRecyclerView(rv)
        rv.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount() = imgs.size
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val z = ZoomImageView(parent.context)
                z.layoutParams = RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.MATCH_PARENT)
                return object : RecyclerView.ViewHolder(z) {}
            }
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, position: Int) {
                (h.itemView as ZoomImageView).setImageBitmap(imgs[position].path?.let { Pics.loadFresh(it, 2048) })
            }
        }
        root.addView(rv, FrameLayout.LayoutParams(MATCH, MATCH))

        val back = ImageButton(this)
        back.setImageResource(R.drawable.ic_back)
        back.setColorFilter(0xFFFFFFFF.toInt())
        back.background = null
        back.setOnClickListener { finish() }
        root.addView(back, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.START).apply { setMargins(dp(8), dp(24), 0, 0) })
        val counter = tv("", 15f, 0xFFFFFFFF.toInt(), true)
        root.addView(counter, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(36) })
        val caption: TextView = tv("", 15f, 0xFFFFFFFF.toInt())
        caption.setBackgroundColor(0x66000000)
        caption.setPadding(dp(16), dp(10), dp(16), dp(14))
        root.addView(caption, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))

        fun update() {
            val p = lm.findFirstVisibleItemPosition().coerceIn(0, imgs.size - 1)
            counter.text = (p + 1).toString() + " / " + imgs.size
            val c = imgs[p].text
            caption.text = c
            caption.visibility = if (c.isBlank()) android.view.View.GONE else android.view.View.VISIBLE
        }
        rv.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(r: RecyclerView, dx: Int, dy: Int) { update() }
        })
        setContentView(root)
        rv.scrollToPosition(start)
        rv.post { update() }
    }
}

/** ImageView with pinch zoom, double-tap zoom and panning. */
class ZoomImageView(ctx: Context) : AppCompatImageView(ctx) {
    private val m = Matrix()
    private val vals = FloatArray(9)
    private var minScale = 1f

    private val scaleDetector = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            val cur = scale()
            val target = (cur * d.scaleFactor).coerceIn(minScale, minScale * 5f)
            val f = target / cur
            m.postScale(f, f, d.focusX, d.focusY)
            fix()
            return true
        }
    })

    private val gestures = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true
        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (scale() > minScale * 1.01f) fit()
            else {
                val f = minScale * 2.5f / scale()
                m.postScale(f, f, e.x, e.y)
                fix()
            }
            return true
        }
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (scale() > minScale * 1.01f) { m.postTranslate(-dx, -dy); fix() }
            return true
        }
    })

    init { scaleType = ScaleType.MATRIX }

    private fun scale(): Float { m.getValues(vals); return vals[Matrix.MSCALE_X] }

    private fun fit() {
        val d = drawable ?: return
        if (width == 0 || height == 0) return
        val dw = d.intrinsicWidth.toFloat()
        val dh = d.intrinsicHeight.toFloat()
        if (dw <= 0f || dh <= 0f) return
        val s = Math.min(width / dw, height / dh)
        minScale = s
        m.reset()
        m.postScale(s, s)
        m.postTranslate((width - dw * s) / 2f, (height - dh * s) / 2f)
        imageMatrix = m
    }

    /** Keeps the picture inside the screen (centered when it is smaller). */
    private fun fix() {
        val d = drawable ?: return
        val r = RectF(0f, 0f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat())
        m.mapRect(r)
        var dx = 0f
        var dy = 0f
        if (r.width() <= width) dx = (width - r.width()) / 2f - r.left
        else if (r.left > 0) dx = -r.left
        else if (r.right < width) dx = width - r.right
        if (r.height() <= height) dy = (height - r.height()) / 2f - r.top
        else if (r.top > 0) dy = -r.top
        else if (r.bottom < height) dy = height - r.bottom
        m.postTranslate(dx, dy)
        imageMatrix = m
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        fit()
    }

    override fun setImageBitmap(bm: android.graphics.Bitmap?) {
        super.setImageBitmap(bm)
        fit()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(e)
        gestures.onTouchEvent(e)
        parent?.requestDisallowInterceptTouchEvent(scale() > minScale * 1.01f || e.pointerCount > 1)
        return true
    }
}
