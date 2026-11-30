package com.rivgram.app

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.Executors

class GifItem(
    val id: String,
    val previewUrl: String,
    val sendUrl: String,
    val onClick: String?,
    val onSent: String?
)

/** GIPHY API (https://developers.giphy.com): trending, search, categories and the analytics pings GIPHY asks for. */
object Giphy {
    private val main = Handler(Looper.getMainLooper())
    private val pool = Executors.newFixedThreadPool(3)
    private const val BASE = "https://api.giphy.com/v1/gifs"

    /** error: null, "limit" (too many requests), or "net". */
    class Result(val items: List<GifItem>, val error: String?)

    fun customerId(ctx: Context): String {
        val p = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE)
        var id = p.getString("giphy_customer", null)
        if (id == null) {
            id = UUID.randomUUID().toString()
            p.edit().putString("giphy_customer", id).apply()
        }
        return id
    }

    private fun http(url: String): Pair<Int, String?> {
        var c: HttpURLConnection? = null
        return try {
            c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 10000
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            Pair(code, stream?.bufferedReader()?.use { it.readText() })
        } catch (e: Exception) {
            Pair(-1, null)
        } finally {
            c?.disconnect()
        }
    }

    private fun parse(body: String?, code: Int): Result {
        if (code == 429) return Result(emptyList(), "limit")
        if (body == null || code !in 200..299) return Result(emptyList(), "net")
        return try {
            val arr = JSONObject(body).optJSONArray("data") ?: return Result(emptyList(), "net")
            val out = ArrayList<GifItem>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val im = o.optJSONObject("images") ?: continue
                val fw = im.optJSONObject("fixed_width") ?: continue
                val send = im.optJSONObject("downsized") ?: fw
                val an = o.optJSONObject("analytics")
                out.add(
                    GifItem(
                        o.optString("id"), fw.optString("url"), send.optString("url"),
                        an?.optJSONObject("onclick")?.optString("url"),
                        an?.optJSONObject("onsent")?.optString("url")
                    )
                )
            }
            Result(out, null)
        } catch (e: Exception) {
            Result(emptyList(), "net")
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun gifs(ctx: Context, path: String, params: String, cb: (Result) -> Unit) {
        val url = BASE + "/" + path + "?api_key=" + Config.GIPHY_API_KEY + "&rating=pg-13&customer_id=" + customerId(ctx) + params
        pool.execute {
            val (code, body) = http(url)
            val r = parse(body, code)
            main.post { cb(r) }
        }
    }

    fun trending(ctx: Context, offset: Int, cb: (Result) -> Unit) = gifs(ctx, "trending", "&limit=30&offset=$offset", cb)

    fun search(ctx: Context, q: String, offset: Int, cb: (Result) -> Unit) =
        gifs(ctx, "search", "&limit=30&offset=$offset&lang=" + (if (Repo.profile.language == "ru") "ru" else "en") + "&q=" + enc(q), cb)

    fun categories(cb: (List<String>) -> Unit) {
        val url = BASE + "/categories?api_key=" + Config.GIPHY_API_KEY
        pool.execute {
            val (code, body) = http(url)
            val names = ArrayList<String>()
            if (code in 200..299 && body != null) {
                try {
                    val arr = JSONObject(body).optJSONArray("data")
                    if (arr != null) for (i in 0 until arr.length()) names.add(arr.getJSONObject(i).optString("name"))
                } catch (e: Exception) { }
            }
            main.post { cb(names.filter { it.isNotBlank() }) }
        }
    }

    /** Analytics pings (click / sent) that GIPHY asks clients to fire. */
    fun fire(ctx: Context, url: String?) {
        if (url == null || !url.startsWith("https://")) return
        val u = url + (if (url.contains("?")) "&" else "?") + "customer_id=" + customerId(ctx) + "&ts=" + System.currentTimeMillis()
        pool.execute { http(u) }
    }
}

