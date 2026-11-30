package com.rivgram.app

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar

abstract class BaseActivity : AppCompatActivity() {
    lateinit var content: LinearLayout
    lateinit var fab: android.widget.ImageButton
    private lateinit var mini: MiniPlayerBar
    open val screenTitle: String get() = ""
    open val doneMenu: Boolean get() = false

    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_simple)
        setSupportActionBar(findViewById<Toolbar>(R.id.toolbar))
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        content = findViewById(R.id.content)
        fab = findViewById(R.id.fab)
        mini = MiniPlayerBar(this, findViewById(R.id.toolbar))
    }

    override fun onResume() {
        super.onResume()
        Themes.check(this)
        mini.onResume()
        supportActionBar?.title = screenTitle
        content.removeAllViews()
        fab.visibility = android.view.View.GONE
        render()
    }

    override fun onPause() { Repo.save(); Cloud.pushAll(); mini.onPause(); super.onPause() }

    abstract fun render()

    /** Round blue button in the corner (next / done), like Telegram's wizards. */
    fun setFab(icon: Int, onClick: (() -> Unit)?) {
        if (onClick == null) { fab.visibility = android.view.View.GONE; return }
        fab.setImageResource(icon)
        fab.visibility = android.view.View.VISIBLE
        fab.setOnClickListener { onClick() }
    }
    open fun onDone() { finish() }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (doneMenu) menuInflater.inflate(R.menu.done, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_done) { onDone(); return true }
        return super.onOptionsItemSelected(item)
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }
}

private fun opt(label: String, icon: Int, danger: Boolean = false, f: () -> Unit) =
    Sheet.Item(label, icon, danger, false, f)

/** Actions on a member: promote, edit rights, dismiss, remove. */
fun AppCompatActivity.memberActions(chat: Chat, m: Member, done: () -> Unit) {
    if (m.id == Repo.ME_ID || m.role == Role.OWNER) return
    val role = Repo.role(chat)
    val opts = mutableListOf<Sheet.Item>()
    if (role == Role.OWNER) {
        if (m.role == Role.MEMBER) {
            opts.add(opt(tr("Promote to admin"), R.drawable.ic_star) {
                Repo.promote(chat, m)
                startActivity(Intent(this, AdminRightsActivity::class.java)
                    .putExtra("id", chat.id).putExtra("member", m.id))
            })
        } else {
            opts.add(opt(tr("Edit admin rights"), R.drawable.ic_edit_gray) {
                startActivity(Intent(this, AdminRightsActivity::class.java)
                    .putExtra("id", chat.id).putExtra("member", m.id))
            })
            opts.add(opt(tr("Dismiss admin"), R.drawable.ic_block) { Repo.demote(chat, m); done() })
        }
    }
    if (Repo.can(chat, AdminRight.BAN) && (m.role == Role.MEMBER || role == Role.OWNER)) {
        opts.add(opt(tr("Remove from " + chat.kind), R.drawable.ic_delete, true) { Repo.remove(chat, m); done() })
    }
    if (opts.isEmpty()) return
    Sheet.show(this, m.name, opts)
}

/** Opens the people search to add somebody to the group or channel. */
fun AppCompatActivity.addMembersDialog(chat: Chat, done: () -> Unit) {
    startActivity(Intent(this, FindUsersActivity::class.java).putExtra("addTo", chat.id))
}

fun AppCompatActivity.openUser(chat: Chat?, m: Member) {
    if (m.id == Repo.ME_ID) startActivity(Intent(this, SettingsActivity::class.java))
    else startActivity(Intent(this, UserActivity::class.java).putExtra("uid", m.id).putExtra("id", chat?.id ?: -1))
}

fun AppCompatActivity.promptText(title: String, current: String, max: Int, onOk: (String) -> Unit) {
    Sheet.input(this, title, current, max, onOk)
}

fun AppCompatActivity.choose(title: String, options: Array<String>, current: String, onPick: (String) -> Unit) {
    Sheet.show(this, title, options.map { o -> Sheet.Item(tr(o), 0, false, o == current) { onPick(o) } })
}

fun AppCompatActivity.pickList(title: String, items: List<String>, onPick: (Int) -> Unit) {
    Sheet.show(this, title, items.mapIndexed { i, label -> Sheet.Item(label) { onPick(i) } })
}
