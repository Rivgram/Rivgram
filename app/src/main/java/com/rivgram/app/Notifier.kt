package com.rivgram.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/** System notifications for new messages. */
object Notifier {
    private const val CH = "messages2"

    private fun preview(m: Message): String = when (m.kind) {
        MsgKind.TEXT, MsgKind.STICKER -> m.text
        MsgKind.IMAGE -> tr("Photo") + (if (m.text.isNotBlank()) ", " + m.text else "")
        MsgKind.VIDEO -> tr("Video")
        MsgKind.FILE -> m.text
        MsgKind.AUDIO -> m.text
        MsgKind.VOICE -> tr("Voice message")
        MsgKind.STICKER_IMG -> tr("Sticker")
        MsgKind.GIF -> "GIF"
        MsgKind.PACK -> tr("Sticker pack") + ": " + m.text
    }

    private fun channel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val sys = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(CH, tr("Messages"), NotificationManager.IMPORTANCE_HIGH)
            ch.setSound(
                android.net.Uri.parse("android.resource://" + ctx.packageName + "/" + R.raw.notify),
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            )
            ch.enableVibration(true)
            sys.createNotificationChannel(ch)
        }
    }

    fun show(ctx: Context, chat: Chat, m: Message) {
        val body = preview(m)
        showText(ctx, chat, if (chat.type == ChatType.GROUP && m.sender != null) m.sender + ": " + body else body)
    }

    /** Posts a notification with the Rivgram sound. Returns false when it was not posted (muted or no permission). */
    fun showText(ctx: Context, chat: Chat, text: String): Boolean {
        val p = Repo.profile
        if (!chat.notifications) return false
        val on = when (chat.type) {
            ChatType.GROUP -> p.notifGroups
            ChatType.CHANNEL -> p.notifChannels
            else -> p.notifMessages
        }
        if (!on) return false
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) return false
        channel(ctx)
        val i = Intent(ctx, ChatActivity::class.java).putExtra("id", chat.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(ctx, chat.id, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_message)
            .setContentTitle(chatTitle(chat))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        if (Build.VERSION.SDK_INT < 26) b.setSound(android.net.Uri.parse("android.resource://" + ctx.packageName + "/" + R.raw.notify))
        if (!p.sounds) b.setSilent(true)
        return try { nm.notify(1000 + chat.id, b.build()); true } catch (e: SecurityException) { false }
    }

    /** A notification that is not tied to a chat (the confirmation message). Opens the app. */
    fun showPlain(ctx: Context, title: String, text: String): Boolean {
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) return false
        channel(ctx)
        val pi = PendingIntent.getActivity(ctx, 77, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_message)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        if (Build.VERSION.SDK_INT < 26) b.setSound(android.net.Uri.parse("android.resource://" + ctx.packageName + "/" + R.raw.notify))
        if (!Repo.profile.sounds) b.setSilent(true)
        return try { nm.notify(7001, b.build()); true } catch (e: SecurityException) { false }
    }

    fun cancel(ctx: Context, chatId: Int) {
        try { NotificationManagerCompat.from(ctx).cancel(1000 + chatId) } catch (e: Exception) { }
    }
}

/** Keeps the connection to the server alive while the app is closed, so messages arrive and notify. */
class SyncService : Service() {
    companion object {
        fun enabled(ctx: Context): Boolean = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean("bg_sync", true)

        fun start(ctx: Context) {
            if (!enabled(ctx)) return
            try { ContextCompat.startForegroundService(ctx, Intent(ctx, SyncService::class.java)) } catch (e: Exception) { }
        }

        fun stop(ctx: Context) {
            try { ctx.stopService(Intent(ctx, SyncService::class.java)) } catch (e: Exception) { }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!enabled(this)) { stopSelf(); return START_NOT_STICKY }
        if (Build.VERSION.SDK_INT >= 26) {
            val sys = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            sys.createNotificationChannel(NotificationChannel("sync", tr("Connection"), NotificationManager.IMPORTANCE_MIN))
        }
        val open = PendingIntent.getActivity(this, 3, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, "sync")
            .setSmallIcon(R.drawable.ic_message)
            .setContentTitle("Rivgram")
            .setContentText(tr("Connected, waiting for messages"))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(open)
            .build()
        try {
            ServiceCompat.startForeground(this, 2, n, if (Build.VERSION.SDK_INT >= 34) 0x200 else 0)
        } catch (e: Exception) { }
        Cloud.start(applicationContext)
        return START_STICKY
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) SyncService.start(ctx)
    }
}
