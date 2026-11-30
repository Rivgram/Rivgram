package com.rivgram.app

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

/** Bottom sheets (slide up, rounded, icons) used instead of plain system dialogs. */
object Sheet {
    class Item(
        val label: String,
        val icon: Int = 0,
        val danger: Boolean = false,
        val checked: Boolean = false,
        val action: () -> Unit
    )

    private fun open(a: Activity, soft: Boolean = false, build: (LinearLayout, Dialog) -> Unit): Dialog {
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        val bg = GradientDrawable()
        bg.setColor(a.col(R.color.bg))
        val r = a.dp(18).toFloat()
        bg.cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        box.background = bg
        box.setPadding(0, a.dp(8), 0, a.dp(12))
        val handle = View(a)
        val hb = GradientDrawable()
        hb.setColor(a.col(R.color.divider))
        hb.cornerRadius = a.dp(2).toFloat()
        handle.background = hb
        box.addView(handle, LinearLayout.LayoutParams(a.dp(36), a.dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = a.dp(8)
        })
        build(box, d)
        d.setContentView(box)
        d.window?.let { w ->
            w.setLayout(MATCH, WRAP)
            w.setGravity(Gravity.BOTTOM)
            w.setBackgroundDrawable(ColorDrawable(0))
            w.setDimAmount(0.45f)
            val lp = w.attributes
            lp.windowAnimations = R.style.SheetAnim
            w.attributes = lp
            if (soft) w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        d.show()
        return d
    }

    private fun ripple(a: Activity, v: View) {
        val tv = TypedValue()
        a.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        v.setBackgroundResource(tv.resourceId)
    }

    private fun heading(a: Activity, box: LinearLayout, text: String, size: Float = 14f, color: Int? = null) {
        val t = a.tv(text, size, color ?: a.col(R.color.text2), true)
        t.setPadding(a.dp(20), a.dp(6), a.dp(20), a.dp(8))
        box.addView(t)
    }

    private fun buttons(a: Activity, box: LinearLayout, d: Dialog, yes: String, danger: Boolean, cancel: Boolean, onYes: () -> Unit) {
        val row = LinearLayout(a)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.END
        row.setPadding(a.dp(8), a.dp(4), a.dp(8), 0)
        if (cancel) {
            val c = a.tv(tr("Cancel"), 15f, a.col(R.color.accent), true)
            c.setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(12))
            ripple(a, c)
            c.setOnClickListener { d.dismiss() }
            row.addView(c)
        }
        val y = a.tv(yes, 15f, if (danger) a.col(R.color.danger) else a.col(R.color.accent), true)
        y.setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(12))
        ripple(a, y)
        y.setOnClickListener { onYes() }
        row.addView(y)
        box.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun row(a: Activity, label: String, icon: Int, danger: Boolean, checked: Boolean): LinearLayout {
        val r = LinearLayout(a)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.minimumHeight = a.dp(52)
        r.setPadding(a.dp(20), 0, a.dp(20), 0)
        ripple(a, r)
        if (icon != 0) {
            val iv = ImageView(a)
            iv.setImageResource(icon)
            iv.imageTintList = ColorStateList.valueOf(if (danger) a.col(R.color.danger) else a.col(R.color.text2))
            r.addView(iv, LinearLayout.LayoutParams(a.dp(24), a.dp(24)).apply { marginEnd = a.dp(20) })
        }
        r.addView(a.tv(label, 16f, if (danger) a.col(R.color.danger) else a.col(R.color.text)), LinearLayout.LayoutParams(0, WRAP, 1f))
        if (checked) {
            val tk = ImageView(a)
            tk.setImageResource(R.drawable.ic_tick_accent)
            r.addView(tk, LinearLayout.LayoutParams(a.dp(22), a.dp(22)))
        }
        return r
    }

    fun show(a: Activity, title: String?, items: List<Item>) {
        open(a) { box, d ->
            if (title != null) heading(a, box, title)
            val list = LinearLayout(a)
            list.orientation = LinearLayout.VERTICAL
            items.forEach { it0 ->
                val r = row(a, it0.label, it0.icon, it0.danger, it0.checked)
                r.setOnClickListener { d.dismiss(); it0.action() }
                list.addView(r, LinearLayout.LayoutParams(MATCH, WRAP))
            }
            if (items.size > 7) {
                val sv = ScrollView(a)
                sv.addView(list)
                box.addView(sv, LinearLayout.LayoutParams(MATCH, (a.resources.displayMetrics.heightPixels * 0.55f).toInt()))
            } else box.addView(list, LinearLayout.LayoutParams(MATCH, WRAP))
        }
    }

    fun confirm(a: Activity, title: String, message: String?, yes: String, danger: Boolean = true, cancel: Boolean = true, onYes: () -> Unit) {
        open(a) { box, d ->
            heading(a, box, title, 18f, a.col(R.color.text))
            if (message != null) {
                val m = a.tv(message, 15f, a.col(R.color.text2))
                m.setPadding(a.dp(20), 0, a.dp(20), a.dp(8))
                box.addView(m)
            }
            buttons(a, box, d, yes, danger, cancel) { d.dismiss(); onYes() }
        }
    }

