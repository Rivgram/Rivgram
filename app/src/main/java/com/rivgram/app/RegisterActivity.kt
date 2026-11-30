package com.rivgram.app

import android.animation.ObjectAnimator
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

/**
 * Sign-up with a Russian phone number (+7). The assistant checks the number and writes the message with the confirmation code
 * (a card slides in and a notification with the Rivgram sound arrives). Every step slides in, a wrong code shakes the field,
 * and after the code the logo flies in once while the app connects.
 */
class RegisterActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var root: FrameLayout
    private lateinit var page: LinearLayout
    private var step = 1
    private var digits = ""
    private var name = ""
    private var code = ""
    private var codeAt = 0L
    private var tries = 0
    private var issued = ""
    private var error = ""
    private var busy = false
    private var statusView: TextView? = null
    private var errorView: TextView? = null
    private var codeField: EditText? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.apply(this)
        super.onCreate(savedInstanceState)
        root = FrameLayout(this)
        root.setBackgroundColor(col(R.color.bg))
        page = LinearLayout(this)
        page.orientation = LinearLayout.VERTICAL
        page.gravity = Gravity.CENTER_HORIZONTAL
        page.setPadding(dp(28), dp(48), dp(28), dp(24))
        root.addView(page, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(root)
        name = Repo.profile.name
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (step == 2 && !busy) { step = 1; error = ""; render() } else if (!busy) finish() }
        })
        render()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun render(slide: Boolean = true) {
        handler.removeCallbacksAndMessages(null)
        page.removeAllViews()
        val logo = RivSplash(this)
        logo.playOnce()
        page.addView(logo, LinearLayout.LayoutParams(dp(96), dp(96)))
        if (step == 1) phoneStep() else codeStep()
        page.alpha = 0f
        page.translationX = if (slide) dp(36).toFloat() else 0f
        page.animate().alpha(1f).translationX(0f).setDuration(if (slide) 280L else 140L).setInterpolator(DecelerateInterpolator()).start()
    }

    private fun fmt(d: String): String {
        val sb = StringBuilder()
        for (i in d.indices) {
            when (i) { 0 -> sb.append('('); 3 -> sb.append(") "); 6 -> sb.append('-'); 8 -> sb.append('-') }
            sb.append(d[i])
        }
        return sb.toString()
    }

    private fun field(text: String, hint: String, type: Int, max: Int): EditText {
        val e = EditText(this)
        e.setText(text)
        e.hint = hint
        e.inputType = type
        e.filters = arrayOf(InputFilter.LengthFilter(max))
        e.setTextColor(col(R.color.text))
        e.setHintTextColor(col(R.color.text2))
        e.setSingleLine(true)
        return e
    }

    private fun button(label: String, onClick: () -> Unit): TextView {
        val b = tv(label, 17f, 0xFFFFFFFF.toInt(), true)
        b.gravity = Gravity.CENTER
        val bg = GradientDrawable()
        bg.setColor(col(R.color.accent))
        bg.cornerRadius = dp(14).toFloat()
        b.background = bg
        b.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            }
            false
        }
        b.setOnClickListener { onClick() }
        return b
    }

    private fun title(text: String, sub: String) {
        val t = tv(text, 26f, col(R.color.text), true)
        t.gravity = Gravity.CENTER
        t.setPadding(0, dp(20), 0, dp(8))
        page.addView(t, LinearLayout.LayoutParams(MATCH, WRAP))
        val s = tv(sub, 15f, col(R.color.text2))
        s.gravity = Gravity.CENTER
        page.addView(s, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun phoneStep() {
        title(tr("Your phone"), tr("Confirm your country and enter your phone number."))
        val country = LinearLayout(this)
        country.orientation = LinearLayout.HORIZONTAL
        country.setPadding(0, dp(24), 0, dp(4))
        country.addView(tv(tr("Russia"), 17f, col(R.color.text)), LinearLayout.LayoutParams(0, WRAP, 1f))
        country.addView(tv("+7", 17f, col(R.color.text2)))
        page.addView(country, LinearLayout.LayoutParams(MATCH, WRAP))
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.addView(tv("+7", 20f, col(R.color.text), true))
        val phone = field(fmt(digits), "(900) 000-00-00", InputType.TYPE_CLASS_PHONE, 15)
        phone.textSize = 20f
        var guard = false
        phone.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (guard || s == null) return
                guard = true
                digits = s.filter { it.isDigit() }.take(10).toString()
                val f = fmt(digits)
                if (f != s.toString()) s.replace(0, s.length, f)
                guard = false
            }
        })
        row.addView(phone, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(8) })
        page.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
        val nameField = field(name, tr("Your name"), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS, 64)
        nameField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { name = s.toString() }
        })
        page.addView(nameField, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
        val err = tv(error, 14f, 0xFFE53935.toInt())
        err.setPadding(0, dp(12), 0, 0)
        errorView = err
        page.addView(err, LinearLayout.LayoutParams(MATCH, WRAP))
        val status = tv("", 14f, col(R.color.accent))
        status.setPadding(0, dp(6), 0, 0)
        statusView = status
        page.addView(status, LinearLayout.LayoutParams(MATCH, WRAP))
        page.addView(View(this), LinearLayout.LayoutParams(MATCH, 0, 1f))
        page.addView(button(tr("Next")) { sendCode() }, LinearLayout.LayoutParams(MATCH, dp(54)))
    }

    /** The assistant checks the number, then makes the code and writes the message around it. */
    private fun sendCode(resend: Boolean = false) {
        if (busy) return
        if (!resend && name.trim().isEmpty()) { error = tr("Name can't be empty"); errorView?.text = error; return }
        name = name.trim()
        busy = true
        error = ""
        errorView?.text = ""
        statusView?.text = tr("Checking the number...")
        Ai.checkPhone(digits) { v ->
            runOnUiThread {
                if (!v.ok) {
                    busy = false
                    error = v.reason.ifEmpty { tr("This number looks fake.") }
                    if (step == 1) { errorView?.text = error; statusView?.text = "" } else { render(false) }
                    return@runOnUiThread
                }
                statusView?.text = tr("The assistant is preparing your code...")
                val c = String.format("%05d", java.security.SecureRandom().nextInt(100000))
                Ai.issueCode(c, name) { msg ->
                    runOnUiThread {
                        busy = false
                        code = c
                        codeAt = SystemClock.elapsedRealtime()
                        tries = 0
                        error = ""
                        issued = msg
                        step = 2
                        render(!resend)
                        showBanner(msg)
                        Notifier.showPlain(applicationContext, "Rivgram", msg)
                    }
                }
            }
        }
    }

    private fun codeStep() {
        title(tr("Enter code"), tr("The assistant sent you a confirmation code.") + "\n+7 " + fmt(digits))
        val card = tv(issued, 15f, col(R.color.text))
        card.setPadding(dp(14), dp(12), dp(14), dp(12))
        val cardBg = GradientDrawable()
        cardBg.setColor((col(R.color.accent) and 0x00FFFFFF) or 0x1A000000)
        cardBg.cornerRadius = dp(12).toFloat()
        card.background = cardBg
        page.addView(card, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(18) })
        val input = field("", "00000", InputType.TYPE_CLASS_NUMBER, 5)
        input.textSize = 30f
        input.gravity = Gravity.CENTER
        input.letterSpacing = 0.35f
        codeField = input
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { if (s != null && s.length == 5) verify(s.toString()) }
        })
        page.addView(input, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(28) })
        val err = tv(error, 14f, 0xFFE53935.toInt())
        err.gravity = Gravity.CENTER
        err.setPadding(0, dp(10), 0, 0)
        errorView = err
        page.addView(err, LinearLayout.LayoutParams(MATCH, WRAP))
        val status = tv("", 14f, col(R.color.accent))
        status.gravity = Gravity.CENTER
        statusView = status
        page.addView(status, LinearLayout.LayoutParams(MATCH, WRAP))
        val resend = tv("", 15f, col(R.color.text2))
        resend.gravity = Gravity.CENTER
        resend.setPadding(0, dp(18), 0, dp(6))
        page.addView(resend, LinearLayout.LayoutParams(MATCH, WRAP))
        val tick = object : Runnable {
            override fun run() {
                val left = 30 - ((SystemClock.elapsedRealtime() - codeAt) / 1000).toInt()
                if (left > 0) {
                    resend.text = tr("Resend code in") + " 0:" + String.format("%02d", left)
                    resend.setTextColor(col(R.color.text2))
                    resend.setOnClickListener(null)
                    handler.postDelayed(this, 500)
                } else {
                    resend.text = tr("Send the code again")
                    resend.setTextColor(col(R.color.accent))
                    resend.setOnClickListener { sendCode(true) }
                }
            }
        }
        tick.run()
        val wrong = tv(tr("Wrong number?"), 15f, col(R.color.accent))
        wrong.gravity = Gravity.CENTER
        wrong.setPadding(0, dp(10), 0, dp(10))
        wrong.setOnClickListener { if (!busy) { step = 1; error = ""; render() } }
        page.addView(wrong, LinearLayout.LayoutParams(MATCH, WRAP))
        input.requestFocus()
    }

    private fun shake(v: View) {
        ObjectAnimator.ofFloat(v, "translationX", 0f, 22f, -22f, 14f, -14f, 6f, 0f).setDuration(400).start()
    }

    private fun verify(entered: String) {
        if (busy) return
        if (SystemClock.elapsedRealtime() - codeAt > 5 * 60 * 1000L) {
            error = tr("The code expired. Request a new one.")
            errorView?.text = error
            codeField?.let { shake(it); it.setText("") }
            return
        }
        if (entered == code) { finishSignUp(); return }
        tries++
        if (tries >= 3) { step = 1; error = tr("Too many attempts. Start again."); render(); return }
        error = tr("Wrong code. Try again.")
        errorView?.text = error
        codeField?.let { shake(it); it.setText("") }
    }

    private fun finishSignUp() {
        busy = true
        val logoPop = page.getChildAt(0)
        logoPop?.animate()?.scaleX(1.18f)?.scaleY(1.18f)?.setDuration(180)?.withEndAction { logoPop.animate().scaleX(1f).scaleY(1f).setDuration(160).start() }?.start()
        Repo.profile.phone = "+7$digits"
        Repo.renameMe(name)
        Cloud.suggestUsername(name) { u ->
            if (Repo.profile.username.isBlank()) Repo.profile.username = u
            Repo.save()
            Bot.ensure()
            Bot.welcome(applicationContext, name)
            getSharedPreferences("prefs", MODE_PRIVATE).edit().putBoolean("welcomed", true).apply()
            Cloud.start(applicationContext)
            showLoading()
        }
    }

    /** A card slides down from the top, like a notification. */
    private fun showBanner(text: String) {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.HORIZONTAL
        card.gravity = Gravity.CENTER_VERTICAL
        card.setPadding(dp(12), dp(10), dp(14), dp(10))
        val bg = GradientDrawable()
        bg.setColor(col(R.color.bg))
        bg.setStroke(dp(1), col(R.color.divider))
        bg.cornerRadius = dp(16).toFloat()
        card.background = bg
        card.elevation = dp(8).toFloat()
        val icon = ImageView(this)
        Bot.logo(this)?.let {
            val d = androidx.core.graphics.drawable.RoundedBitmapDrawableFactory.create(resources, it)
            d.isCircular = true
            icon.setImageDrawable(d)
        }
        card.addView(icon, LinearLayout.LayoutParams(dp(40), dp(40)))
        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        texts.setPadding(dp(12), 0, 0, 0)
        texts.addView(tv("Rivgram", 14f, col(R.color.text), true))
        texts.addView(tv(text, 15f, col(R.color.text)))
        card.addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f))
        val lp = FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP)
        lp.setMargins(dp(12), dp(12), dp(12), 0)
        card.translationY = -dp(200).toFloat()
        root.addView(card, lp)
        card.animate().translationY(0f).setDuration(350).start()
        handler.postDelayed({
            card.animate().translationY(-dp(200).toFloat()).setDuration(300).withEndAction { root.removeView(card) }.start()
        }, 7000)
    }

    /** The logo flies in once, a light runs around it while the app connects, a check mark pops in, then the chats open. */
    private fun showLoading() {
        handler.removeCallbacksAndMessages(null)
        val ov = FrameLayout(this)
        ov.setBackgroundColor(col(R.color.bg))
        ov.isClickable = true
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER
        val art = RivSplash(this)
        box.addView(art, LinearLayout.LayoutParams(dp(200), dp(200)))
        val title = tv("Rivgram", 30f, col(R.color.text), true)
        title.setPadding(0, dp(24), 0, dp(6))
        box.addView(title, LinearLayout.LayoutParams(WRAP, WRAP))
        val status = tv(tr("Connecting..."), 15f, col(R.color.text2))
        box.addView(status, LinearLayout.LayoutParams(WRAP, WRAP))
        val tick = ImageView(this)
        tick.setImageResource(R.drawable.ic_check_circle)
        tick.imageTintList = android.content.res.ColorStateList.valueOf(col(R.color.accent))
        tick.visibility = View.INVISIBLE
        box.addView(tick, LinearLayout.LayoutParams(dp(36), dp(36)).apply { topMargin = dp(14) })
        ov.addView(box, FrameLayout.LayoutParams(MATCH, MATCH))
        ov.alpha = 0f
        addContentView(ov, ViewGroup.LayoutParams(MATCH, MATCH))
        ov.animate().alpha(1f).setDuration(260).start()
        val t0 = SystemClock.elapsedRealtime()
        var finishing = false
        art.fly { art.setLoading(true) }
        val check = object : Runnable {
            override fun run() {
                val el = SystemClock.elapsedRealtime() - t0
                val ready = Cloud.status != "connecting"
                if (!finishing && ((el > 2600 && ready) || el > 10000)) {
                    finishing = true
                    art.setLoading(false)
                    status.text = if (Cloud.status == "online") tr("Online") else tr("Connecting...")
                    tick.visibility = View.VISIBLE
                    tick.scaleX = 0f
                    tick.scaleY = 0f
                    tick.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(OvershootInterpolator(2.2f)).start()
                    handler.postDelayed({
                        startActivity(Intent(this@RegisterActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                        finish()
                    }, 700)
                } else if (!finishing) {
                    status.text = tr("Connecting...")
                    handler.postDelayed(this, 250)
                }
            }
        }
        handler.postDelayed(check, 250)
    }
}
