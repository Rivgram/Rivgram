package com.rivgram.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
fun Context.col(id: Int): Int {
    val i = Themes.index(this, id)
    return if (i >= 0) Themes.color(i) else ContextCompat.getColor(this, id)
}
fun View.dp(v: Int): Int = context.dp(v)
fun View.col(id: Int): Int = context.col(id)

fun Context.tv(text: String, size: Float, color: Int, bold: Boolean = false): TextView =
    TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
    }

/** Avatar of a person: their photo when they have one, a letter otherwise; grey when you blocked them. */
fun Context.memberAvatar(m: Member, sizeDp: Int): View {
    val v = avatarView(m.name, m.id + 7, sizeDp)
    if (Repo.isBlocked(m)) {
        v.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(0xFF9AA5AE.toInt())
        }
        return v
    }
    return if (Repo.isMedia(m.avatarPath)) photoView(m.avatarPath, sizeDp, v) else v
}

fun Context.avatarView(name: String, seed: Int, sizeDp: Int): TextView =
    TextView(this).apply {
        text = name.take(1).uppercase()
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        textSize = sizeDp / 2.6f
        background = avatarDrawable(seed)
        layoutParams = LinearLayout.LayoutParams(context.dp(sizeDp), context.dp(sizeDp))
    }

private fun View.ripple() {
    val tv = TypedValue()
    context.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
    foreground = ContextCompat.getDrawable(context, tv.resourceId)
}

fun LinearLayout.header(text: String) {
    val t = context.tv(text, 14f, col(R.color.accent), true)
    t.setPadding(dp(16), dp(14), dp(16), dp(6))
    t.setBackgroundColor(col(R.color.bg))
    addView(t, LinearLayout.LayoutParams(MATCH, WRAP))
}

fun LinearLayout.gap(h: Int = 12) {
    val v = View(context)
    v.setBackgroundColor(col(R.color.screen_bg))
    addView(v, LinearLayout.LayoutParams(MATCH, dp(h)))
}

fun LinearLayout.divider() {
    val v = View(context)
    v.setBackgroundColor(col(R.color.divider))
    addView(v, LinearLayout.LayoutParams(MATCH, 1).apply { leftMargin = dp(16) })
}

fun LinearLayout.note(text: String) {
    val t = context.tv(text, 13f, col(R.color.text2))
    t.setPadding(dp(16), dp(8), dp(16), dp(12))
    t.setBackgroundColor(col(R.color.screen_bg))
    addView(t, LinearLayout.LayoutParams(MATCH, WRAP))
}

fun LinearLayout.block(text: String, size: Float = 16f, color: Int? = null) {
    val t = context.tv(text, size, color ?: col(R.color.text))
    t.setPadding(dp(16), dp(8), dp(16), dp(12))
    t.setBackgroundColor(col(R.color.bg))
    addView(t, LinearLayout.LayoutParams(MATCH, WRAP))
}

fun LinearLayout.row(
    title: String,
    value: String? = null,
    icon: Int = 0,
    titleColor: Int? = null,
    valueColor: Int? = null,
    onClick: (() -> Unit)? = null
): LinearLayout {
    val r = LinearLayout(context)
    r.orientation = LinearLayout.HORIZONTAL
    r.gravity = Gravity.CENTER_VERTICAL
    r.setBackgroundColor(col(R.color.bg))
    r.setPadding(dp(16), 0, dp(16), 0)
    r.minimumHeight = dp(52)
    if (icon != 0) {
        val iv = ImageView(context)
        iv.setImageResource(icon)
        r.addView(iv, LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(24) })
    }
    r.addView(context.tv(title, 16f, titleColor ?: col(R.color.text)), LinearLayout.LayoutParams(0, WRAP, 1f))
    if (value != null) r.addView(context.tv(value, 15f, valueColor ?: col(R.color.accent)))
    if (onClick != null) {
        r.isClickable = true
        r.setOnClickListener { onClick() }
        r.ripple()
    }
    addView(r, LinearLayout.LayoutParams(MATCH, WRAP))
    return r
}