    fun input(a: Activity, title: String, current: String, max: Int, onOk: (String) -> Unit) {
        open(a, true) { box, d ->
            heading(a, box, title, 18f, a.col(R.color.text))
            val e = EditText(a)
            e.setText(current)
            e.limit(max)
            e.setSelection(e.text.length)
            e.setTextColor(a.col(R.color.text))
            e.setHintTextColor(a.col(R.color.text2))
            box.addView(e, LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(a.dp(20), 0, a.dp(20), a.dp(4)) })
            e.requestFocus()
            buttons(a, box, d, tr("Save"), false, true) { d.dismiss(); onOk(e.text.toString().trim()) }
        }
    }

    /** Text field in a sheet with a live counter and an error line; stays open until the value is valid. */
    fun edit(
        a: Activity, title: String, current: String, max: Int, hint: String? = null, counter: Boolean = false,
        validate: ((String) -> String?)? = null, onOk: (String) -> Unit
    ) {
        open(a, true) { box, d ->
            heading(a, box, title, 18f, a.col(R.color.text))
            val e = EditText(a)
            e.setText(current)
            e.limit(max)
            e.setSelection(e.text.length)
            if (hint != null) e.hint = hint
            e.setTextColor(a.col(R.color.text))
            e.setHintTextColor(a.col(R.color.text2))
            box.addView(e, LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(a.dp(20), 0, a.dp(20), 0) })
            val info = a.tv("", 12f, a.col(R.color.danger))
            info.setPadding(a.dp(20), a.dp(2), a.dp(20), a.dp(2))
            box.addView(info)
            if (counter) {
                val c = a.tv(current.length.toString() + "/" + max, 12f, a.col(R.color.text2))
                c.gravity = Gravity.END
                c.setPadding(a.dp(20), 0, a.dp(20), 0)
                box.addView(c)
                e.addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}
                    override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}
                    override fun afterTextChanged(s: android.text.Editable?) { c.text = (s?.length ?: 0).toString() + "/" + max }
                })
            }
            e.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}
                override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) { info.text = "" }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
            e.requestFocus()
            buttons(a, box, d, tr("Save"), false, true) {
                val v = e.text.toString().trim()
                val err = validate?.invoke(v)
                if (err != null) {
                    info.text = err
                    e.animate().translationX(a.dp(8).toFloat()).setDuration(50).withEndAction {
                        e.animate().translationX(0f).setDuration(80).start()
                    }.start()
                } else { d.dismiss(); onOk(v) }
            }
        }
    }

    fun multi(a: Activity, title: String, options: List<String>, yes: String, onOk: (List<Int>) -> Unit) {
        val picked = BooleanArray(options.size)
        open(a) { box, d ->
            heading(a, box, title, 18f, a.col(R.color.text))
            val list = LinearLayout(a)
            list.orientation = LinearLayout.VERTICAL
            options.forEachIndexed { i, label ->
                val r = LinearLayout(a)
                r.orientation = LinearLayout.HORIZONTAL
                r.gravity = Gravity.CENTER_VERTICAL
                r.minimumHeight = a.dp(52)
                r.setPadding(a.dp(20), 0, a.dp(20), 0)
                ripple(a, r)
                r.addView(a.tv(label, 16f, a.col(R.color.text)), LinearLayout.LayoutParams(0, WRAP, 1f))
                val iv = ImageView(a)
                iv.setImageResource(R.drawable.ic_circle_o)
                r.addView(iv, LinearLayout.LayoutParams(a.dp(24), a.dp(24)))
                r.setOnClickListener {
                    picked[i] = !picked[i]
                    iv.setImageResource(if (picked[i]) R.drawable.ic_tick_accent else R.drawable.ic_circle_o)
                }
                list.addView(r, LinearLayout.LayoutParams(MATCH, WRAP))
            }
            val sv = ScrollView(a)
            sv.addView(list)
            box.addView(sv, LinearLayout.LayoutParams(MATCH, WRAP))
            buttons(a, box, d, yes, false, true) {
                d.dismiss()
                onOk(options.indices.filter { picked[it] })
            }
        }
    }

    /** Emoji picker sheet with all categories (used for the emoji status). */
    fun emoji(a: Activity, title: String, current: String, onPick: (String) -> Unit) {
        open(a) { box, d ->
            heading(a, box, title, 18f, a.col(R.color.text))
            if (current.isNotEmpty()) {
                val r = row(a, tr("Remove emoji status"), R.drawable.ic_delete, true, false)
                r.setOnClickListener { d.dismiss(); onPick("") }
                box.addView(r, LinearLayout.LayoutParams(MATCH, WRAP))
            }
            val rows = mutableListOf<Pair<Boolean, String>>()
            EmojiData.categories(a).forEach { c ->
                rows.add(true to tr(c.name))
                c.items.forEach { rows.add(false to it) }
            }
            val rv = RecyclerView(a)
            val lm = GridLayoutManager(a, 8)
            lm.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int = if (rows[position].first) 8 else 1
            }
            rv.layoutManager = lm
            rv.adapter = EmojiRowsAdapter(rows) { e -> d.dismiss(); onPick(e) }
            box.addView(rv, LinearLayout.LayoutParams(MATCH, (a.resources.displayMetrics.heightPixels * 0.5f).toInt()))
        }
    }
}
