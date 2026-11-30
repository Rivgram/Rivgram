package com.rivgram.app

import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts

class EditProfileActivity : BaseActivity() {
    private var nameVal = ""
    private var bioVal = ""
    private var userVal = ""
    private var phoneVal = ""
    override val screenTitle: String get() = tr("Edit profile")
    override val doneMenu: Boolean get() = true

    private val pickAvatar = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) saveAvatar(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = Repo.profile
        nameVal = p.name; bioVal = p.bio; userVal = p.username; phoneVal = p.phone
    }

    private fun toast(s: String) = snack(this, s)

    private fun saveAvatar(uri: Uri) {
        Thread {
            val f = copyUriToMedia(this, uri, "jpg", 25L * 1024 * 1024)
            runOnUiThread {
                if (isFinishing) { f?.delete(); return@runOnUiThread }
                if (f == null) { toast(tr("Could not load the photo")); return@runOnUiThread }
                Repo.deleteMedia(Repo.profile.avatarPath)
                Repo.profile.avatarPath = f.absolutePath
                Repo.save()
                content.removeAllViews(); render()
            }
        }.start()
    }

    override fun onDone() {
        val n = nameVal.trim()
        val u = userVal.trim().removePrefix("@").lowercase()
        if (n.isEmpty()) { toast(tr("Name can't be empty")); return }
        if (u.isNotEmpty() && !Regex("[a-z][a-z0-9_]{4,31}").matches(u)) { toast(tr("5-32 letters, digits or _, starting with a letter")); return }
        val p = Repo.profile
        val save = {
            Repo.renameMe(n)
            p.bio = bioVal.trim()
            p.username = u
            Repo.save()
            Thread { Cloud.pushProfile() }.start()
            finish()
        }
        if (u.isNotEmpty() && u != p.username) Cloud.usernameTaken(u) { taken -> if (taken) toast(tr("This username is already taken")) else save() }
        else save()
    }

    private fun field(text: String, hint: String, max: Int, onText: (String) -> Unit): EditText {
        val e = EditText(this)
        e.setText(text)
        e.hint = hint
        e.limit(max)
        e.setTextColor(col(R.color.text))
        e.setHintTextColor(col(R.color.text2))
        e.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { onText(s.toString()) }
        })
        return e
    }

    private fun card(vararg views: android.view.View) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setBackgroundColor(col(R.color.bg))
        box.setPadding(dp(16), 0, dp(16), dp(8))
        views.forEach { box.addView(it, LinearLayout.LayoutParams(MATCH, WRAP)) }
        content.addView(box, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    override fun render() {
        val p = Repo.profile
        val top = LinearLayout(this)
        top.orientation = LinearLayout.VERTICAL
        top.gravity = Gravity.CENTER_HORIZONTAL
        top.setBackgroundColor(col(R.color.bg))
        top.setPadding(0, dp(20), 0, dp(12))
        val av = meAvatar(96)
        av.setOnClickListener { pickAvatar.launch("image/*") }
        top.addView(av)
        val link = tv(tr("Set new photo"), 15f, col(R.color.accent), true)
        link.setPadding(0, dp(12), 0, 0)
        link.setOnClickListener { pickAvatar.launch("image/*") }
        top.addView(link)
        content.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))
        content.gap()

        content.header(tr("Name"))
        card(field(nameVal, tr("Name"), 64) { nameVal = it })
        content.divider()
        content.gap()
        content.header(tr("Bio"))
        val counter = tv(bioVal.length.toString() + "/140", 12f, col(R.color.text2))
        counter.gravity = Gravity.END
        card(field(bioVal, tr("Bio"), 140) { bioVal = it; counter.text = it.length.toString() + "/140" }, counter)
        content.note(tr("Any details such as age, occupation or city."))

        content.header(tr("Username"))
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.addView(tv("@", 16f, col(R.color.text2)))
        row.addView(field(userVal.removePrefix("@"), tr("Username"), 32) { userVal = it }, LinearLayout.LayoutParams(0, WRAP, 1f))
        card(row)
        content.note(tr("You can choose a username. Other people can then find you by it."))

        content.header(tr("Phone number"))
        content.infoRow(phoneVal, tr("The number cannot be changed here"))
        content.gap(40)
    }
}