fun LinearLayout.switchRow(title: String, sub: String?, checked: Boolean, enabled: Boolean = true, icon: Int = 0, onChange: (Boolean) -> Unit) {
    val r = LinearLayout(context)
    r.orientation = LinearLayout.HORIZONTAL
    r.gravity = Gravity.CENTER_VERTICAL
    r.setBackgroundColor(col(R.color.bg))
    r.setPadding(dp(16), dp(8), dp(16), dp(8))
    r.minimumHeight = dp(52)
    if (icon != 0) {
        val iv = ImageView(context)
        iv.setImageResource(icon)
        r.addView(iv, LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(24) })
    }
    val left = LinearLayout(context)
    left.orientation = LinearLayout.VERTICAL
    left.addView(context.tv(title, 16f, col(R.color.text)))
    if (sub != null) left.addView(context.tv(sub, 13f, col(R.color.text2)))
    r.addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))
    val sw = SwitchCompat(context)
    sw.isChecked = checked
    sw.isEnabled = enabled
    sw.setOnCheckedChangeListener { _, b -> onChange(b) }
    r.addView(sw)
    if (enabled) { r.setOnClickListener { sw.toggle() }; r.ripple() }
    addView(r, LinearLayout.LayoutParams(MATCH, WRAP))
}

fun LinearLayout.memberRow(m: Member, onClick: (() -> Unit)?, check: Boolean? = null, onLong: (() -> Unit)? = null) {
    val r = LinearLayout(context)
    r.orientation = LinearLayout.HORIZONTAL
    r.gravity = Gravity.CENTER_VERTICAL
    r.setBackgroundColor(col(R.color.bg))
    r.setPadding(dp(16), dp(8), dp(16), dp(8))
    val av = android.widget.FrameLayout(context)
    av.addView(context.memberAvatar(m, 44))
    if (m.isOnline()) {
        val dot = View(context)
        dot.setBackgroundResource(R.drawable.online_dot)
        av.addView(dot, android.widget.FrameLayout.LayoutParams(dp(14), dp(14), Gravity.BOTTOM or Gravity.END))
    }
    r.addView(av, LinearLayout.LayoutParams(dp(44), dp(44)))
    val info = LinearLayout(context)
    info.orientation = LinearLayout.VERTICAL
    info.setPadding(dp(12), 0, 0, 0)
    info.addView(context.tv(m.name, 16f, col(R.color.text), true))
    info.addView(context.tv(m.statusText(), 13f, if (m.isOnline()) col(R.color.accent) else col(R.color.text2)))
    r.addView(info, LinearLayout.LayoutParams(0, WRAP, 1f))
    val lbl = m.label()
    if (lbl.isNotEmpty()) r.addView(context.tv(tr(lbl), 13f, col(R.color.text2)))
    if (check != null) {
        val iv = ImageView(context)
        iv.setImageResource(if (check) R.drawable.ic_tick_accent else R.drawable.ic_circle_o)
        r.addView(iv, LinearLayout.LayoutParams(dp(26), dp(26)).apply { marginStart = dp(8) })
    }
    if (onClick != null) { r.isClickable = true; r.setOnClickListener { onClick() }; r.ripple() }
    if (onLong != null) { r.isClickable = true; r.setOnLongClickListener { onLong(); true } }
    addView(r, LinearLayout.LayoutParams(MATCH, WRAP))
}


object Pics {
    /** Scales and crops [src] so it fills w x h (like centerCrop). */
    fun cropFill(src: android.graphics.Bitmap, w: Int, h: Int): android.graphics.Bitmap {
        if (w <= 0 || h <= 0) return src
        val scale = Math.max(w.toFloat() / src.width, h.toFloat() / src.height)
        val sw = Math.max(w, (src.width * scale).toInt())
        val sh = Math.max(h, (src.height * scale).toInt())
        val scaled = android.graphics.Bitmap.createScaledBitmap(src, sw, sh, true)
        val x = (sw - w) / 2
        val y = (sh - h) / 2
        return android.graphics.Bitmap.createBitmap(scaled, x, y, w, h)
    }

    private val cache = object : android.util.LruCache<String, android.graphics.Bitmap>(
        (Runtime.getRuntime().maxMemory() / 8).toInt()
    ) {
        override fun sizeOf(key: String, value: android.graphics.Bitmap): Int = value.byteCount
    }

    /** Decodes without caching (full-screen viewer). */
    fun loadFresh(path: String, maxPx: Int): android.graphics.Bitmap? {
        if (!Repo.isMedia(path)) return null
        return try {
            val o = android.graphics.BitmapFactory.Options()
            o.inJustDecodeBounds = true
            android.graphics.BitmapFactory.decodeFile(path, o)
            var sample = 1
            while (Math.max(o.outWidth, o.outHeight) / sample > maxPx) sample *= 2
            val o2 = android.graphics.BitmapFactory.Options()
            o2.inSampleSize = sample
            android.graphics.BitmapFactory.decodeFile(path, o2)
        } catch (e: Throwable) { null }
    }

