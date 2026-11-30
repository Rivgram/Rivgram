package com.rivgram.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.text.Editable
import android.text.TextWatcher
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.GridView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File

class ChatActivity : AppCompatActivity() {
    private lateinit var chat: Chat
    private lateinit var adapter: MessageAdapter
    private lateinit var list: RecyclerView
    private lateinit var composer: LinearLayout
    private lateinit var bar: TextView
    private lateinit var input: EditText
    private lateinit var pinBar: LinearLayout
    private lateinit var pinText: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var lastSent = 0L

    private lateinit var sendBtn: ImageButton
    private lateinit var emojiBtn: ImageButton
    private lateinit var emojiPanel: LinearLayout
    private var panelOpen = false
    private var stickerPack = 0
    private var gifQuery = ""
    private val gifItems = mutableListOf<GifItem>()
    private var gifOffset = 0
    private var gifLoading = false
    private var gifEnd = false
    private var gifError: String? = null
    private var gifGen = 0
    private var gifCats: List<String> = emptyList()
    private var gifAdapter: GifGridAdapter? = null
    private var gifStatus: TextView? = null
    private val selected = linkedSetOf<Int>()
    private lateinit var selBar: LinearLayout
    private lateinit var selCount: TextView
    private lateinit var selCopy: ImageButton
    private lateinit var selPin: ImageButton
    private lateinit var selEdit: ImageButton
    private lateinit var selDelete: ImageButton
    private lateinit var selForward: ImageButton
    private lateinit var editBar: LinearLayout
    private lateinit var editPreview: TextView
    private var editingId = -1
    private var replyId = 0
    private lateinit var editIcon: android.widget.ImageView
    private lateinit var mini: MiniPlayerBar
    private var lastPlayerState = ""
    private val playerListener: () -> Unit = {
        val st = Player.playingPath.toString() + Player.isPlaying
        if (st != lastPlayerState) { lastPlayerState = st; adapter.notifyDataSetChanged() }
        else adapter.refreshProgress(list)
    }
    private var panelTab = 0
    private lateinit var headTitle: TextView
    private lateinit var headSub: TextView
    private lateinit var headAvatar: TextView
    private lateinit var headAvatarIcon: android.widget.ImageView
    private var recorder: MediaRecorder? = null
    private val recAmps = ArrayList<Int>()
    private val ampHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val ampTick = object : Runnable {
        override fun run() {
            val r = recorder ?: return
            try { recAmps.add(r.maxAmplitude) } catch (e: Exception) { }
            ampHandler.postDelayed(this, 100)
        }
    }

