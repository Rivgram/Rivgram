package com.rivgram.app

import android.content.Context
import android.os.SystemClock

/**
 * Simple spam protection for the messages you send: too many messages in a short time, the same text again and again,
 * or many links in one message pause sending (1 minute, 10 minutes after repeated violations). The bot tells you why.
 */
object SpamGuard {
    private val times = ArrayDeque<Long>()
    private val recent = ArrayDeque<Pair<Long, String>>()
    private var lockedUntil = 0L
    private var strikes = 0
    private var serverLock = 0L
    private var lastStrike = 0L
    private val link = Regex("(https?://|rivgram://|www\\.)")

    /** The server paused sending (wall clock). */
    fun lockFor(ms: Long) { serverLock = System.currentTimeMillis() + ms }

    fun allow(ctx: Context, chat: Chat, m: Message): Boolean {
        if (chat.type == ChatType.SAVED || chat.type == ChatType.BOT) return true
        val wall = System.currentTimeMillis()
        if (wall < serverLock) {
            snack(ctx, tr("Spam protection: wait") + " " + ((serverLock - wall) / 1000 + 1) + " " + tr("s"))
            return false
        }
        val now = SystemClock.elapsedRealtime()
        if (now < lockedUntil) {
            snack(ctx, tr("Spam protection: wait") + " " + ((lockedUntil - now) / 1000 + 1) + " " + tr("s"))
            return false
        }
        times.addLast(now)
        while (times.isNotEmpty() && now - times.first() > 10_000L) times.removeFirst()
        if (m.kind == MsgKind.TEXT && m.text.isNotBlank()) {
            recent.addLast(Pair(now, m.text))
            while (recent.isNotEmpty() && now - recent.first().first > 60_000L) recent.removeFirst()
        }
        val repeats = if (m.kind == MsgKind.TEXT) recent.count { it.second == m.text } else 0
        val links = if (m.kind == MsgKind.TEXT) link.findAll(m.text).count() else 0
        val reason = when {
            times.size >= 8 -> tr("too many messages in a short time")
            repeats >= 4 -> tr("the same message repeated many times")
            links >= 3 -> tr("too many links in one message")
            else -> return true
        }
        if (now - lastStrike > 30 * 60_000L) strikes = 0
        strikes++
        lastStrike = now
        val secs = if (strikes >= 3) 600 else 60
        lockedUntil = now + secs * 1000L
        times.clear()
        recent.clear()
        snack(ctx, tr("Spam protection: sending is paused"))
        Bot.warn(ctx.applicationContext, reason, secs)
        return false
    }
}