    fun load(path: String, maxPx: Int = 720): android.graphics.Bitmap? {
        if (!Repo.isMedia(path)) return null
        cache.get(path)?.let { return it }
        return try {
            val o = android.graphics.BitmapFactory.Options()
            o.inJustDecodeBounds = true
            android.graphics.BitmapFactory.decodeFile(path, o)
            var sample = 1
            while (Math.max(o.outWidth, o.outHeight) / sample > maxPx * 2) sample *= 2
            val o2 = android.graphics.BitmapFactory.Options()
            o2.inSampleSize = sample
            val b = android.graphics.BitmapFactory.decodeFile(path, o2)
            if (b != null) cache.put(path, b)
            b
        } catch (e: Throwable) { null }
    }
}


fun android.widget.EditText.limit(n: Int) {
    filters = arrayOf(android.text.InputFilter.LengthFilter(n))
}


fun LinearLayout.infoRow(value: String, caption: String, onClick: (() -> Unit)? = null) {
    val r = LinearLayout(context)
    r.orientation = LinearLayout.VERTICAL
    r.setBackgroundColor(col(R.color.bg))
    r.setPadding(dp(16), dp(10), dp(16), dp(10))
    r.minimumHeight = dp(60)
    val blank = value.isBlank()
    r.addView(context.tv(if (blank) tr("Not set") else value, 16f, if (blank) col(R.color.text2) else col(R.color.text)))
    r.addView(context.tv(caption, 13f, col(R.color.text2)))
    if (onClick != null) { r.isClickable = true; r.setOnClickListener { onClick() }; r.ripple() }
    addView(r, LinearLayout.LayoutParams(MATCH, WRAP))
}

/** Blue header with avatar, name, status and a round white button on its lower edge. Height: 188dp. */
fun Context.profileHeader(avatar: View, name: String, sub: String, fabIcon: Int, verified: Boolean = false, onFab: () -> Unit): android.widget.FrameLayout {
    val root = android.widget.FrameLayout(this)
    root.setBackgroundColor(col(R.color.bg))
    val blue = LinearLayout(this)
    blue.orientation = LinearLayout.HORIZONTAL
    blue.gravity = Gravity.BOTTOM
    blue.setBackgroundColor(col(R.color.primary))
    blue.setPadding(dp(16), 0, dp(16), dp(20))
    blue.addView(avatar)
    val tx = LinearLayout(this)
    tx.orientation = LinearLayout.VERTICAL
    tx.setPadding(dp(16), 0, 0, 0)
    val nameTv = tv(name, 22f, Color.WHITE, true)
    if (verified) nameTv.text = android.text.SpannableStringBuilder(name).append(" ").icon(this, R.drawable.ic_verified, Color.WHITE, 22)
    tx.addView(nameTv)
    tx.addView(tv(sub, 14f, 0xCCFFFFFF.toInt()))
    blue.addView(tx)
    root.addView(blue, android.widget.FrameLayout.LayoutParams(MATCH, dp(160)))
    val fab = android.widget.ImageButton(this)
    fab.setImageResource(fabIcon)
    fab.setBackgroundResource(R.drawable.fab_white)
    fab.elevation = dp(6).toFloat()
    fab.setOnClickListener { onFab() }
    val lp = android.widget.FrameLayout.LayoutParams(dp(56), dp(56), Gravity.TOP or Gravity.END)
    lp.topMargin = dp(132)
    lp.marginEnd = dp(16)
    root.addView(fab, lp)
    return root
}

/** Round photo from the app's media folder, or [fallback] when there is none. */
fun Context.photoView(path: String?, sizeDp: Int, fallback: View): View {
    val bmp = if (Repo.isMedia(path)) Pics.load(path!!, 400) else null
    if (bmp == null) return fallback
    val iv = ImageView(this)
    iv.setImageBitmap(bmp)
    iv.scaleType = ImageView.ScaleType.CENTER_CROP
    iv.layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
    iv.outlineProvider = object : android.view.ViewOutlineProvider() {
        override fun getOutline(v: View, o: android.graphics.Outline) { o.setOval(0, 0, v.width, v.height) }
    }
    iv.clipToOutline = true
    return iv
}

