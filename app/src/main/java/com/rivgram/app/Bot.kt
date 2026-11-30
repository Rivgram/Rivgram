package com.rivgram.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The notification sound (your file notify.mp3). */
object Sfx {
    fun play(ctx: Context) {
        if (!Repo.profile.sounds) return
        try {
            val mp = MediaPlayer.create(ctx.applicationContext, R.raw.notify) ?: return
            mp.setOnCompletionListener { it.release() }
            mp.start()
        } catch (e: Exception) { }
    }
}

/**
 * The official "Rivgram" bot chat (like the service chat of big messengers): login codes, new login notices,
 * and "who joined your group" notices. It only sends notifications; you cannot write to it.
 */
object Bot {
    const val ID = "rivgram-bot"
    private val main = Handler(Looper.getMainLooper())
    private var logo: Bitmap? = null

    fun chat(): Chat? = Repo.chats.firstOrNull { it.ownerUid == ID }

    fun logo(ctx: Context): Bitmap? {
        if (logo == null) logo = try { BitmapFactory.decodeResource(ctx.resources, R.drawable.logo) } catch (e: Exception) { null }
        return logo
    }

    fun ensure(): Chat {
        chat()?.let { return it }
        val c = Chat(Repo.nextChatId++, "Rivgram", ChatType.BOT)
        c.ownerUid = ID
        c.pinned = true
        c.description = tr("Official Rivgram bot")
        Repo.chats.add(0, c)
        return c
    }

    /** A message from the bot. A notification (with your sound) is shown when the chat is not open. */
    fun say(ctx: Context, text: String, notify: Boolean = true) {
        val c = ensure()
        val m = Message(Repo.nextMsg(), text, false, "Rivgram", Repo.now())
        c.messages.add(m)
        Repo.save()
        Cloud.ping()
        if (notify && !(Cloud.visible() && Cloud.openChat == c.id)) {
            if (!Notifier.showText(ctx, c, text)) Sfx.play(ctx)
        }
    }

    fun welcome(ctx: Context, name: String) {
        say(ctx, tr("Welcome to Rivgram") + ", $name!\n\n" +
            tr("I am the official Rivgram bot. I send you notifications: new logins to your account and people who join your groups."), false)
    }

    fun loginNotice(ctx: Context) {
        val df = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault())
        val device = (Build.MANUFACTURER + " " + Build.MODEL).trim()
        say(ctx, tr("New login") + "\n\n" + tr("We detected a login to your account from this device.") + "\n\n" +
            tr("Date") + ": " + df.format(Date()) + "\n" +
            tr("Device") + ": " + device + "\n" +
            tr("System") + ": Android " + Build.VERSION.RELEASE + "\n" +
            tr("App") + ": Rivgram\n\n" +
            tr("If this was you, just ignore this message."))
    }

    fun joined(ctx: Context, who: String, chatTitle: String) {
        say(ctx, who + " " + tr("joined") + " \u00AB" + chatTitle + "\u00BB")
    }

    fun news(ctx: Context, title: String, text: String) {
        say(ctx, tr("Rivgram news") + "\n\n" + title + (if (text.isNotBlank()) "\n" + text else ""))
    }

    /** A spam warning: the reason and how long sending is paused. */
    fun warn(ctx: Context, reason: String, seconds: Int) {
        val pause = if (seconds >= 120) (seconds / 60).toString() + " " + tr("min") else seconds.toString() + " " + tr("s")
        say(ctx, tr("Spam warning") + "\n\n" + tr("Sending messages is paused because of") + ": " + reason + ".\n" +
            tr("Pause") + ": " + pause + ".\n\n" +
            tr("Please do not send repeated, mass or link-only messages. Repeated violations lead to longer pauses."))
    }
}