    /** Loudness of the voice message as 40 bars (stored with the message). */
    private fun ampBars(): String? {
        if (recAmps.size < 4) return null
        val n = 40
        val out = IntArray(n)
        for (i in 0 until n) {
            val a = i * recAmps.size / n
            val b = Math.min(recAmps.size, Math.max(a + 1, (i + 1) * recAmps.size / n))
            var mx = 0
            for (j in a until b) mx = Math.max(mx, recAmps[j])
            out[i] = mx
        }
        val top = Math.max(1, out.maxOrNull() ?: 1)
        return out.joinToString(",") { (4 + it * 27 / top).toString() }
    }
    private var recFile: File? = null
    private var recStart = 0L
    private var fileCounter = 0

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) sendPicked(uri, MsgKind.IMAGE)
    }
    private val pickFile = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) sendPicked(uri, MsgKind.FILE)
    }
    private val pickAudio = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) sendPicked(uri, MsgKind.AUDIO)
    }
    private val pickVideo = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) sendPicked(uri, MsgKind.VIDEO)
    }
    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else toast(tr("Microphone permission is needed for voice messages"))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Themes.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)
        chat = Repo.find(intent.getIntExtra("id", 1)) ?: run { finish(); return }

        val tb = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(tb)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowTitleEnabled(false)
        headTitle = findViewById(R.id.headTitle)
        headSub = findViewById(R.id.headSub)
        headAvatar = findViewById(R.id.headAvatar)
        headAvatarIcon = findViewById(R.id.headAvatarIcon)
        if (chat.ownerUid == Bot.ID) tb.setOnClickListener { startActivity(Intent(this, BotInfoActivity::class.java)) }
        else if (chat.type != ChatType.BOT && chat.type != ChatType.SAVED) tb.setOnClickListener { openInfo() }

        adapter = MessageAdapter(chat, { selected.isNotEmpty() }, { m -> m.id in selected }, { m -> toggleSel(m) },
            { m, v -> messagePopup(m, v) }, { id -> scrollToMessage(id) })
        list = findViewById(R.id.messages)
        list.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        list.adapter = adapter

        composer = findViewById(R.id.composer)
        bar = findViewById(R.id.bar)
        input = findViewById(R.id.input)
        input.limit(4096)
        pinBar = findViewById(R.id.pinBar)
        selBar = findViewById(R.id.selBar)
        selCount = findViewById(R.id.selCount)
        selCopy = findViewById(R.id.selCopy)
        selPin = findViewById(R.id.selPin)
        selEdit = findViewById(R.id.selEdit)
        selDelete = findViewById(R.id.selDelete)
        selForward = findViewById(R.id.selForward)
        selForward.setOnClickListener { Stickers.forward(this, chat, selMsgs()) { clearSel() } }
        editBar = findViewById(R.id.editBar)
        editIcon = findViewById(R.id.editIcon)
        editPreview = findViewById(R.id.editPreview)
        findViewById<TextView>(R.id.editTitle).text = tr("Edit message")
        findViewById<ImageButton>(R.id.editClose).setOnClickListener { if (editingId != -1) cancelEdit() else cancelReply() }
        findViewById<ImageButton>(R.id.selClose).setOnClickListener { clearSel() }
        selCopy.setOnClickListener { copySel() }
        selPin.setOnClickListener { pinSel() }
        selEdit.setOnClickListener { editSel() }
        selDelete.setOnClickListener { deleteSel() }
        mini = MiniPlayerBar(this, findViewById(R.id.topBox))
        pinText = findViewById(R.id.pinText)
        findViewById<ImageButton>(R.id.pinClose).setOnClickListener {
            if (canPin()) {
                chat.messages.forEach { it.pinned = false }
                Repo.log(chat, Repo.viewerName(chat) + " unpinned a message")
                refresh()
            }
        }
        pinBar.setOnClickListener {
            val idx = chat.messages.indexOfLast { it.pinned }
            if (idx >= 0) list.scrollToPosition(idx)
        }
        sendBtn = findViewById(R.id.send)
        sendBtn.setOnClickListener {
            if (editingId != -1) { saveEdit(); return@setOnClickListener }
            if (recorder != null) { stopRecording(true); return@setOnClickListener }
            if (input.text.isNullOrBlank()) micTapped() else sendText()
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                updateSendIcon()
                if (!s.isNullOrEmpty() && editingId == -1) Cloud.act(chat, Act.TYPING)
            }
        })
        updateSendIcon()
        findViewById<ImageButton>(R.id.attach).setOnClickListener { attachSheet() }
        emojiBtn = findViewById(R.id.emoji)
        emojiPanel = findViewById(R.id.emojiPanel)
        emojiBtn.setOnClickListener { togglePanel() }
        input.setOnClickListener { if (panelOpen) hidePanel() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (editingId != -1) cancelEdit()
                else if (replyId != 0) cancelReply()
                else if (selected.isNotEmpty()) clearSel()
                else if (panelOpen) hidePanel()
                else { isEnabled = false; onBackPressedDispatcher.onBackPressed() }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        Themes.check(this)
        val p = Repo.profile
        findViewById<TextView>(R.id.pinTitle).text = tr("Pinned message")
        findViewById<View>(R.id.chatRoot).background = Repo.bgDrawable(this)
        list.itemAnimator = if (p.animations) DefaultItemAnimator() else null
        Player.addListener(playerListener)
        mini.onResume()
        Presence.addListener(presenceListener)
        Cloud.openChat = chat.id
        Notifier.cancel(this, chat.id)
        Cloud.addListener(cloudListener)
        lastCount = chat.messages.size
        Cloud.markRead(chat)
        refresh()
    }
    override fun onPause() {
        Repo.save()
        Player.removeListener(playerListener)
        mini.onPause()
        Presence.removeListener(presenceListener)
        Cloud.openChat = -1
        Cloud.removeListener(cloudListener)
        super.onPause()
    }

    override fun onStop() {
        UndoBar.flush()
        if (recorder != null) stopRecording(false)
        super.onStop()
    }

    private fun toast(s: String) = snack(this, s)

    private fun updateSendIcon() {
        val empty = input.text.isNullOrBlank()
        sendBtn.setImageResource(if (editingId != -1) R.drawable.ic_check else if (empty) R.drawable.ic_mic else R.drawable.ic_send)
        sendBtn.imageTintList = ColorStateList.valueOf(if (recorder != null) 0xFFE53935.toInt() else col(R.color.accent))
    }

    private fun micTapped() {
        if (!ensure("media") || !slowOk()) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRecording()
        else askMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    @Suppress("DEPRECATION")
    private fun legacyRecorder() = MediaRecorder()

    private fun startRecording() {
        val f = newMediaFile("m4a")
        val r: MediaRecorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else legacyRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64000)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
        } catch (e: Exception) {
            try { r.release() } catch (e2: Exception) { }
            f.delete()
            toast(tr("Could not start recording"))
            return
        }
        recorder = r
        recFile = f
        recStart = SystemClock.elapsedRealtime()
        Cloud.act(chat, Act.VOICE)
        recAmps.clear()
        ampHandler.postDelayed(ampTick, 100)
        input.hint = tr("Recording... tap to send")
        updateSendIcon()
    }

    private fun stopRecording(send: Boolean) {
        val r = recorder ?: return
        recorder = null
        ampHandler.removeCallbacks(ampTick)
        val f = recFile
        val ms = SystemClock.elapsedRealtime() - recStart
        var ok = true
        try { r.stop() } catch (e: RuntimeException) { ok = false }
        try { r.release() } catch (e: Exception) { }
        updateBottom()
        updateSendIcon()
        if (!ok || !send || f == null || ms < 700) { f?.delete(); if (send && ok) toast(tr("Hold on a bit longer")); return }
        val sec = (ms / 1000).toInt()
        val vm = newMsg(String.format("%d:%02d", sec / 60, sec % 60), MsgKind.VOICE, f.absolutePath)
        vm.extra = ampBars()
        post(vm)
    }

    private fun newMediaFile(ext: String): File {
        val dir = Repo.mediaDir ?: File(filesDir, "media")
        dir.mkdirs()
        return File(dir, "f_" + System.currentTimeMillis() + "_" + (fileCounter++) + "." + ext)
    }

    private fun displayName(uri: Uri): String {
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) return c.getString(0) ?: "file"
            }
        } catch (e: Exception) { }
        return "file"
    }

    private fun copyLimited(uri: Uri, f: File, max: Long): Boolean {
        val src = contentResolver.openInputStream(uri) ?: return false
        src.use { i ->
            f.outputStream().use { o ->
                val buf = ByteArray(16384)
                var total = 0L
                while (true) {
                    val n = i.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > max) return false
                    o.write(buf, 0, n)
                }
            }
        }
        return true
    }

    private fun sendPicked(uri: Uri, kind: MsgKind) {
        if (!ensure("media") || !slowOk()) return
        val name = displayName(uri)
        val ext = if (kind == MsgKind.IMAGE) "jpg"
        else name.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }.take(8)
            .ifEmpty { if (kind == MsgKind.VIDEO) "mp4" else "bin" }
        val caption = if (kind == MsgKind.IMAGE) input.text.toString().trim() else if (kind == MsgKind.VIDEO) "" else name
        val max = when (kind) {
            MsgKind.IMAGE -> 25L * 1024 * 1024
            MsgKind.VIDEO -> 100L * 1024 * 1024
            else -> 50L * 1024 * 1024
        }
        val f = newMediaFile(ext)
        Thread {
            try {
                val ok = copyLimited(uri, f, max)
                val label = if (ok && kind == MsgKind.VIDEO) Thumbs.durationText(f.absolutePath) else caption
                runOnUiThread {
                    if (isFinishing || !ok) {
                        f.delete()
                        if (!ok && !isFinishing) toast(tr("File is too large (limit ") + (max / 1024 / 1024) + tr(" MB)"))
                        return@runOnUiThread
                    }
                    if (kind == MsgKind.IMAGE) input.setText("")
                    post(newMsg(label, kind, f.absolutePath))
                }
            } catch (e: Exception) {
                f.delete()
                runOnUiThread { toast(tr("Could not load the file")) }
            }
        }.start()
    }

    /** Choose why you complain; the server counts reports and warns or pauses the sender. */
    private fun reportSheet(m: Message) {
        val who = m.sender ?: "?"
        Sheet.show(this, tr("Report") + ": " + who, listOf(
            Sheet.Item(tr("Spam"), R.drawable.ic_campaign, false) { Cloud.report(chat, m, null, who, "spam") },
            Sheet.Item(tr("Scam"), R.drawable.ic_block, false) { Cloud.report(chat, m, null, who, "scam") },
            Sheet.Item(tr("Abuse"), R.drawable.ic_block, false) { Cloud.report(chat, m, null, who, "abuse") }
        ))
    }

    private fun canPin() = Repo.can(chat, AdminRight.PIN) || (chat.type == ChatType.GROUP && chat.perms.pin)

    private fun ensure(what: String): Boolean {
        if (Repo.allowed(chat, what)) return true
        snack(this, tr(when (what) {
            "media" -> "Sending media is not allowed here"
            "sticker" -> "Sending stickers is not allowed here"
            else -> "Sending messages is not allowed here"
        }))
        return false
    }

    /** Header line: members / online, or "typing..." with animated dots while someone does something. */
    private fun updateSub() {
        val sub = Presence.text(chat) ?: tr(chat.subtitle)
        headSub.text = sub
        headSub.visibility = if (sub.isEmpty()) View.GONE else View.VISIBLE
    }

    private val presenceListener: () -> Unit = { updateSub() }

    private var lastCount = 0
    private val cloudListener: () -> Unit = {
        if (Repo.chats.contains(chat)) {
            val n = chat.messages.size
            adapter.notifyDataSetChanged()
            if (n > lastCount) list.scrollToPosition(n - 1)
            lastCount = n
            updateSub()
            Cloud.markRead(chat)
        }
    }

    private fun refresh() {
        headTitle.text = if (chat.ownerUid == Bot.ID)
            android.text.SpannableStringBuilder(chatTitle(chat)).append(" ").icon(this, R.drawable.ic_verified, android.graphics.Color.WHITE, 18)
        else chatTitle(chat)
        updateSub()
        bindAvatar(headAvatar, headAvatarIcon, chat)
        findViewById<View>(R.id.headDot).visibility = if (chat.type == ChatType.PRIVATE && chat.members.firstOrNull()?.isOnline() == true) View.VISIBLE else View.GONE
        adapter.notifyDataSetChanged()
        val pinned = chat.messages.lastOrNull { it.pinned }
        pinBar.visibility = if (pinned != null) View.VISIBLE else View.GONE
        pinText.text = if (pinned != null) previewOf(this, pinned, chat) else ""
        updateBottom()
        invalidateOptionsMenu()
    }

    private fun updateBottom() {
        val staff = Repo.role(chat) != Role.MEMBER
        bar.setOnClickListener(null)
        when (chat.type) {
            ChatType.CHANNEL -> {
                composer.visibility = if (staff) View.VISIBLE else View.GONE
                bar.visibility = if (staff) View.GONE else View.VISIBLE
                bar.text = if (chat.notifications) tr("MUTE") else tr("UNMUTE")
                bar.setOnClickListener { chat.notifications = !chat.notifications; updateBottom() }
                input.hint = tr("Broadcast")
            }
            ChatType.BOT -> {
                composer.visibility = View.GONE
                bar.visibility = View.VISIBLE
                bar.text = tr("This chat only sends you notifications")
            }
            ChatType.GROUP -> {
                val ok = staff || chat.perms.sendMessages
                composer.visibility = if (ok) View.VISIBLE else View.GONE
                bar.visibility = if (ok) View.GONE else View.VISIBLE
                bar.text = tr("Sending messages is restricted by admins")
                input.hint = tr("Message")
            }
            else -> {
                val blocked = chat.type == ChatType.PRIVATE && chat.blocked
                composer.visibility = if (blocked) View.GONE else View.VISIBLE
                bar.visibility = if (blocked) View.VISIBLE else View.GONE
                bar.text = tr("UNBLOCK")
                if (blocked) bar.setOnClickListener { chat.blocked = false; Repo.save(); updateBottom() }
                input.hint = tr("Message")
            }
        }
    }

    /** Slow mode applies to members only. */
    private fun slowOk(): Boolean {
        if (chat.type == ChatType.GROUP && Repo.role(chat) == Role.MEMBER && chat.perms.slowSeconds > 0) {
            val wait = chat.perms.slowSeconds * 1000L - (SystemClock.elapsedRealtime() - lastSent)
            if (wait > 0) {
                snack(this, tr("Slow mode: wait ") + (wait / 1000 + 1) + tr(" s"))
                return false
            }
        }
        return true
    }

    private fun post(m: Message) {
        if (!SpamGuard.allow(this, chat, m)) return
        lastSent = SystemClock.elapsedRealtime()
        add(m)
        if (replyId != 0) cancelReply()
        Cloud.send(chat, m)
    }

    private fun newMsg(text: String, kind: MsgKind = MsgKind.TEXT, path: String? = null) =
        Message(Repo.nextMsg(), text, true, Repo.viewerName(chat), Repo.now(),
            views = chat.members.size, kind = kind, path = path).also { it.replyTo = replyId }

    private fun sendText() {
        val t = input.text.toString().trim()
        if (t.isEmpty() || !ensure("text") || !slowOk()) return
        input.setText("")
        post(newMsg(t))
    }

    private fun inputMethod() =
        getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager

    private fun togglePanel() {
        if (panelOpen) {
            hidePanel()
            input.requestFocus()
            inputMethod().showSoftInput(input, 0)
        } else {
            inputMethod().hideSoftInputFromWindow(input.windowToken, 0)
            showPanel()
        }
    }

    private fun showPanel() {
        panelOpen = true
        emojiPanel.visibility = View.VISIBLE
        emojiBtn.setImageResource(R.drawable.ic_keyboard)
        buildPanel()
    }

    private fun hidePanel() {
        panelOpen = false
        emojiPanel.visibility = View.GONE
        emojiBtn.setImageResource(R.drawable.ic_emoji)
    }

    private fun buildPanel() {
        emojiPanel.removeAllViews()
        val tabs = LinearLayout(this)
        tabs.orientation = LinearLayout.HORIZONTAL
        tabs.gravity = Gravity.CENTER_VERTICAL
        listOf(tr("Emoji"), tr("Stickers"), "GIF").forEachIndexed { i, label ->
            val t = tv(label, 14f, if (i == panelTab) col(R.color.accent) else col(R.color.text2), i == panelTab)
            t.setPadding(dp(16), dp(12), dp(16), dp(12))
            t.setOnClickListener { panelTab = i; buildPanel() }
            tabs.addView(t)
        }
        tabs.addView(android.view.View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val back = ImageButton(this)
        back.setImageResource(R.drawable.ic_backspace)
        back.background = null
        back.setOnClickListener {
            input.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DEL))
            input.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_DEL))
        }
        tabs.addView(back, LinearLayout.LayoutParams(dp(48), dp(44)))
        emojiPanel.addView(tabs, LinearLayout.LayoutParams(MATCH, WRAP))
        if (panelTab == 0) { buildEmojiTab(); return }
        if (panelTab == 2) { buildGifTab(); return }
        buildStickerTab()
    }

    // ---- GIF tab (GIPHY) ----
    private fun gifStatusText(): String = when {
        gifError == "limit" -> tr("Too many requests to GIPHY. Try again later.")
        gifError != null -> tr("Can't load GIFs. Tap to retry.")
        !gifLoading && gifItems.isEmpty() -> tr("No GIFs found")
        else -> ""
    }

    private fun refreshGifStatus() {
        val t = gifStatus ?: return
        val s = gifStatusText()
        t.text = s
        t.visibility = if (s.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun resetGifs() {
        gifItems.clear()
        gifOffset = 0
        gifEnd = false
        gifError = null
        gifLoading = false
        gifGen++
        buildPanel()
    }

    private fun loadMoreGifs() {
        if (gifLoading || gifEnd) return
        gifLoading = true
        gifError = null
        val gen = gifGen
        val cb: (Giphy.Result) -> Unit = { r ->
            if (gen == gifGen) {
                gifLoading = false
                if (r.error != null) gifError = r.error
                else {
                    if (r.items.isEmpty()) gifEnd = true
                    val start = gifItems.size
                    gifItems.addAll(r.items)
                    gifOffset += r.items.size
                    gifAdapter?.notifyItemRangeInserted(start, r.items.size)
                }
                refreshGifStatus()
            }
        }
        if (gifQuery.isEmpty()) Giphy.trending(this, gifOffset, cb) else Giphy.search(this, gifQuery, gifOffset, cb)
    }

    private fun sendGif(item: GifItem) {
        if (!ensure("sticker") || !slowOk()) return
        Giphy.fire(this, item.onClick)
        GifLoader.fetchToMedia(item.sendUrl) { f ->
            if (f == null) { toast(tr("Could not load the file")); return@fetchToMedia }
            if (isFinishing) { f.delete(); return@fetchToMedia }
            post(newMsg("", MsgKind.GIF, f.absolutePath))
            Giphy.fire(this, item.onSent)
        }
    }

    private fun buildGifTab() {
        val search = EditText(this)
        search.hint = tr("Search GIPHY")
        search.setText(gifQuery)
        search.isSingleLine = true
        search.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        search.textSize = 15f
        search.setTextColor(col(R.color.text))
        search.setHintTextColor(col(R.color.text2))
        search.setBackgroundResource(R.drawable.input_bg)
        search.setPadding(dp(14), 0, dp(14), 0)
        search.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                gifQuery = v.text.toString().trim()
                inputMethod().hideSoftInputFromWindow(v.windowToken, 0)
                resetGifs()
                true
            } else false
        }
        emojiPanel.addView(search, LinearLayout.LayoutParams(MATCH, dp(40)).apply { setMargins(dp(10), dp(6), dp(10), dp(4)) })

        if (gifCats.isEmpty()) {
            Giphy.categories { list ->
                if (list.isNotEmpty()) {
                    gifCats = list
                    if (panelOpen && panelTab == 2) buildPanel()
                }
            }
        }
        val chips = LinearLayout(this)
        chips.orientation = LinearLayout.HORIZONTAL
        (listOf("") + gifCats).forEach { name ->
            val sel = name == gifQuery
            val t = tv(if (name.isEmpty()) tr("Trending") else name, 13f, if (sel) col(R.color.accent) else col(R.color.text2), sel)
            t.setPadding(dp(12), dp(6), dp(12), dp(6))
            t.setOnClickListener { gifQuery = name; resetGifs() }
            chips.addView(t)
        }
        val scroller = android.widget.HorizontalScrollView(this)
        scroller.isHorizontalScrollBarEnabled = false
        scroller.addView(chips)
        emojiPanel.addView(scroller, LinearLayout.LayoutParams(MATCH, WRAP))

        val status = tv("", 14f, col(R.color.text2))
        status.gravity = Gravity.CENTER
        status.setPadding(dp(16), dp(8), dp(16), dp(8))
        status.setOnClickListener { if (gifError != null && gifError != "limit") { gifError = null; loadMoreGifs(); refreshGifStatus() } }
        gifStatus = status
        emojiPanel.addView(status, LinearLayout.LayoutParams(MATCH, WRAP))

        val rv = RecyclerView(this)
        val lm = androidx.recyclerview.widget.GridLayoutManager(this, 3)
        rv.layoutManager = lm
        val ad = GifGridAdapter(gifItems) { item -> sendGif(item) }
        gifAdapter = ad
        rv.adapter = ad
        rv.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(r: RecyclerView, dx: Int, dy: Int) {
                if (lm.findLastVisibleItemPosition() >= gifItems.size - 6) loadMoreGifs()
            }
        })
        emojiPanel.addView(rv, LinearLayout.LayoutParams(MATCH, 0, 1f))
        val credit = tv("Powered by GIPHY", 11f, col(R.color.text2))
        credit.gravity = Gravity.END
        credit.setPadding(dp(12), dp(2), dp(12), dp(4))
        emojiPanel.addView(credit, LinearLayout.LayoutParams(MATCH, WRAP))
        if (gifItems.isEmpty()) loadMoreGifs()
        refreshGifStatus()
    }

    /** Your own stickers: pack tabs on top, the stickers of the chosen pack below. */
    private fun buildStickerTab() {
        val packs = Repo.packs
        if (packs.isEmpty()) {
            val box = LinearLayout(this)
            box.orientation = LinearLayout.VERTICAL
            box.gravity = Gravity.CENTER
            box.addView(tv(tr("No stickers yet"), 16f, col(R.color.text), true))
            val hint = tv(tr("Make your own from any photo."), 13f, col(R.color.text2))
            hint.gravity = Gravity.CENTER
            hint.setPadding(dp(24), dp(6), dp(24), dp(10))
            box.addView(hint)
            val btn = tv(tr("CREATE STICKER"), 14f, col(R.color.accent), true)
            btn.setPadding(dp(16), dp(12), dp(16), dp(12))
            btn.setOnClickListener { startActivity(Intent(this, StickerCreateActivity::class.java)) }
            box.addView(btn)
            emojiPanel.addView(box, LinearLayout.LayoutParams(MATCH, 0, 1f))
            return
        }
        if (stickerPack >= packs.size) stickerPack = 0
        val tabs = LinearLayout(this)
        tabs.orientation = LinearLayout.HORIZONTAL
        tabs.gravity = Gravity.CENTER_VERTICAL
        packs.forEachIndexed { i, p ->
            val iv = android.widget.ImageView(this)
            val bmp = p.items.firstOrNull()?.let { Pics.load(it, 96) }
            if (bmp != null) iv.setImageBitmap(bmp) else iv.setImageResource(R.drawable.ic_emoji)
            iv.setPadding(dp(6), dp(6), dp(6), dp(6))
            iv.alpha = if (i == stickerPack) 1f else 0.45f
            iv.setOnClickListener { stickerPack = i; buildPanel() }
            tabs.addView(iv, LinearLayout.LayoutParams(dp(44), dp(44)))
        }
        val plus = tv("+", 24f, col(R.color.accent), true)
        plus.gravity = Gravity.CENTER
        plus.setOnClickListener { startActivity(Intent(this, StickersActivity::class.java)) }
        tabs.addView(plus, LinearLayout.LayoutParams(dp(44), dp(44)))
        val scroller = android.widget.HorizontalScrollView(this)
        scroller.isHorizontalScrollBarEnabled = false
        scroller.addView(tabs)
        emojiPanel.addView(scroller, LinearLayout.LayoutParams(MATCH, WRAP))
        val pack = packs[stickerPack]
        val rv = RecyclerView(this)
        rv.layoutManager = androidx.recyclerview.widget.GridLayoutManager(this, 4)
        rv.adapter = StickerGridAdapter(pack.items, { path ->
            if (ensure("sticker") && slowOk()) {
                val cp = Stickers.copyOf(path)
                if (cp != null) post(newMsg("", MsgKind.STICKER_IMG, cp))
            }
        }, { path ->
            pickList(pack.name, listOf(tr("Share pack"), tr("Delete sticker"))) { i ->
                if (i == 0) Stickers.sharePack(this, pack)
                else {
                    pack.items.remove(path)
                    Repo.deleteMedia(path)
                    Repo.save()
                    buildPanel()
                }
            }
        })
        emojiPanel.addView(rv, LinearLayout.LayoutParams(MATCH, 0, 1f))
    }

    /** Emoji picker with categories: icons on top jump to a section, tapping an emoji inserts it. */
    private fun buildEmojiTab() {
        val cats = EmojiData.categories(this)
        val rec = EmojiData.recent(this)
        val sections = mutableListOf<Triple<String, String, List<String>>>()
        if (rec.isNotEmpty()) sections.add(Triple("Recent", "\uD83D\uDD52", rec))
        cats.forEach { sections.add(Triple(it.name, it.icon, it.items)) }
        val rows = mutableListOf<Pair<Boolean, String>>()
        val headerPos = mutableListOf<Int>()
        sections.forEach { s ->
            headerPos.add(rows.size)
            rows.add(true to tr(s.first))
            s.third.forEach { rows.add(false to it) }
        }
        val rv = RecyclerView(this)
        val lm = androidx.recyclerview.widget.GridLayoutManager(this, 8)
        lm.spanSizeLookup = object : androidx.recyclerview.widget.GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int = if (rows[position].first) 8 else 1
        }
        rv.layoutManager = lm
        rv.adapter = EmojiRowsAdapter(rows) { e ->
            insertEmoji(e)
            EmojiData.addRecent(this, e)
        }
        val icons = LinearLayout(this)
        icons.orientation = LinearLayout.HORIZONTAL
        sections.forEachIndexed { i, s ->
            val t = TextView(this)
            t.text = s.second
            t.textSize = 22f
            t.gravity = Gravity.CENTER
            t.setPadding(dp(10), dp(6), dp(10), dp(6))
            EmojiFont.apply(t, true)
            t.setOnClickListener { lm.scrollToPositionWithOffset(headerPos[i], 0) }
            icons.addView(t)
        }
        val scroller = android.widget.HorizontalScrollView(this)
        scroller.isHorizontalScrollBarEnabled = false
        scroller.addView(icons)
        emojiPanel.addView(scroller, LinearLayout.LayoutParams(MATCH, WRAP))
        emojiPanel.addView(rv, LinearLayout.LayoutParams(MATCH, 0, 1f))
    }

    private fun insertEmoji(e: String) {
        val at = input.selectionStart.coerceAtLeast(0)
        input.text.insert(at, e)
    }

    /** Bottom sheet with the attachment types, like Telegram's paperclip. */
    private fun attachSheet() {
        if (!ensure("media")) return
        val d = android.app.Dialog(this)
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.HORIZONTAL
        box.gravity = Gravity.CENTER
        box.setPadding(dp(8), dp(20), dp(8), dp(24))
        val bg = android.graphics.drawable.GradientDrawable()
        bg.setColor(col(R.color.bg))
        val r = dp(16).toFloat()
        bg.cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        box.background = bg
        fun item(color: Int, icon: Int, label: String, action: () -> Unit) {
            val cell = LinearLayout(this)
            cell.orientation = LinearLayout.VERTICAL
            cell.gravity = Gravity.CENTER_HORIZONTAL
            val circle = android.widget.FrameLayout(this)
            val cd = android.graphics.drawable.GradientDrawable()
            cd.shape = android.graphics.drawable.GradientDrawable.OVAL
            cd.setColor(color)
            circle.background = cd
            val iv = android.widget.ImageView(this)
            iv.setImageResource(icon)
            iv.setColorFilter(0xFFFFFFFF.toInt())
            circle.addView(iv, android.widget.FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
            cell.addView(circle, LinearLayout.LayoutParams(dp(56), dp(56)))
            val t = tv(label, 12f, col(R.color.text))
            t.setPadding(0, dp(6), 0, 0)
            cell.addView(t)
            cell.setOnClickListener { d.dismiss(); action() }
            box.addView(cell, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        item(0xFF5B9DF0.toInt(), R.drawable.ic_image, tr("Gallery")) { pickImage.launch("image/*") }
        item(0xFF9B6BDF.toInt(), R.drawable.ic_video, tr("Video") + " (beta)") { pickVideo.launch("video/*") }
        item(0xFF3FB6A8.toInt(), R.drawable.ic_file, tr("File")) { pickFile.launch("*/*") }
        item(0xFFE8605A.toInt(), R.drawable.ic_headset, tr("Audio")) { pickAudio.launch("audio/*") }
        d.setContentView(box)
        d.window?.let { w ->
            w.setLayout(MATCH, WRAP)
            w.setGravity(Gravity.BOTTOM)
            w.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0))
        }
        d.show()
    }

    private fun add(m: Message) {
        chat.messages.add(m)
        adapter.notifyItemInserted(chat.messages.size - 1)
        list.scrollToPosition(chat.messages.size - 1)
        Repo.save()
    }

    private fun scrollToMessage(id: Int) {
        val idx = chat.messages.indexOfFirst { it.id == id }
        if (idx < 0) { toast(tr("Deleted message")); return }
        (list.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(idx, dp(80))
    }

    private fun startReply(m: Message) {
        if (editingId != -1) cancelEdit()
        replyId = m.id
        val who = if (m.outgoing) Repo.viewerName(chat) else (m.sender ?: chatTitle(chat))
        findViewById<TextView>(R.id.editTitle).text = tr("Reply to") + " " + who
        editPreview.text = previewOf(this, m, null)
        editIcon.setImageResource(R.drawable.ic_reply)
        editBar.visibility = View.VISIBLE
        input.requestFocus()
        inputMethod().showSoftInput(input, 0)
    }

    private fun cancelReply() {
        replyId = 0
        if (editingId == -1) editBar.visibility = View.GONE
    }

    /** Telegram-style context menu next to the message: reactions on top, actions below. */
    private fun messagePopup(m: Message, anchor: View) {
        if (m.service) return
        val popup = android.widget.PopupWindow(this)
        popup.isFocusable = true
        popup.isOutsideTouchable = true
        popup.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0))
        popup.width = WRAP
        popup.height = WRAP
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        fun card(): LinearLayout {
            val c = LinearLayout(this)
            c.orientation = LinearLayout.VERTICAL
            val bg = android.graphics.drawable.GradientDrawable()
            bg.setColor(col(R.color.bg))
            bg.cornerRadius = dp(16).toFloat()
            c.background = bg
            c.elevation = dp(8).toFloat()
            return c
        }
        val rx = card()
        rx.orientation = LinearLayout.HORIZONTAL
        rx.setPadding(dp(6), dp(4), dp(6), dp(4))
        listOf("\uD83D\uDC4D", "\u2764\uFE0F", "\uD83D\uDE02", "\uD83D\uDE2E", "\uD83D\uDE22", "\uD83D\uDD25").forEach { e ->
            val t = TextView(this)
            t.text = e
            t.textSize = 26f
            t.setPadding(dp(8), dp(4), dp(8), dp(4))
            EmojiFont.apply(t, true)
            t.setOnClickListener {
                m.reaction = if (m.reaction == e) null else e
                Repo.save()
                Cloud.updateMessage(chat, m)
                adapter.notifyDataSetChanged()
                popup.dismiss()
            }
            rx.addView(t)
        }
        root.addView(rx, LinearLayout.LayoutParams(WRAP, WRAP))
        val menu = card()
        menu.setPadding(0, dp(6), 0, dp(6))
        fun item(label: String, icon: Int, danger: Boolean = false, action: () -> Unit) {
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER_VERTICAL
            r.minimumHeight = dp(48)
            r.setPadding(dp(16), 0, dp(28), 0)
            val iv = android.widget.ImageView(this)
            iv.setImageResource(icon)
            iv.imageTintList = android.content.res.ColorStateList.valueOf(if (danger) col(R.color.danger) else col(R.color.text2))
            r.addView(iv, LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(20) })
            r.addView(tv(label, 16f, if (danger) col(R.color.danger) else col(R.color.text)))
            r.setOnClickListener { popup.dismiss(); action() }
            menu.addView(r, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        item(tr("Reply"), R.drawable.ic_reply) { startReply(m) }
        if (m.kind == MsgKind.TEXT) item(tr("Copy"), R.drawable.ic_copy) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("msg", m.text))
            toast(tr("Copied"))
        }
        item(tr("Forward"), R.drawable.ic_forward) { Stickers.forward(this, chat, listOf(m)) { } }
        if (!m.outgoing && m.senderUid != null && chat.cloudId != null) item(tr("Report"), R.drawable.ic_campaign) { reportSheet(m) }
        if (canPin()) item(if (m.pinned) tr("Unpin") else tr("Pin"), R.drawable.ic_pin) {
            val was = m.pinned
            chat.messages.filter { it.pinned && it !== m }.forEach { it.pinned = false; Cloud.updateMessage(chat, it) }
            m.pinned = !was
            Cloud.updateMessage(chat, m)
            Repo.log(chat, Repo.viewerName(chat) + (if (was) " unpinned" else " pinned") + " a message")
            refresh()
        }
        if (m.outgoing && (m.kind == MsgKind.TEXT || m.kind == MsgKind.IMAGE)) item(tr("Edit"), R.drawable.ic_edit) {
            selected.clear(); selected.add(m.id); editSel()
        }
        if (m.outgoing || Repo.can(chat, AdminRight.DELETE)) item(tr("Delete"), R.drawable.ic_delete, true) {
            selected.clear(); selected.add(m.id); deleteSel()
        }
        item(tr("Select"), R.drawable.ic_check_circle) { toggleSel(m) }
        root.addView(menu, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(8) })

        root.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val w = root.measuredWidth
        val h = root.measuredHeight
        val loc = IntArray(2)
        anchor.getLocationOnScreen(loc)
        val dm = resources.displayMetrics
        var y = loc[1] + anchor.height + dp(6)
        if (y + h > dm.heightPixels - dp(16)) y = loc[1] - h - dp(6)
        if (y < dp(24)) y = Math.max(dp(24), (dm.heightPixels - h) / 2)
        val mine = m.outgoing && chat.type != ChatType.CHANNEL
        var x = if (mine) loc[0] + anchor.width - w else loc[0]
        x = x.coerceIn(dp(8), Math.max(dp(8), dm.widthPixels - w - dp(8)))
        popup.contentView = root
        popup.showAtLocation(window.decorView, Gravity.NO_GRAVITY, x, y)
        root.alpha = 0f
        root.scaleX = 0.85f
        root.scaleY = 0.85f
        root.pivotX = if (mine) w.toFloat() else 0f
        root.pivotY = 0f
        root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(140).start()
    }

    // ---- selection mode (long press), like Telegram ----
    private fun toggleSel(m: Message) {
        if (!selected.add(m.id)) selected.remove(m.id)
        updateSel()
    }

    private fun clearSel() { selected.clear(); updateSel() }

    private fun selMsgs(): List<Message> = chat.messages.filter { it.id in selected }

    private fun updateSel() {
        val ms = selMsgs()
        selBar.visibility = if (selected.isEmpty()) View.GONE else View.VISIBLE
        selCount.text = selected.size.toString()
        val one = ms.size == 1
        selCopy.visibility = if (ms.any { it.kind == MsgKind.TEXT }) View.VISIBLE else View.GONE
        selPin.visibility = if (one && canPin()) View.VISIBLE else View.GONE
        selEdit.visibility = if (one && ms[0].outgoing && (ms[0].kind == MsgKind.TEXT || ms[0].kind == MsgKind.IMAGE)) View.VISIBLE else View.GONE
        selForward.visibility = if (ms.any { !it.service }) View.VISIBLE else View.GONE
        selDelete.visibility = if (ms.isNotEmpty() && ms.all { it.outgoing || Repo.can(chat, AdminRight.DELETE) }) View.VISIBLE else View.GONE
        adapter.notifyDataSetChanged()
    }

    private fun copySel() {
        val text = selMsgs().filter { it.kind == MsgKind.TEXT }.joinToString("\n") { it.text }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("msg", text))
        toast(tr("Copied"))
        clearSel()
    }

    private fun pinSel() {
        val m = selMsgs().firstOrNull() ?: return
        val was = m.pinned
        chat.messages.filter { it.pinned && it !== m }.forEach { it.pinned = false; Cloud.updateMessage(chat, it) }
        m.pinned = !was
        Cloud.updateMessage(chat, m)
        Repo.log(chat, Repo.viewerName(chat) + (if (was) " unpinned" else " pinned") + " a message")
        clearSel()
        refresh()
    }

    /** Telegram-style editing: the text goes into the message field, a bar shows what is edited, the button becomes a check. */
    private fun editSel() {
        val m = selMsgs().firstOrNull() ?: return
        clearSel()
        replyId = 0
        editingId = m.id
        findViewById<TextView>(R.id.editTitle).text = tr("Edit message")
        editIcon.setImageResource(R.drawable.ic_edit)
        editPreview.text = if (m.text.isBlank()) previewOf(this, m, chat) else m.text
        editBar.visibility = View.VISIBLE
        if (panelOpen) hidePanel()
        input.setText(m.text)
        input.setSelection(input.text.length)
        input.requestFocus()
        inputMethod().showSoftInput(input, 0)
        updateSendIcon()
    }

    private fun cancelEdit() {
        editingId = -1
        editBar.visibility = View.GONE
        input.setText("")
        updateSendIcon()
    }

    private fun saveEdit() {
        val m = chat.messages.firstOrNull { it.id == editingId }
        val t = input.text.toString().trim()
        if (m == null) { cancelEdit(); return }
        if (t.isEmpty() && m.kind != MsgKind.IMAGE) { toast(tr("Message can't be empty")); return }
        if (t != m.text) { m.text = t; m.edited = true; Cloud.updateMessage(chat, m) }
        cancelEdit()
        refresh()
        Repo.save()
    }

    /** Deletes right away and offers UNDO for a few seconds, instead of asking in a window. */
    private fun deleteSel() {
        val items = chat.messages.withIndex().filter { it.value.id in selected }.map { Pair(it.index, it.value) }
        if (items.isEmpty()) return
        items.asReversed().forEach { chat.messages.removeAt(it.first) }
        selected.clear()
        updateSel()
        refresh()
        val label = if (items.size == 1) tr("Message deleted") else tr("Messages deleted")
        UndoBar.show(this, label, 84, {
            items.forEach { chat.messages.add(it.first.coerceAtMost(chat.messages.size), it.second) }
            refresh()
        }, {
            items.forEach { (_, m) ->
                Cloud.deleteMessage(chat, m)
                Repo.dropMedia(m)
                if (!m.outgoing) Repo.log(chat, Repo.viewerName(chat) + " deleted a message")
            }
            Repo.save()
        })
    }

    private fun openInfo() {
        if (chat.type == ChatType.PRIVATE) {
            val u = chat.members.firstOrNull() ?: return
            startActivity(Intent(this, UserActivity::class.java).putExtra("uid", u.id))
        } else {
            startActivity(Intent(this, InfoActivity::class.java).putExtra("id", chat.id))
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.chat, menu) // the three-dot menu stays in the chat header
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.findItem(R.id.action_clear)?.title = tr("Clear history")
        menu.findItem(R.id.action_mute)?.title = tr("Mute / Unmute")
        menu.findItem(R.id.action_info)?.isVisible = chat.type != ChatType.BOT && chat.type != ChatType.SAVED
        menu.findItem(R.id.action_info)?.title = when (chat.type) {
            ChatType.CHANNEL -> tr("Channel info")
            ChatType.GROUP -> tr("Group info")
            else -> tr("Profile")
        }
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_info -> openInfo()
            R.id.action_clear -> {
                val isGroupLike = chat.type == ChatType.GROUP || chat.type == ChatType.CHANNEL
                if (isGroupLike && !Repo.can(chat, AdminRight.DELETE)) {
                    snack(this, tr("Only admins can clear the history"))
                    return true
                }
                chat.messages.forEach { m -> Repo.dropMedia(m) }
                chat.messages.clear()
                refresh()
            }
            R.id.action_mute -> {
                chat.notifications = !chat.notifications
                snack(this, if (chat.notifications) tr("Unmuted") else tr("Muted"))
            }
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    override fun onDestroy() { handler.removeCallbacksAndMessages(null); super.onDestroy() }
}

