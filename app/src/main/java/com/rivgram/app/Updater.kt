package com.rivgram.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.FileProvider
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.util.concurrent.TimeUnit

/** Updates from GitHub Releases: check, download inside the app (no browser), install. */
object Updater {
    class Info(val version: String, val notes: String, val apkUrl: String, val size: Long)

    sealed class Result {
        class Found(val info: Info) : Result()
        object Latest : Result()
        object NotConfigured : Result()
        class Error(val text: String) : Result()
    }

    /** Version with a beta flag: 1.0.0-beta is older than 1.0.0. */
    class Ver(val nums: List<Int>, val beta: Boolean) : Comparable<Ver> {
        override fun compareTo(other: Ver): Int {
            for (i in 0 until maxOf(nums.size, other.nums.size)) {
                val a = nums.getOrElse(i) { 0 }
                val b = other.nums.getOrElse(i) { 0 }
                if (a != b) return a.compareTo(b)
            }
            return if (beta == other.beta) 0 else if (beta) -1 else 1
        }

        companion object {
            fun parse(s: String): Ver {
                val clean = s.trim().removePrefix("v").removePrefix("V")
                val beta = clean.contains("beta", true) || clean.contains("alpha", true) || clean.contains("rc", true)
                val nums = Regex("\\d+").findAll(clean.substringBefore('-')).map { it.value.toInt() }.toList()
                return Ver(nums.ifEmpty { listOf(0) }, beta)
            }
        }
    }

    @Volatile var found: Info? = null

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("update", Context.MODE_PRIVATE)

    fun versionName(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "1.0.0"
    } catch (e: Exception) { "1.0.0" }

    /** "1.0.0 beta" for the screen. */
    fun versionLabel(ctx: Context): String = versionName(ctx).replace("-", " ")

    private fun auth(b: Request.Builder): Request.Builder {
        if (Config.GITHUB_TOKEN.isNotBlank()) b.header("Authorization", "Bearer " + Config.GITHUB_TOKEN)
        return b
    }

    fun check(ctx: Context, cb: (Result) -> Unit) {
        if (Config.GITHUB_REPO.isBlank()) { cb(Result.NotConfigured); return }
        val cur = Ver.parse(versionName(ctx))
        Thread {
            val res = try { fetch(cur) } catch (e: Exception) { Result.Error(e.message ?: "error") }
            Handler(Looper.getMainLooper()).post { cb(res) }
        }.start()
    }

    private fun fetch(cur: Ver): Result {
        val req = auth(Request.Builder().url("https://api.github.com/repos/" + Config.GITHUB_REPO + "/releases?per_page=10")
            .header("Accept", "application/vnd.github+json").header("X-GitHub-Api-Version", "2022-11-28")).build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return Result.Error("HTTP " + r.code)
            val arr = JSONArray(r.body?.string() ?: "[]")
            var best: Ver? = null
            var info: Info? = null
            for (i in 0 until arr.length()) {
                val rel = arr.getJSONObject(i)
                if (rel.optBoolean("draft")) continue
                val tag = rel.optString("tag_name")
                val assets = rel.optJSONArray("assets") ?: continue
                var apk: org.json.JSONObject? = null
                for (k in 0 until assets.length()) {
                    val a = assets.getJSONObject(k)
                    if (a.optString("name").endsWith(".apk", true)) { apk = a; break }
                }
                if (apk == null) continue
                val v = Ver.parse(tag)
                if (best == null || v > best) {
                    best = v
                    info = Info(tag.removePrefix("v").removePrefix("V"), rel.optString("body"), apk.optString("url"), apk.optLong("size"))
                }
            }
            val b = best
            val inf = info
            return if (b != null && inf != null && b > cur) Result.Found(inf) else Result.Latest
        }
    }

    /** Checks and shows the update screen, or says there is nothing new. */
    fun checkAndShow(act: Activity) {
        snack(act, tr("Checking for updates..."))
        check(act) { r ->
            when (r) {
                is Result.Found -> { found = r.info; act.startActivity(Intent(act, UpdateActivity::class.java)) }
                is Result.Latest -> snack(act, tr("You have the latest version"))
                is Result.NotConfigured -> snack(act, tr("Updates are not set up yet"))
                is Result.Error -> snack(act, tr("Could not check for updates"))
            }
        }
    }

    /** Called when the app starts: shows "What's new" once after an update, and looks for updates twice a day. */
    fun onAppStart(act: Activity) {
        val sp = prefs(act)
        val cur = versionName(act)
        val last = sp.getString("last_version", null)
        sp.edit().putString("last_version", cur).apply()
        val notes = sp.getString("notes", "") ?: ""
        val ver = sp.getString("ver", "") ?: ""
        if (last != null && last != cur && notes.isNotEmpty() && Ver.parse(ver).compareTo(Ver.parse(cur)) == 0) {
            act.startActivity(Intent(act, UpdateActivity::class.java).putExtra("whatsnew", true))
            return
        }
        if (Config.GITHUB_REPO.isBlank()) return
        val now = System.currentTimeMillis()
        if (now - sp.getLong("checked", 0L) < 12 * 3600_000L) return
        sp.edit().putLong("checked", now).apply()
        check(act) { r ->
            if (r is Result.Found && sp.getString("notified", "") != r.info.version) {
                sp.edit().putString("notified", r.info.version).apply()
                found = r.info
                Bot.say(act.applicationContext, tr("Update available") + ": Rivgram " + r.info.version + "\n\n" +
                    tr("Open the three dots on the main screen and choose Check for updates."))
            }
        }
    }

    fun whatsNew(ctx: Context): Info? {
        val sp = prefs(ctx)
        val notes = sp.getString("notes", "") ?: ""
        if (notes.isEmpty()) return null
        return Info(sp.getString("ver", versionName(ctx)) ?: versionName(ctx), notes, "", 0L)
    }

    fun canInstall(ctx: Context): Boolean = Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun openInstallSettings(ctx: Context) {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)))
    }

    fun install(ctx: Context, f: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }

    /** Downloads the APK into the app's own folder. [onProgress] gets 0..100, [done] gets the file or an error text (background thread). */
    fun download(ctx: Context, info: Info, onProgress: (Int) -> Unit, done: (File?, String?) -> Unit) {
        Thread {
            try {
                val dir = File(ctx.filesDir, "updates")
                dir.mkdirs()
                dir.listFiles()?.forEach { it.delete() }
                val f = File(dir, "Rivgram-" + info.version.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".apk")
                val req = auth(Request.Builder().url(info.apkUrl).header("Accept", "application/octet-stream")).build()
                http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) { done(null, "HTTP " + r.code); return@Thread }
                    val body = r.body ?: run { done(null, "empty"); return@Thread }
                    val total = if (body.contentLength() > 0) body.contentLength() else info.size
                    var read = 0L
                    var last = -1
                    body.byteStream().use { ins ->
                        f.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = ins.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                read += n
                                if (total > 0) {
                                    val p = (read * 100 / total).toInt().coerceIn(0, 100)
                                    if (p != last) { last = p; onProgress(p) }
                                }
                            }
                        }
                    }
                }
                if (f.length() < 100_000L) { f.delete(); done(null, "File is too small"); return@Thread }
                prefs(ctx).edit().putString("notes", info.notes.ifBlank { "-" }).putString("ver", info.version).apply()
                done(f, null)
            } catch (e: Exception) {
                done(null, e.message ?: "error")
            }
        }.start()
    }
}
