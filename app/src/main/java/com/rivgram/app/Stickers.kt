package com.rivgram.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import java.io.File

/** Your own stickers: packs of images made from photos. They can be sent, shared as a pack and taken from chats. */
object Stickers {
    fun newFile(ext: String): File {
        val dir = Repo.mediaDir ?: throw IllegalStateException("no media dir")
        dir.mkdirs()
        return File(dir, "s_" + System.currentTimeMillis() + "_" + (Math.random() * 100000).toInt() + "." + ext)
    }

    fun copyOf(path: String): String? {
        if (!Repo.isMedia(path)) return null
        val src = File(path)
        return try {
            val dst = newFile(src.extension.ifEmpty { "png" })
            src.copyTo(dst, true)
            dst.absolutePath
        } catch (e: Exception) { null }
    }

    fun pack(id: Long): StickerPack? = Repo.packs.firstOrNull { it.id == id }

    fun createPack(name: String): StickerPack {
        val p = StickerPack(System.currentTimeMillis(), name)
        Repo.packs.add(p)
        Repo.save()
        return p
    }

    fun deletePack(p: StickerPack) {
        p.items.forEach { Repo.deleteMedia(it) }
        Repo.packs.remove(p)
        Repo.save()
    }

    fun uniqueName(base: String): String {
        var n = base
        var i = 2
        while (Repo.packs.any { it.name == n }) { n = "$base $i"; i++ }
        return n
    }

