package com.rivgram.app

import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts

/** Step-by-step creation of a group (members, then name) or a channel (info, type, subscribers). */
class CreateChatActivity : BaseActivity() {
    private var type = ChatType.GROUP
    private var step = 1
    private var nameVal = ""
    private var descVal = ""
    private var publicVal = true
    private var linkVal = ""
    private var privLink = ""
    private var photo: String? = null
    private var created = false

    private val isChannel: Boolean get() = type == ChatType.CHANNEL

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) savePhoto(uri)
    }

    override val screenTitle: String
        get() = when {
            !isChannel -> tr("New Group")
            step == 1 -> tr("New Channel")
            else -> tr("Channel Type")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        type = if (intent.getStringExtra("type") == "channel") ChatType.CHANNEL else ChatType.GROUP
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { goBack() }
        })
    }

    override fun onSupportNavigateUp(): Boolean { goBack(); return true }

    override fun onDestroy() {
        if (!created) Repo.deleteMedia(photo)
        super.onDestroy()
    }

    private fun goBack() {
        if (step > 1) { step--; reload() } else finish()
    }

    private fun reload() {
        supportActionBar?.title = screenTitle
        content.removeAllViews()
        fab.visibility = android.view.View.GONE
        render()
    }

    private fun toast(s: String) = snack(this, s)

    private fun savePhoto(uri: Uri) {
        Thread {
            val f = copyUriToMedia(this, uri, "jpg", 25L * 1024 * 1024)
            runOnUiThread {
                if (isFinishing) { f?.delete(); return@runOnUiThread }
                if (f == null) { toast(tr("Could not load the photo")); return@runOnUiThread }
                Repo.deleteMedia(photo)
                photo = f.absolutePath
                reload()
            }
        }.start()
    }

    override fun render() {
        when {
            !isChannel -> groupName()
            step == 1 -> channelInfo()
            else -> channelType()
        }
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

    /** Photo circle + name field, as in Telegram's "New Group" / "New Channel". */
    private fun nameHeader() {
        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setBackgroundColor(col(R.color.bg))
        top.setPadding(dp(16), dp(14), dp(16), dp(6))
        val fallback = FrameLayout(this)
        val bg = GradientDrawable()
        bg.shape = GradientDrawable.OVAL
        bg.setColor(0xFF8FA3B5.toInt())
        fallback.background = bg
        fallback.layoutParams = LinearLayout.LayoutParams(dp(64), dp(64))
        val cam = ImageView(this)
        cam.setImageResource(R.drawable.ic_camera)
        cam.setColorFilter(0xFFFFFFFF.toInt())
        fallback.addView(cam, FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
        val av = photoView(photo, 64, fallback)
        av.setOnClickListener { pickPhoto.launch("image/*") }
        top.addView(av)
        val name = field(nameVal, if (isChannel) tr("Channel name") else tr("Group name"), 64) { nameVal = it }
        top.addView(name, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(16) })
        content.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun groupName() {
        nameHeader()
        val box = LinearLayout(this)
        box.setBackgroundColor(col(R.color.bg))
        box.setPadding(dp(16), 0, dp(16), dp(8))
        box.addView(field(descVal, tr("Description (optional)"), 255) { descVal = it }, LinearLayout.LayoutParams(MATCH, WRAP))
        content.addView(box, LinearLayout.LayoutParams(MATCH, WRAP))
        content.gap()
        content.switchRow(tr("Public group"), if (publicVal) tr("Anyone can find and join it") else tr("Only people you add"), publicVal) { publicVal = it; reload() }
        if (publicVal) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setBackgroundColor(col(R.color.bg))
            row.setPadding(dp(16), 0, dp(16), dp(4))
            row.addView(tv(Repo.LINK, 16f, col(R.color.text2)))
            row.addView(field(linkVal, "link", 32) { linkVal = it }, LinearLayout.LayoutParams(0, WRAP, 1f))
            content.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
            content.note(tr("People can find your group by this link."))
        }
        content.note(tr("You can add people after the group is created."))
        setFab(R.drawable.ic_check) {
            if (nameVal.trim().isEmpty()) toast(tr("Enter a group name")) else checkLinkAndCreate()
        }
    }

    private fun channelInfo() {
        nameHeader()
        val box = LinearLayout(this)
        box.setBackgroundColor(col(R.color.bg))
        box.setPadding(dp(16), 0, dp(16), dp(8))
        box.addView(field(descVal, tr("Description (optional)"), 255) { descVal = it }, LinearLayout.LayoutParams(MATCH, WRAP))
        content.addView(box, LinearLayout.LayoutParams(MATCH, WRAP))
        content.note(tr("You can provide an optional description for your channel."))
        setFab(R.drawable.ic_arrow_forward) {
            if (nameVal.trim().isEmpty()) toast(tr("Enter a channel name"))
            else {
                if (linkVal.isEmpty()) linkVal = nameVal.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                if (privLink.isEmpty()) privLink = Repo.makeLink(nameVal, false)
                step = 2
                reload()
            }
        }
    }

    private fun channelType() {
        content.header(tr("Channel Type"))
        content.row(tr("Public"), null, if (publicVal) R.drawable.ic_tick_accent else R.drawable.ic_circle_o) { publicVal = true; reload() }
        content.divider()
        content.row(tr("Private"), null, if (!publicVal) R.drawable.ic_tick_accent else R.drawable.ic_circle_o) { publicVal = false; reload() }
        content.note(
            if (publicVal) tr("Public channels can be found in search, anyone can join them.")
            else tr("Private channels can only be joined via an invite link.")
        )
        if (publicVal) {
            content.header(tr("Public link"))
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setBackgroundColor(col(R.color.bg))
            row.setPadding(dp(16), 0, dp(16), dp(4))
            row.addView(tv(Repo.LINK, 16f, col(R.color.text2)))
            row.addView(field(linkVal, "link", 32) { linkVal = it }, LinearLayout.LayoutParams(0, WRAP, 1f))
            content.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
            content.note(tr("People can share this link with others and find your channel in search."))
        } else {
            content.header(tr("Invite link"))
            content.block(privLink)
            content.note(tr("People can join your channel by following this link."))
        }
        setFab(R.drawable.ic_arrow_forward) {
            if (publicVal) {
                val l = linkVal.trim()
                linkVal = l
                checkLinkAndCreate()
            } else create()
        }
    }

    /** Public links must be 5-32 letters and unique (also on the server). */
    private fun checkLinkAndCreate() {
        if (!publicVal) { create(); return }
        val l = linkVal.trim().lowercase().ifEmpty { nameVal.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_') }
        linkVal = l
        if (!Regex("[A-Za-z0-9_]{5,32}").matches(l)) { toast(tr("Link must be 5-32 letters, digits or _")); return }
        if (Repo.chats.any { it.link.equals(Repo.LINK + l, ignoreCase = true) }) { toast(tr("This link is already taken")); return }
        Cloud.linkTaken(Repo.LINK + l) { taken ->
            if (taken) toast(tr("This link is already taken")) else create()
        }
    }

    private fun create() {
        val c = Repo.create(nameVal.trim(), type, descVal.trim(), publicVal)
        if (isChannel) c.link = if (publicVal) Repo.LINK + linkVal else privLink
        else c.link = if (publicVal) Repo.LINK + linkVal else Repo.makeLink(nameVal, false)
        c.avatarPath = photo
        created = true
        Cloud.publishChat(c)
        Repo.save()
        startActivity(Intent(this, ChatActivity::class.java).putExtra("id", c.id))
        finish()
    }
}