/** Round avatar of the current user: photo if set, otherwise the first letter. */
fun Context.meAvatar(sizeDp: Int): View =
    photoView(Repo.profile.avatarPath, sizeDp, avatarView(Repo.profile.name, Repo.ME_ID + 7, sizeDp))

fun bubbleDrawable(ctx: Context, mine: Boolean): android.graphics.drawable.GradientDrawable =
    android.graphics.drawable.GradientDrawable().apply {
        setColor(ctx.col(if (mine) R.color.bubble_out else R.color.bubble_in))
        cornerRadius = ctx.dp(Repo.profile.corners).toFloat()
    }

/** Small chat preview (wallpaper + two sample bubbles) used by the chat settings screens. */
fun Context.previewBox(): android.widget.FrameLayout {
    val box = android.widget.FrameLayout(this)
    box.background = Repo.bgDrawable(this)
    box.minimumHeight = dp(150)
    val wrap = LinearLayout(this)
    wrap.orientation = LinearLayout.VERTICAL
    wrap.setPadding(dp(12), dp(12), dp(12), dp(12))
    fun bubble(text: String, mine: Boolean, time: String) {
        val b = LinearLayout(this)
        b.orientation = LinearLayout.VERTICAL
        b.background = bubbleDrawable(this, mine)
        b.setPadding(dp(12), dp(8), dp(12), dp(6))
        b.addView(tv(text, Repo.profile.textSize.toFloat(), col(R.color.text)))
        val t = tv(time, 11f, col(R.color.text2))
        t.gravity = Gravity.END
        b.addView(t, LinearLayout.LayoutParams(MATCH, WRAP))
        val lp = LinearLayout.LayoutParams(WRAP, WRAP)
        lp.gravity = if (mine) Gravity.END else Gravity.START
        lp.topMargin = dp(6)
        wrap.addView(b, lp)
    }
    bubble(tr("Good morning!"), false, "12:12")
    bubble(tr("It's morning in Tokyo"), true, "12:27")
    box.addView(wrap, android.widget.FrameLayout.LayoutParams(MATCH, WRAP))
    return box
}


fun Context.iconSpan(res: Int, sizeDp: Int, color: Int): android.text.style.ImageSpan {
    val d = ContextCompat.getDrawable(this, res)!!.mutate()
    d.setBounds(0, 0, dp(sizeDp), dp(sizeDp))
    d.setTint(color)
    return android.text.style.ImageSpan(d, android.text.style.ImageSpan.ALIGN_BOTTOM)
}

/** Appends a small inline icon (instead of an emoji). */
fun android.text.SpannableStringBuilder.icon(ctx: Context, res: Int, color: Int, sizeDp: Int = 14): android.text.SpannableStringBuilder {
    val start = length
    append(" ")
    setSpan(ctx.iconSpan(res, sizeDp, color), start, start + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    return this
}


/** Telegram 2019-2020 style profile header: big avatar, name and status ("online" in bold). */
fun Context.infoHeader(avatar: View, name: String, status: String, online: Boolean, verified: Boolean = false): LinearLayout {
    val r = LinearLayout(this)
    r.orientation = LinearLayout.HORIZONTAL
    r.gravity = Gravity.CENTER_VERTICAL
    r.setBackgroundColor(col(R.color.primary))
    r.setPadding(dp(18), dp(12), dp(18), dp(24))
    r.addView(avatar)
    val tx = LinearLayout(this)
    tx.orientation = LinearLayout.VERTICAL
    tx.setPadding(dp(18), 0, 0, 0)
    val nameTv = tv(name, 22f, Color.WHITE, true)
    if (verified) nameTv.text = android.text.SpannableStringBuilder(name).append(" ").icon(this, R.drawable.ic_verified, Color.WHITE, 22)
    tx.addView(nameTv)
    tx.addView(tv(status, 14f, if (online) Color.WHITE else 0xCCFFFFFF.toInt(), online))
    r.addView(tx, LinearLayout.LayoutParams(0, WRAP, 1f))
    return r
}

class QuickAction(val icon: Int, val label: String, val onClick: () -> Unit)

/** A rounded white block on the grey screen (2023 look). Put rows into the returned layout. */
fun LinearLayout.card(): LinearLayout {
    val c = LinearLayout(context)
    c.orientation = LinearLayout.VERTICAL
    val bg = android.graphics.drawable.GradientDrawable()
    bg.setColor(col(R.color.bg))
    bg.cornerRadius = dp(16).toFloat()
    c.background = bg
    c.clipToOutline = true
    addView(c, LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(12), dp(6), dp(12), dp(6)) })
    return c
}