/** Downloads GIFs into a cache and shows them animated (Android 9+) or as a still picture (older). */
object GifLoader {
    private val pool = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())

    private fun cacheDir(ctx: Context): File = File(ctx.cacheDir, "gif").also { it.mkdirs() }

    private fun cacheFile(ctx: Context, url: String): File {
        val md = java.security.MessageDigest.getInstance("MD5").digest(url.toByteArray())
        return File(cacheDir(ctx), md.joinToString("") { "%02x".format(it) } + ".gif")
    }

    private fun allowed(url: String): Boolean = try {
        url.startsWith("https://") && URL(url).host.endsWith("giphy.com")
    } catch (e: Exception) { false }

    private fun download(url: String, f: File, maxBytes: Long): Boolean {
        if (!allowed(url)) return false
        var c: HttpURLConnection? = null
        val tmp = File(f.parentFile, f.name + ".part")
        return try {
            c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 15000
            if (c.responseCode !in 200..299) return false
            var ok = true
            c.inputStream.use { i ->
                tmp.outputStream().use { o ->
                    val buf = ByteArray(16384)
                    var total = 0L
                    while (true) {
                        val n = i.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > maxBytes) { ok = false; break }
                        o.write(buf, 0, n)
                    }
                }
            }
            if (!ok) { tmp.delete(); false } else tmp.renameTo(f)
        } catch (e: Exception) {
            tmp.delete()
            false
        } finally {
            c?.disconnect()
        }
    }

    private fun decode(ctx: Context, f: File): Drawable? = try {
        if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeDrawable(ImageDecoder.createSource(f))
        else BitmapDrawable(ctx.resources, BitmapFactory.decodeFile(f.absolutePath))
    } catch (e: Throwable) { null }

    private fun show(iv: ImageView, d: Drawable?) {
        iv.setImageDrawable(d)
        if (Build.VERSION.SDK_INT >= 28 && d is AnimatedImageDrawable) {
            d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            d.start()
        }
    }

    fun load(ctx: Context, url: String, iv: ImageView) {
        iv.tag = url
        iv.setImageDrawable(null)
        val f = cacheFile(ctx, url)
        pool.execute {
            if (!f.exists() && !download(url, f, 15L * 1024 * 1024)) return@execute
            val d = decode(ctx, f)
            main.post { if (iv.tag == url) show(iv, d) }
        }
    }

    fun loadFile(ctx: Context, path: String, iv: ImageView) {
        iv.tag = path
        iv.setImageDrawable(null)
        pool.execute {
            val d = decode(ctx, File(path))
            main.post { if (iv.tag == path) show(iv, d) }
        }
    }

    fun stop(iv: ImageView) {
        val d = iv.drawable
        if (Build.VERSION.SDK_INT >= 28 && d is AnimatedImageDrawable) d.stop()
        iv.tag = null
    }

    /** Saves the chosen GIF into the app's media folder so the message keeps it. */
    fun fetchToMedia(url: String, cb: (File?) -> Unit) {
        pool.execute {
            val f = Stickers.newFile("gif")
            val ok = download(url, f, 15L * 1024 * 1024)
            main.post { if (ok) cb(f) else { f.delete(); cb(null) } }
        }
    }

    fun cacheSize(ctx: Context): Long = cacheDir(ctx).listFiles()?.sumOf { it.length() } ?: 0L

    fun clear(ctx: Context) { cacheDir(ctx).listFiles()?.forEach { it.delete() } }

    /** Keeps the cache below about 60 MB (oldest files go first). */
    fun trim(ctx: Context) {
        val files = cacheDir(ctx).listFiles()?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        if (total <= 60L * 1024 * 1024) return
        for (f in files) {
            if (total <= 40L * 1024 * 1024) break
            total -= f.length()
            f.delete()
        }
    }
}

class GifGridAdapter(
    private val items: List<GifItem>,
    private val onPick: (GifItem) -> Unit
) : RecyclerView.Adapter<GifGridAdapter.VH>() {
    class VH(val iv: ImageView) : RecyclerView.ViewHolder(iv)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val ctx = parent.context
        val iv = ImageView(ctx)
        iv.layoutParams = RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, ctx.dp(100))
        iv.scaleType = ImageView.ScaleType.CENTER_CROP
        iv.setBackgroundColor(0x22888888)
        return VH(iv)
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val item = items[position]
        GifLoader.load(h.iv.context, item.previewUrl, h.iv)
        h.iv.setOnClickListener { onPick(item) }
    }

    override fun onViewRecycled(h: VH) {
        GifLoader.stop(h.iv)
        super.onViewRecycled(h)
    }
}
