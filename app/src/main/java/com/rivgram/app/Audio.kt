package com.rivgram.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.net.Uri
import android.util.Patterns
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

/** One shared player: audio, music and voice messages. It keeps playing when you leave the chat. */
object Player {
    private var mp: MediaPlayer? = null
    var playingPath: String? = null
    var title: String = ""
    private var appCtx: Context? = null
    private val listeners = LinkedHashSet<() -> Unit>()
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            if (mp != null) { fire(); handler.postDelayed(this, 500) }
        }
    }

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
    private fun fire() { listeners.toList().forEach { it() } }

    val isPlaying: Boolean get() = try { mp?.isPlaying == true } catch (e: Exception) { false }
    val position: Int get() = try { mp?.currentPosition ?: 0 } catch (e: Exception) { 0 }
    val duration: Int get() = try { mp?.duration ?: 0 } catch (e: Exception) { 0 }

    fun play(ctx: Context, path: String, title: String) {
        if (playingPath == path) { pauseResume(); return }
        release()
        try {
            val p = MediaPlayer()
            p.setDataSource(path)
            p.setOnCompletionListener { stop() }
            p.prepare()
            p.start()
            mp = p
            playingPath = path
            this.title = title
            appCtx = ctx.applicationContext
            PlayerService.start(ctx.applicationContext)
            handler.removeCallbacks(ticker)
            handler.postDelayed(ticker, 500)
        } catch (e: Exception) {
            release()
        }
        fire()
    }

    fun pauseResume() {
        val p = mp ?: return
        try { if (p.isPlaying) p.pause() else p.start() } catch (e: Exception) { }
        fire()
    }

    fun seek(f: Float) {
        val p = mp ?: return
        try { p.seekTo((p.duration * f).toInt()) } catch (e: Exception) { }
        fire()
    }

    private fun release() {
        handler.removeCallbacks(ticker)
        try { mp?.release() } catch (e: Exception) { }
        mp = null
        playingPath = null
    }

    fun stop() {
        val c = appCtx
        release()
        if (c != null) PlayerService.stop(c)
        fire()
    }
}

/** Foreground service: keeps the music alive and shows a notification with a Stop button. */
class PlayerService : android.app.Service() {
    companion object {
        fun start(ctx: Context) {
            try { androidx.core.content.ContextCompat.startForegroundService(ctx, Intent(ctx, PlayerService::class.java)) } catch (e: Exception) { }
        }
        fun stop(ctx: Context) {
            try { ctx.stopService(Intent(ctx, PlayerService::class.java)) } catch (e: Exception) { }
        }
    }

    override fun onBind(intent: Intent?): android.os.IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") {
            Player.stop()
            stopSelf()
            return START_NOT_STICKY
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                android.app.NotificationChannel("player", "Playback", android.app.NotificationManager.IMPORTANCE_LOW)
            )
        }
        val stopIntent = android.app.PendingIntent.getService(
            this, 1, Intent(this, PlayerService::class.java).setAction("stop"),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
        )
        val openIntent = android.app.PendingIntent.getActivity(
            this, 2, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            android.app.PendingIntent.FLAG_IMMUTABLE
        )
        val n = androidx.core.app.NotificationCompat.Builder(this, "player")
            .setSmallIcon(R.drawable.ic_play)
            .setContentTitle(Player.title)
            .setContentText("Rivgram")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
        try {
            androidx.core.app.ServiceCompat.startForeground(
                this, 1, n,
                if (android.os.Build.VERSION.SDK_INT >= 29) android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
            )
        } catch (e: Exception) { }
        return START_NOT_STICKY
    }
}

/** Opens a stored file with another app, through a read-only content URI. */
fun openFile(ctx: Context, path: String) {
    if (!Repo.isMedia(path)) return
    try {
        val f = File(path)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    } catch (e: ActivityNotFoundException) {
        snack(ctx, tr("No app can open this file"))
    } catch (e: Exception) {
        snack(ctx, tr("Could not open the file"))
    }
}

/** Copies a picked file into the app's media folder (call off the UI thread). Returns null if too big or unreadable. */
fun copyUriToMedia(ctx: Context, uri: Uri, ext: String, maxBytes: Long): File? {
    val dir = Repo.mediaDir ?: return null
    dir.mkdirs()
    val f = File(dir, "f_" + System.currentTimeMillis() + "_" + (Math.random() * 100000).toInt() + "." + ext)
    try {
        val src = ctx.contentResolver.openInputStream(uri) ?: return null
        src.use { i ->
            f.outputStream().use { o ->
                val buf = ByteArray(16384)
                var total = 0L
                while (true) {
                    val n = i.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) { f.delete(); return null }
                    o.write(buf, 0, n)
                }
            }
        }
        return f
    } catch (e: Exception) {
        f.delete()
        return null
    }
}

fun openUrl(ctx: Context, url: String) {
    val full = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(full))) } catch (e: Exception) { }
}

fun firstUrl(m: Message): String? {
    if (m.kind != MsgKind.TEXT) return null
    val mt = Patterns.WEB_URL.matcher(m.text)
    return if (mt.find()) mt.group() else null
}
