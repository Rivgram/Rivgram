package com.rivgram.app

import android.os.Bundle
import android.text.Editable
import android.text.InputFilter
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout

class AdminRightsActivity : BaseActivity() {
    private lateinit var chat: Chat
    private lateinit var member: Member
    override val screenTitle: String get() = tr("Admin rights")
    override val doneMenu: Boolean get() = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        chat = Repo.find(intent.getIntExtra("id", 0)) ?: run { finish(); return }
        val mid = intent.getIntExtra("member", -1)
        member = chat.members.firstOrNull { it.id == mid } ?: run { finish(); return }
    }

    override fun render() {
        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setBackgroundColor(col(R.color.bg))
        top.setPadding(dp(16), dp(12), dp(16), dp(12))
        top.addView(avatarView(member.name, member.id + 7, 56))
        val info = LinearLayout(this)
        info.orientation = LinearLayout.VERTICAL
        info.setPadding(dp(16), 0, 0, 0)
        info.addView(tv(member.name, 18f, col(R.color.text), true))
        info.addView(tv(member.statusText(), 14f, col(R.color.text2)))
        top.addView(info)
        content.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))
        content.gap()

        content.header(tr("What can this admin do?"))
        AdminRight.values().forEachIndexed { i, r ->
            if (i > 0) content.divider()
            content.switchRow(tr(r.label), null, member.rights.contains(r)) { on ->
                if (on) member.rights.add(r) else member.rights.remove(r)
                Repo.log(chat, Repo.ME_NAME + (if (on) " gave " else " removed ") + "\"" + r.label + "\" " + (if (on) "to " else "from ") + member.name)
            }
        }
        content.gap()

        content.header(tr("Custom title"))
        val box = LinearLayout(this)
        box.setBackgroundColor(col(R.color.bg))
        box.setPadding(dp(16), 0, dp(16), dp(8))
        val e = EditText(this)
        e.setText(member.title)
        e.hint = tr("Admin")
        e.setTextColor(col(R.color.text))
        e.setHintTextColor(col(R.color.text2))
        e.filters = arrayOf(InputFilter.LengthFilter(16))
        e.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { member.title = s.toString() }
        })
        box.addView(e, LinearLayout.LayoutParams(MATCH, WRAP))
        content.addView(box, LinearLayout.LayoutParams(MATCH, WRAP))
        content.note(tr("A custom title is shown to all members instead of \"Admin\"."))

        content.row(tr("Dismiss admin"), titleColor = col(R.color.danger)) {
            Repo.demote(chat, member)
            finish()
        }
        content.gap(40)
    }
}
