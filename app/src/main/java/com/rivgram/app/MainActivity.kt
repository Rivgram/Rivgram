package com.rivgram.app

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.SwitchCompat
import androidx.appcompat.widget.Toolbar
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {
    private lateinit var drawer: DrawerLayout
    private lateinit var adapter: ChatAdapter
    private lateinit var list: RecyclerView
    private var query = ""
    private lateinit var mini: MiniPlayerBar
    private lateinit var fab: android.widget.ImageButton
    private lateinit var fabMenu: View
    private lateinit var fabScrim: View
    private lateinit var fabGroup: View
    private lateinit var fabChannel: View
    private lateinit var fabMessage: View
    private var fabOpen = false
    private val presenceListener: () -> Unit = { refresh() }
    private val cloudListener: () -> Unit = { refresh() }
    private val askNotif = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.apply(this)
        super.onCreate(savedInstanceState)
        if (!getSharedPreferences("prefs", MODE_PRIVATE).getBoolean("welcomed", false)) {
            startActivity(Intent(this, WelcomeActivity::class.java))
            finish()
            return
        }
        setContentView(R.layout.activity_main)
        Cloud.start(applicationContext)
        handleLink(intent)
        Updater.onAppStart(this)
        drawer = findViewById(R.id.drawer)
        val tb = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(tb)
        supportActionBar?.title = "Rivgram"
        mini = MiniPlayerBar(this, tb)
        tb.setNavigationIcon(R.drawable.ic_menu)
        tb.setNavigationOnClickListener { drawer.openDrawer(GravityCompat.START) }

        adapter = ChatAdapter({ c ->
            startActivity(Intent(this, ChatActivity::class.java).putExtra("id", c.id))
        }, { c -> chatMenu(c) })
        list = findViewById(R.id.chatList)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter

        fab = findViewById(R.id.fab)
        fabMenu = findViewById(R.id.fabMenu)
        fabScrim = findViewById(R.id.fabScrim)
        fabGroup = findViewById(R.id.fabGroup)
        fabChannel = findViewById(R.id.fabChannel)
        fabMessage = findViewById(R.id.fabMessage)
        findViewById<TextView>(R.id.fabMessageLabel).text = tr("New Message")
        fabMessage.setOnClickListener { closeFab(); startActivity(Intent(this, FindUsersActivity::class.java)) }
        findViewById<TextView>(R.id.fabGroupLabel).text = tr("New Group")
        findViewById<TextView>(R.id.fabChannelLabel).text = tr("New Channel")
        fab.setOnClickListener { if (fabOpen) closeFab() else openFab() }
        fabScrim.setOnClickListener { closeFab() }
        fabGroup.setOnClickListener { closeFab(); startCreate(false) }
        fabChannel.setOnClickListener { closeFab(); startCreate(true) }

        // Drawer: New Group, New Channel, Saved Messages, Settings. Night mode is the moon in the header.
        val entries = listOf(
            MenuEntry(R.drawable.ic_o_group, tr("New Group")) { closeAnd { startCreate(false) } },
            MenuEntry(R.drawable.ic_o_channel, tr("New Channel")) { closeAnd { startCreate(true) } },
            MenuEntry(R.drawable.ic_o_bookmark, tr("Saved Messages")) {
                closeAnd {
                    val saved = Repo.chats.firstOrNull { it.type == ChatType.SAVED }
                    if (saved != null) startActivity(Intent(this, ChatActivity::class.java).putExtra("id", saved.id))
                }
            },
            MenuEntry(R.drawable.ic_settings, tr("Settings")) { closeAnd { startActivity(Intent(this, SettingsActivity::class.java)) } }
        )
        val menu = findViewById<RecyclerView>(R.id.menuList)
        menu.layoutManager = LinearLayoutManager(this)
        menu.adapter = MenuAdapter(entries)

        findViewById<View>(R.id.hdrBox).setOnClickListener {
            closeAnd { startActivity(Intent(this, SettingsActivity::class.java)) }
        }
        findViewById<ImageButton>(R.id.hdrMoon).setOnClickListener { v ->
            Anim.spin(v) { Themes.set(this, if (Themes.isDark()) 0 else 2, Themes.accent) }
        }
    }

    private fun closeAnd(block: () -> Unit) {
        drawer.closeDrawer(GravityCompat.START)
        block()
    }

    /** The pencil rotates into a cross and two mini buttons (group, channel) fly out. */
    private fun openFab() {
        if (fabOpen) return
        fabOpen = true
        fabScrim.visibility = View.VISIBLE
        fabScrim.alpha = 0f
        fabScrim.animate().alpha(1f).setDuration(180).start()
        fabMenu.visibility = View.VISIBLE
        listOf(fabGroup, fabChannel, fabMessage).forEachIndexed { i, v ->
            v.alpha = 0f
            v.translationY = dp(20).toFloat()
            v.scaleX = 0.8f
            v.scaleY = 0.8f
            v.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setStartDelay(i * 55L).setDuration(200).start()
        }
        fab.animate().rotation(90f).setDuration(220).start()
        fab.postDelayed({ if (fabOpen) fab.setImageResource(R.drawable.ic_close) }, 90)
    }

    private fun closeFab() {
        if (!fabOpen) return
        fabOpen = false
        fabScrim.animate().alpha(0f).setDuration(150).withEndAction { if (!fabOpen) fabScrim.visibility = View.GONE }.start()
        listOf(fabMessage, fabChannel, fabGroup).forEachIndexed { i, v ->
            v.animate().alpha(0f).translationY(dp(20).toFloat()).setStartDelay(i * 40L).setDuration(140).start()
        }
        fabMenu.postDelayed({ if (!fabOpen) fabMenu.visibility = View.GONE }, 230)
        fab.animate().rotation(0f).setDuration(220).start()
        fab.postDelayed({ if (!fabOpen) fab.setImageResource(R.drawable.ic_edit) }, 90)
    }

    /** Opens rivgram:// links (public chats and private invites). */
    private fun handleLink(i: Intent?) {
        val d = i?.data ?: return
        if (d.scheme == "rivgram" || d.scheme == "tgclone") startActivity(Intent(this, FindUsersActivity::class.java).putExtra("link", d.toString()))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLink(intent)
    }

    private fun startCreate(channel: Boolean) {
        startActivity(Intent(this, CreateChatActivity::class.java).putExtra("type", if (channel) "channel" else "group"))
    }

    private fun chatMenu(c: Chat) {
        val items = mutableListOf<Sheet.Item>()
        items.add(Sheet.Item(if (c.pinned) tr("Unpin") else tr("Pin"), R.drawable.ic_pin) { c.pinned = !c.pinned; refresh() })
        if (c.type != ChatType.SAVED) {
            items.add(Sheet.Item(if (c.notifications) tr("Mute") else tr("Unmute"),
                if (c.notifications) R.drawable.ic_bell_off else R.drawable.ic_o_bell) { c.notifications = !c.notifications; refresh() })
            items.add(Sheet.Item(tr("Archive"), R.drawable.ic_archive_gray) { c.archived = true; c.pinned = false; refresh() })
            if (c.type != ChatType.BOT) items.add(Sheet.Item(tr("Delete"), R.drawable.ic_delete, true) { deleteChat(c) })
        }
        Sheet.show(this, chatTitle(c), items)
    }

    /** Removes the chat at once and shows "Chat deleted  UNDO" (no confirmation window). */
    private fun deleteChat(c: Chat) {
        val idx = Repo.chats.indexOf(c)
        val saved = ArrayList(c.messages)
        val priv = c.type == ChatType.PRIVATE
        if (priv) c.messages.clear() else Repo.chats.remove(c)
        refresh()
        UndoBar.show(this, tr("Chat deleted"), 88, {
            if (priv) c.messages.addAll(saved) else Repo.chats.add(idx.coerceIn(0, Repo.chats.size), c)
            refresh()
        }, {
            saved.forEach { Repo.dropMedia(it) }
            Cloud.forget(c)
            if (!priv) Repo.deleteMedia(c.avatarPath)
            Repo.save()
        })
    }

    private fun refresh() {
        val shown = Repo.chats.filter {
            !it.archived && (it.type != ChatType.PRIVATE || it.messages.isNotEmpty()) &&
                (query.isEmpty() || chatTitle(it).contains(query, ignoreCase = true))
        }
        adapter.submit(
            shown.sortedWith(
                compareByDescending<Chat> { it.pinned }.thenByDescending { c ->
                    Math.max(c.created, c.messages.lastOrNull { m -> !m.service }?.ts ?: 0L)
                }
            )
        )
        val hint = findViewById<TextView>(R.id.emptyHint)
        hint.text = tr("No chats yet. Tap the pencil and choose New Message to find people, or create a group.")
        hint.visibility = if (shown.all { it.type == ChatType.SAVED }) View.VISIBLE else View.GONE
        val arch = Repo.chats.filter { it.archived }
        val row = findViewById<View>(R.id.archiveRow)
        row.visibility = if (arch.isEmpty()) View.GONE else View.VISIBLE
        findViewById<TextView>(R.id.archiveTitle).text = tr("Archived Chats")
        findViewById<TextView>(R.id.archiveSub).text = arch.joinToString(", ") { chatTitle(it) }
        row.setOnClickListener { startActivity(Intent(this, ArchiveActivity::class.java)) }
    }

    override fun onResume() {
        super.onResume()
        Themes.check(this)
        mini.onResume()
        Presence.addListener(presenceListener)
        Cloud.addListener(cloudListener)
        // Android 13+: ask once for notifications (needed for the player's Stop button).
        val prefs = getSharedPreferences("prefs", MODE_PRIVATE)
        if (android.os.Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked_notif", false) &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            prefs.edit().putBoolean("asked_notif", true).apply()
            askNotif.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        val p = Repo.profile
        findViewById<TextView>(R.id.hdrName).text = Repo.ME_TITLE
        findViewById<TextView>(R.id.hdrPhone).text = p.phone + (if (p.username.isNotBlank()) "   @" + p.username else "")
        val box = findViewById<FrameLayout>(R.id.hdrAvatarBox)
        box.removeAllViews()
        box.addView(meAvatar(64))
        list.itemAnimator = if (p.animations) DefaultItemAnimator() else null
        refresh()
    }

    override fun onPause() { Repo.save(); mini.onPause(); Presence.removeListener(presenceListener); Cloud.removeListener(cloudListener); super.onPause() }

    override fun onStop() { UndoBar.flush(); super.onStop() }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main, menu)
        menu.findItem(R.id.action_updates)?.title = tr("Check for updates")
        val sv = menu.findItem(R.id.action_search).actionView as SearchView
        sv.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(q: String?) = false
            override fun onQueryTextChange(q: String?): Boolean {
                query = q.orEmpty(); refresh(); return true
            }
        })
        return true
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean {
        if (item.itemId == R.id.action_updates) { Updater.checkAndShow(this); return true }
        return super.onOptionsItemSelected(item)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (fabOpen) closeFab()
        else if (drawer.isDrawerOpen(GravityCompat.START)) drawer.closeDrawer(GravityCompat.START)
        else super.onBackPressed()
    }
}