/** Profile top of a person, a bot or a group in the 2023 look: big centered avatar, name, status and rounded action buttons. */
fun Context.profile2023(avatar: View, name: String, status: String, online: Boolean, verified: Boolean, actions: List<QuickAction>): LinearLayout {
    val r = LinearLayout(this)
    r.orientation = LinearLayout.VERTICAL
    r.gravity = Gravity.CENTER_HORIZONTAL
    r.setBackgroundColor(col(R.color.screen_bg))
    r.setPadding(dp(12), dp(12), dp(12), dp(6))
    r.addView(avatar, LinearLayout.LayoutParams(dp(96), dp(96)))
    val n = tv(name, 26f, col(R.color.text), true)
    n.gravity = Gravity.CENTER
    n.setPadding(dp(16), dp(14), dp(16), 0)
    if (verified) n.text = android.text.SpannableStringBuilder(name).append(" ").icon(this, R.drawable.ic_verified, col(R.color.accent), 24)
    r.addView(n, LinearLayout.LayoutParams(MATCH, WRAP))
    val s = tv(status, 15f, if (online) col(R.color.accent) else col(R.color.text2))
    s.gravity = Gravity.CENTER
    s.setPadding(0, dp(2), 0, dp(16))
    r.addView(s, LinearLayout.LayoutParams(MATCH, WRAP))
    if (actions.isNotEmpty()) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        actions.forEach { a ->
            val cell = LinearLayout(this)
            cell.orientation = LinearLayout.VERTICAL
            cell.gravity = Gravity.CENTER
            cell.setPadding(dp(4), dp(12), dp(4), dp(10))
            val bg = android.graphics.drawable.GradientDrawable()
            bg.setColor(col(R.color.bg))
            bg.cornerRadius = dp(16).toFloat()
            cell.background = bg
            val iv = ImageView(this)
            iv.setImageResource(a.icon)
            iv.imageTintList = android.content.res.ColorStateList.valueOf(col(R.color.accent))
            cell.addView(iv, LinearLayout.LayoutParams(dp(24), dp(24)))
            val t = tv(a.label, 12f, col(R.color.accent))
            t.gravity = Gravity.CENTER
            t.maxLines = 1
            t.setPadding(0, dp(6), 0, 0)
            cell.addView(t, LinearLayout.LayoutParams(MATCH, WRAP))
            cell.setOnClickListener { a.onClick() }
            row.addView(cell, LinearLayout.LayoutParams(0, WRAP, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        }
        r.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
    }
    return r
}

/** Round action buttons under the header (Write, Mute, Share, Block). */
fun LinearLayout.actionRow(vararg actions: QuickAction) {
    val r = LinearLayout(context)
    r.orientation = LinearLayout.HORIZONTAL
    r.setBackgroundColor(col(R.color.bg))
    r.setPadding(dp(8), dp(14), dp(8), dp(10))
    actions.forEach { a ->
        val box = LinearLayout(context)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        val iv = ImageView(context)
        iv.setImageResource(a.icon)
        iv.imageTintList = android.content.res.ColorStateList.valueOf(col(R.color.accent))
        iv.setBackgroundResource(R.drawable.action_circle)
        iv.setPadding(dp(12), dp(12), dp(12), dp(12))
        box.addView(iv, LinearLayout.LayoutParams(dp(48), dp(48)))
        val t = context.tv(a.label, 12f, col(R.color.accent))
        t.gravity = Gravity.CENTER
        t.setPadding(0, dp(6), 0, 0)
        box.addView(t)
        box.setOnClickListener { a.onClick() }
        r.addView(box, LinearLayout.LayoutParams(0, WRAP, 1f))
    }
    addView(r, LinearLayout.LayoutParams(MATCH, WRAP))
}

/** "5 photos, 2 videos, 1 files" for the Shared Media row. */
fun mediaSummary(msgs: List<Message>): String {
    val parts = listOf(
        msgs.count { it.kind == MsgKind.IMAGE } to tr("photos"),
        msgs.count { it.kind == MsgKind.VIDEO } to tr("videos"),
        msgs.count { it.kind == MsgKind.FILE } to tr("files")
    ).filter { it.first > 0 }
    return if (parts.isEmpty()) tr("No media") else parts.joinToString(", ") { it.first.toString() + " " + it.second }
}