    /** Square sticker, 512 px: crop, optional rounded/circle shape, optional caption with outline. */
    fun render(src: Bitmap, shape: Int, caption: String): Bitmap {
        val size = 512
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val side = Math.min(src.width, src.height)
        val srcRect = Rect((src.width - side) / 2, (src.height - side) / 2, (src.width + side) / 2, (src.height + side) / 2)
        val dst = Rect(0, 0, size, size)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val layer = c.saveLayer(0f, 0f, size.toFloat(), size.toFloat(), null)
        when (shape) {
            1 -> c.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), 96f, 96f, p)
            2 -> c.drawCircle(size / 2f, size / 2f, size / 2f, p)
            else -> c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        }
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        c.drawBitmap(src, srcRect, dst, p)
        p.xfermode = null
        c.restoreToCount(layer)
        if (caption.isNotBlank()) {
            val t = Paint(Paint.ANTI_ALIAS_FLAG)
            t.typeface = Typeface.DEFAULT_BOLD
            t.textAlign = Paint.Align.CENTER
            var ts = 80f
            t.textSize = ts
            while (t.measureText(caption) > size * 0.92f && ts > 20f) { ts -= 4f; t.textSize = ts }
            val st = Paint(t)
            st.style = Paint.Style.STROKE
            st.strokeWidth = ts / 6f
            st.strokeJoin = Paint.Join.ROUND
            st.color = Color.BLACK
            t.color = Color.WHITE
            val y = size - 28f
            c.drawText(caption, size / 2f, y, st)
            c.drawText(caption, size / 2f, y, t)
        }
        return out
    }

    /** Chats a message can be sent to from outside a chat. */
    fun targets(): List<Chat> =
        Repo.chats.filter { c ->
            if (c.type == ChatType.PRIVATE && c.blocked) false else when (c.type) {
                ChatType.CHANNEL -> Repo.role(c) != Role.MEMBER
                ChatType.GROUP -> Repo.role(c) != Role.MEMBER || c.perms.sendMessages
                ChatType.PRIVATE -> c.messages.isNotEmpty()
                else -> true
            }
        }

    private fun toast(ctx: Context, s: String) = snack(ctx, s)

    private fun post(c: Chat, kind: MsgKind, text: String, path: String?, extra: String?) {
        val msg = Message(Repo.nextMsg(), text, true, Repo.viewerName(c), Repo.now(),
            views = c.members.size, kind = kind, path = path, extra = extra)
        c.messages.add(msg)
        Repo.save()
        Cloud.send(c, msg)
    }

    fun sendStickerTo(a: AppCompatActivity, path: String) {
        val list = targets()
        a.pickList(tr("Send to"), list.map { chatTitle(it) }) { i ->
            val cp = copyOf(path) ?: return@pickList
            post(list[i], MsgKind.STICKER_IMG, "", cp, null)
            toast(a, tr("Sent to") + " " + chatTitle(list[i]))
        }
    }

    /** Sends the whole pack as a card; whoever sees it can take the stickers. */
    fun sharePack(a: AppCompatActivity, p: StickerPack) {
        if (p.items.isEmpty()) { toast(a, tr("This pack is empty")); return }
        val list = targets()
        a.pickList(tr("Share to"), list.map { chatTitle(it) }) { i ->
            val copies = p.items.mapNotNull { copyOf(it) }
            post(list[i], MsgKind.PACK, p.name, null, p.name + "\n" + copies.joinToString("\n"))
            toast(a, tr("Sent to") + " " + chatTitle(list[i]))
        }
    }

    /** Copies the messages into another chat with a "Forwarded from" line. */
    fun forward(a: AppCompatActivity, from: Chat, msgs: List<Message>, onDone: () -> Unit) {
        val list = targets()
        a.pickList(tr("Forward to"), list.map { chatTitle(it) }) { i ->
            val to = list[i]
            msgs.filter { !it.service }.forEach { m ->
                val path = if (m.kind != MsgKind.PACK) m.path?.let { copyOf(it) } else null
                var extra = m.extra
                if (m.kind == MsgKind.PACK) {
                    val lines = (m.extra ?: "").split('\n')
                    extra = (listOf(lines[0]) + lines.drop(1).mapNotNull { copyOf(it) }).joinToString("\n")
                }
                val who = m.fwd ?: (if (m.outgoing) Repo.viewerName(from) else (m.sender ?: chatTitle(from)))
                val nm = Message(Repo.nextMsg(), m.text, true, Repo.viewerName(to), Repo.now(),
                    views = to.members.size, kind = m.kind, path = path, extra = extra, fwd = who)
                to.messages.add(nm)
                Cloud.send(to, nm)
            }
            Repo.save()
            toast(a, tr("Forwarded to") + " " + chatTitle(to))
            onDone()
        }
    }

    fun takePack(ctx: Context, m: Message) {
        val lines = (m.extra ?: return).split('\n')
        if (lines.size < 2) return
        val pack = createPack(uniqueName(lines[0]))
        lines.drop(1).forEach { path -> copyOf(path)?.let { pack.items.add(it) } }
        Repo.save()
        toast(ctx, tr("Sticker pack added"))
    }

    /** Saves a sticker from a chat into one of your packs. */
    fun addToPack(a: AppCompatActivity, path: String) {
        val names = Repo.packs.map { it.name } + tr("New sticker pack")
        a.pickList(tr("Add to stickers"), names) { i ->
            if (i < Repo.packs.size) {
                val cp = copyOf(path) ?: return@pickList
                Repo.packs[i].items.add(cp)
                Repo.save()
                toast(a, tr("Sticker added"))
            } else {
                a.promptText(tr("New sticker pack"), "", 40) { n ->
                    if (n.isNotEmpty()) {
                        val cp = copyOf(path) ?: return@promptText
                        val p = createPack(uniqueName(n))
                        p.items.add(cp)
                        Repo.save()
                        toast(a, tr("Sticker added"))
                    }
                }
            }
        }
    }
}

class StickerGridAdapter(
    private val items: List<String>,
    private val onPick: (String) -> Unit,
    private val onLong: (String) -> Unit
) : RecyclerView.Adapter<StickerGridAdapter.VH>() {
    class VH(val iv: ImageView) : RecyclerView.ViewHolder(iv)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val iv = ImageView(parent.context)
        iv.layoutParams = RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, parent.context.dp(84))
        iv.scaleType = ImageView.ScaleType.FIT_CENTER
        iv.setPadding(parent.context.dp(6), parent.context.dp(6), parent.context.dp(6), parent.context.dp(6))
        return VH(iv)
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val path = items[position]
        h.iv.setImageBitmap(Pics.load(path, 256))
        h.iv.setOnClickListener { onPick(path) }
        h.iv.setOnLongClickListener { onLong(path); true }
    }
}
