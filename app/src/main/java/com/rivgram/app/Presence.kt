package com.rivgram.app

import android.os.Handler
import android.os.Looper

/** What people in a chat are doing right now: typing, sending a photo, a video, music, a file, a voice message. */
enum class Act { TYPING, PHOTO, VIDEO, AUDIO, FILE, VOICE }

object Presence {
    class State(val who: String, val act: Act, var until: Long)

    private val map = HashMap<Int, MutableList<State>>()
    private val listeners = LinkedHashSet<() -> Unit>()
    private val handler = Handler(Looper.getMainLooper())
    private var ticking = false
    private val ticker = object : Runnable {
        override fun run() {
            prune()
            fire()
            if (map.values.any { it.isNotEmpty() }) handler.postDelayed(this, 450) else ticking = false
        }
    }

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
    private fun fire() { listeners.toList().forEach { it() } }

    private fun prune() {
        val now = System.currentTimeMillis()
        map.values.forEach { l -> l.removeAll { it.until < now } }
    }

    /** Called when the server (later) says that someone started an action; also used by the beta test. */
    fun set(chatId: Int, who: String, act: Act, ms: Long = 5000L) {
        val l = map.getOrPut(chatId) { mutableListOf() }
        l.removeAll { it.who == who }
        l.add(State(who, act, System.currentTimeMillis() + ms))
        if (!ticking) { ticking = true; handler.post(ticker) } else fire()
    }

    fun clear(chatId: Int, who: String? = null) {
        map[chatId]?.removeAll { who == null || it.who == who }
        fire()
    }

    fun active(chatId: Int): List<State> {
        prune()
        return map[chatId]?.toList() ?: emptyList()
    }

    /** private / single / plural wording keys of an action. */
    fun keys(a: Act): Triple<String, String, String> = when (a) {
        Act.TYPING -> Triple("typing", "is typing", "are typing")
        Act.PHOTO -> Triple("sending a photo", "is sending a photo", "are sending photos")
        Act.VIDEO -> Triple("sending a video", "is sending a video", "are sending videos")
        Act.AUDIO -> Triple("sending music", "is sending music", "are sending music")
        Act.FILE -> Triple("sending a file", "is sending a file", "are sending files")
        Act.VOICE -> Triple("recording a voice message", "is recording a voice message", "are recording voice messages")
    }

    /** "typing...", "Anna is sending a photo...", "Anna, Bob are typing..." with animated dots. Null when nobody does anything. */
    fun text(chat: Chat): String? {
        if (chat.type == ChatType.PRIVATE && chat.blocked) return null
        val st = active(chat.id)
        if (st.isEmpty()) return null
        val dots = ".".repeat(((System.currentTimeMillis() / 450) % 4).toInt())
        val k = keys(st[0].act)
        val isGroup = chat.type == ChatType.GROUP
        if (!isGroup) return tr(k.first) + dots
        val names = st.map { it.who }
        val who = when {
            names.size <= 2 -> names.joinToString(", ")
            else -> names.take(2).joinToString(", ") + " " + tr("and %d more").replace("%d", (names.size - 2).toString())
        }
        return who + " " + tr(if (names.size == 1) k.second else k.third) + dots
    }
}
