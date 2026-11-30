package com.rivgram.app

import android.content.Context
import android.content.Intent
import android.util.TypedValue
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.util.Linkify
import android.util.Patterns
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

private val AVATAR_COLORS = intArrayOf(
    0xFFE17076.toInt(), 0xFF7BC862.toInt(), 0xFF65AADD.toInt(),
    0xFFA695E7.toInt(), 0xFFEE7AAE.toInt(), 0xFF6EC9CB.toInt(), 0xFFFAA774.toInt()
)

fun avatarDrawable(seed: Int): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(AVATAR_COLORS[Math.abs(seed) % AVATAR_COLORS.size])
}

fun bindAvatar(tv: TextView, iv: ImageView?, c: Chat) {
    val logo = if (c.ownerUid == Bot.ID) Bot.logo(tv.context) else null
    if (logo != null) {
        val d = RoundedBitmapDrawableFactory.create(tv.resources, logo)
        d.isCircular = true
        tv.text = ""
        tv.background = d
        iv?.visibility = View.GONE
    } else if (c.type == ChatType.SAVED) {
        tv.text = ""
        tv.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF5FAEE8.toInt()) }
        iv?.visibility = View.VISIBLE
        iv?.setImageResource(R.drawable.ic_bookmark)
    } else if (c.type == ChatType.PRIVATE && c.blocked) {
        // A blocked person: the photo is hidden and the avatar turns grey, like in Telegram.
        tv.text = c.title.take(1).uppercase()
        tv.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF9AA5AE.toInt()) }
        iv?.visibility = View.GONE
    } else {
        val bmp = if (Repo.isMedia(c.avatarPath)) Pics.load(c.avatarPath!!, 200) else null
        if (bmp != null) {
            val d = RoundedBitmapDrawableFactory.create(tv.resources, bmp)
            d.isCircular = true
            tv.text = ""
            tv.background = d
        } else {
            tv.text = c.title.take(1).uppercase()
            tv.background = avatarDrawable(c.id)
        }
        iv?.visibility = View.GONE
    }
}

fun chatTitle(c: Chat): String = if (c.type == ChatType.SAVED) tr("Saved Messages") else c.title

/** One-line preview of a message with small icons instead of emoji. */
fun previewOf(ctx: Context, m: Message?, chat: Chat? = null): CharSequence {
    if (m == null) return tr("No messages yet")
    val sb = SpannableStringBuilder()
    val gray = ctx.col(R.color.text2)
    if (chat != null && chat.type == ChatType.GROUP && !m.service) {
        val who = if (m.outgoing) tr("You") else (m.sender ?: "")
        if (who.isNotEmpty()) {
            val s0 = sb.length
            sb.append(who).append(": ")
            sb.setSpan(ForegroundColorSpan(ctx.col(R.color.accent)), s0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
    when (m.kind) {
        MsgKind.IMAGE -> {
            sb.icon(ctx, R.drawable.ic_image, gray).append(" ").append(tr("Photo"))
            if (m.text.isNotBlank()) sb.append(", ").append(m.text)
        }
        MsgKind.FILE -> sb.icon(ctx, R.drawable.ic_file, gray).append(" ").append(m.text)
        MsgKind.AUDIO -> sb.icon(ctx, R.drawable.ic_headset, gray).append(" ").append(m.text)
        MsgKind.VOICE -> sb.icon(ctx, R.drawable.ic_mic, gray).append(" ").append(tr("Voice message"))
        MsgKind.VIDEO -> sb.icon(ctx, R.drawable.ic_video, gray).append(" ").append(tr("Video"))
        MsgKind.STICKER_IMG -> sb.icon(ctx, R.drawable.ic_emoji, gray).append(" ").append(tr("Sticker"))
        MsgKind.GIF -> sb.icon(ctx, R.drawable.ic_emoji, gray).append(" GIF")
        MsgKind.PACK -> sb.icon(ctx, R.drawable.ic_emoji, gray).append(" ").append(tr("Sticker pack")).append(": ").append(m.text)
        else -> sb.append(m.text)
    }
    return sb
}

class ChatAdapter(
    private val onClick: (Chat) -> Unit,
    private val onLong: (Chat) -> Unit
) : RecyclerView.Adapter<ChatAdapter.VH>() {
    private var items: List<Chat> = emptyList()

    fun submit(list: List<Chat>) { items = list; notifyDataSetChanged() }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val avatar: TextView = v.findViewById(R.id.avatar)
        val avatarIcon: ImageView = v.findViewById(R.id.avatarIcon)
        val dot: View = v.findViewById(R.id.dot)
        val badge: TextView = v.findViewById(R.id.badge)
        val title: TextView = v.findViewById(R.id.title)
        val last: TextView = v.findViewById(R.id.last)
        val time: TextView = v.findViewById(R.id.time)
        val tick: ImageView = v.findViewById(R.id.tick)
        val pin: ImageView = v.findViewById(R.id.pin)
        val row: View = v.findViewById(R.id.row)
    }

    override fun onCreateViewHolder(p: ViewGroup, t: Int) =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_chat, p, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, i: Int) {
        val c = items[i]
        val ctx = h.itemView.context
        val t = SpannableStringBuilder(chatTitle(c))
        if (c.ownerUid == Bot.ID) t.append(" ").icon(ctx, R.drawable.ic_verified, ctx.col(R.color.accent), 16)
        if (!c.notifications) t.append(" ").icon(ctx, R.drawable.ic_bell_off, ctx.col(R.color.text2), 14)
        h.title.text = t
        bindAvatar(h.avatar, h.avatarIcon, c)
        h.dot.visibility = if (c.type == ChatType.PRIVATE && c.members.firstOrNull()?.isOnline() == true) View.VISIBLE else View.GONE
        // Service messages ("X added Y") never show in the chat list.
        val m = c.messages.lastOrNull { !it.service }
        val pt = Presence.text(c)
        if (pt != null) {
            val sp = SpannableStringBuilder(pt)
            sp.setSpan(ForegroundColorSpan(ctx.col(R.color.accent)), 0, sp.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            h.last.text = sp
        } else h.last.text = previewOf(ctx, m, c)
        h.time.text = m?.time ?: ""
        h.title.text = EmojiFont.spanned(ctx, h.title.text)
        h.last.text = EmojiFont.spanned(ctx, h.last.text)
        val showTick = m != null && m.outgoing && c.type != ChatType.CHANNEL && c.type != ChatType.SAVED && pt == null
        h.tick.visibility = if (showTick) View.VISIBLE else View.GONE
        if (showTick) {
            h.tick.setImageResource(if (m!!.read) R.drawable.ic_tick_double else R.drawable.ic_tick)
            h.tick.imageTintList = android.content.res.ColorStateList.valueOf(if (m.read) ctx.col(R.color.accent) else ctx.col(R.color.text2))
        }
        val unread = if (c.blocked) 0 else c.messages.count { !it.outgoing && !it.read && !it.service && (it.cloudId != null || c.ownerUid == Bot.ID) }
        h.badge.visibility = if (unread > 0) View.VISIBLE else View.GONE
        if (unread > 0) h.badge.text = if (unread > 99) "99+" else unread.toString()
        h.pin.visibility = if (c.pinned && unread == 0) View.VISIBLE else View.GONE
        if (c.pinned) {
            h.row.setBackgroundColor(ctx.col(R.color.pinned_bg))
        } else {
            val tv = TypedValue()
            ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
            h.row.setBackgroundResource(tv.resourceId)
        }
        h.itemView.setOnClickListener { onClick(c) }
        h.itemView.setOnLongClickListener { onLong(c); true }
    }
}

class MessageAdapter(
    private val chat: Chat,
    private val selecting: () -> Boolean,
    private val isSelected: (Message) -> Boolean,
    private val onToggle: (Message) -> Unit,
    private val onLong: (Message, View) -> Unit,
    private val onQuote: (Int) -> Unit
) : RecyclerView.Adapter<MessageAdapter.VH>() {
    private fun longPress(m: Message, anchor: View) {
        if (selecting()) onToggle(m) else onLong(m, anchor)
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val bubble: LinearLayout = v.findViewById(R.id.bubble)
        val sender: TextView = v.findViewById(R.id.sender)
        val quote: TextView = v.findViewById(R.id.quote)
        val image: ImageView = v.findViewById(R.id.image)
        val fileBox: LinearLayout = v.findViewById(R.id.fileBox)
        val fileIcon: ImageView = v.findViewById(R.id.fileIcon)
        val fileName: TextView = v.findViewById(R.id.fileName)
        val fileInfo: TextView = v.findViewById(R.id.fileInfo)
        val wave: WaveView = v.findViewById(R.id.wave)
        val packBox: LinearLayout = v.findViewById(R.id.packBox)
        val packTitle: TextView = v.findViewById(R.id.packTitle)
        val packCount: TextView = v.findViewById(R.id.packCount)
        val packThumbs: LinearLayout = v.findViewById(R.id.packThumbs)
        val packAdd: TextView = v.findViewById(R.id.packAdd)
        val text: TextView = v.findViewById(R.id.text)
        val preview: TextView = v.findViewById(R.id.preview)
        val time: TextView = v.findViewById(R.id.time)
        val service: TextView = v.findViewById(R.id.service)
    }

    override fun onCreateViewHolder(p: ViewGroup, t: Int) =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_message, p, false))

    override fun onViewRecycled(h: VH) {
        GifLoader.stop(h.image)
        super.onViewRecycled(h)
    }

    /** Moves the played part of the bars of the track that is playing (called every half second). */
    fun refreshProgress(rv: RecyclerView) {
        val p = Player.playingPath ?: return
        val idx = chat.messages.indexOfFirst { it.path == p }
        if (idx < 0) return
        val h = rv.findViewHolderForAdapterPosition(idx) as? VH ?: return
        val d = Player.duration
        h.wave.progress = if (d > 0) Player.position.toFloat() / d else 0f
    }

    override fun getItemCount() = chat.messages.size

    override fun onBindViewHolder(h: VH, i: Int) {
        val m = chat.messages[i]
        val ctx = h.itemView.context
        h.itemView.setBackgroundColor(if (isSelected(m)) 0x332481CC else 0)
        if (m.service) {
            h.bubble.visibility = View.GONE
            h.service.visibility = View.VISIBLE
            h.service.text = m.text
            return
        }
        h.service.visibility = View.GONE
        h.bubble.visibility = View.VISIBLE
        val isChannel = chat.type == ChatType.CHANNEL
        val mine = m.outgoing && !isChannel

        // A tap toggles the selection while selecting, otherwise it runs the item's own action.
        fun act(action: () -> Unit): View.OnClickListener =
            View.OnClickListener { if (selecting()) onToggle(m) else action() }

        h.quote.visibility = View.GONE
        if (m.replyTo != 0) {
            val o = chat.messages.firstOrNull { it.id == m.replyTo }
            val q = SpannableStringBuilder()
            if (o != null) {
                val who = if (o.outgoing) Repo.viewerName(chat) else (o.sender ?: chatTitle(chat))
                val s0 = q.length
                q.append(who).append("\n")
                q.setSpan(ForegroundColorSpan(ctx.col(R.color.accent)), s0, q.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                q.setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), s0, q.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                q.append(previewOf(ctx, o, null))
            } else q.append(tr("Deleted message"))
            h.quote.text = q
            h.quote.visibility = View.VISIBLE
            h.quote.setOnClickListener { if (selecting()) onToggle(m) else onQuote(m.replyTo) }
        }
        h.text.visibility = View.VISIBLE
        h.text.textSize = Repo.profile.textSize.toFloat()
        h.text.maxWidth = (ctx.resources.displayMetrics.density * 280).toInt()
        h.text.text = m.text
        h.text.text = EmojiFont.spanned(h.text.context, h.text.text)
        h.image.visibility = View.GONE
        GifLoader.stop(h.image)
        h.image.setOnClickListener(null)
        h.image.isClickable = false
        h.image.layoutParams.width = ctx.dp(240)
        h.image.layoutParams.height = WRAP
        h.fileBox.visibility = View.GONE
        h.wave.visibility = View.GONE
        h.packBox.visibility = View.GONE
        h.preview.visibility = View.GONE

        val lp = h.bubble.layoutParams as FrameLayout.LayoutParams
        lp.gravity = if (mine) Gravity.END else Gravity.START
        h.bubble.layoutParams = lp
        h.bubble.background = bubbleDrawable(ctx, mine)

        when (m.kind) {
            MsgKind.IMAGE -> {
                val bmp = m.path?.let { Pics.load(it) }
                if (bmp != null) {
                    h.image.setImageBitmap(bmp)
                    h.image.visibility = View.VISIBLE
                    h.image.setOnClickListener(act {
                        ctx.startActivity(Intent(ctx, ImageViewerActivity::class.java)
                            .putExtra("chat", chat.id).putExtra("msg", m.id))
                    })
                    h.image.setOnLongClickListener { longPress(m, h.bubble); true }
                    if (m.text.isBlank()) h.text.visibility = View.GONE
                } else {
                    h.text.text = tr("[photo unavailable] ") + m.text
                }
            }
            MsgKind.VIDEO -> {
                val path = m.path
                val ok = Repo.isMedia(path)
                val thumb = if (ok) Thumbs.get(path!!) {
                    val pos = chat.messages.indexOf(m)
                    if (pos >= 0) notifyItemChanged(pos)
                } else null
                h.image.visibility = View.VISIBLE
                if (thumb != null) h.image.setImageBitmap(thumb)
                else {
                    h.image.setImageDrawable(android.graphics.drawable.ColorDrawable(0xFF263238.toInt()))
                    h.image.layoutParams.height = ctx.dp(150)
                }
                h.text.text = tr("Video") + " " + m.text
                h.image.setOnClickListener(act {
                    if (ok) ctx.startActivity(Intent(ctx, VideoActivity::class.java).putExtra("path", path))
                })
                h.image.setOnLongClickListener { longPress(m, h.bubble); true }
            }
            MsgKind.STICKER -> {
                h.text.textSize = 64f
                h.bubble.setBackgroundResource(0)
            }
            MsgKind.GIF -> {
                h.bubble.setBackgroundResource(0)
                h.text.visibility = View.GONE
                h.image.visibility = View.VISIBLE
                h.image.layoutParams.width = ctx.dp(220)
                h.image.layoutParams.height = ctx.dp(165)
                if (Repo.isMedia(m.path)) GifLoader.loadFile(ctx, m.path!!, h.image)
                h.image.setOnClickListener(act { })
                h.image.setOnLongClickListener { longPress(m, h.bubble); true }
            }
            MsgKind.STICKER_IMG -> {
                h.bubble.setBackgroundResource(0)
                h.text.visibility = View.GONE
                val bmp = m.path?.let { Pics.load(it, 512) }
                if (bmp != null) {
                    h.image.setImageBitmap(bmp)
                    h.image.visibility = View.VISIBLE
                    h.image.layoutParams.width = ctx.dp(150)
                    h.image.setOnClickListener(act {
                        (ctx as? androidx.appcompat.app.AppCompatActivity)?.let { a -> m.path?.let { Stickers.addToPack(a, it) } }
                    })
                    h.image.setOnLongClickListener { longPress(m, h.bubble); true }
                }
            }
            MsgKind.PACK -> {
                h.text.visibility = View.GONE
                h.packBox.visibility = View.VISIBLE
                val paths = (m.extra ?: "").split('\n').drop(1)
                h.packTitle.text = tr("Sticker pack") + ": " + m.text
                h.packCount.text = paths.size.toString() + " " + tr("stickers")
                h.packThumbs.removeAllViews()
                paths.take(4).forEach { p ->
                    val iv = ImageView(ctx)
                    iv.setImageBitmap(Pics.load(p, 128))
                    h.packThumbs.addView(iv, LinearLayout.LayoutParams(ctx.dp(56), ctx.dp(56)).apply { marginEnd = ctx.dp(4) })
                }
                h.packAdd.text = tr("ADD STICKERS")
                h.packAdd.setOnClickListener(act { Stickers.takePack(ctx, m) })
            }
            MsgKind.FILE, MsgKind.AUDIO, MsgKind.VOICE -> {
                h.text.visibility = View.GONE
                h.fileBox.visibility = View.VISIBLE
                val path = m.path
                val ok = Repo.isMedia(path)
                val playing = path != null && Player.playingPath == path && Player.isPlaying
                h.fileIcon.setImageResource(
                    if (m.kind == MsgKind.FILE) R.drawable.ic_file
                    else if (playing) R.drawable.ic_pause else R.drawable.ic_play
                )
                val title = if (m.kind == MsgKind.VOICE) tr("Voice message") else m.text
                h.fileName.text = title
                val size = if (ok) android.text.format.Formatter.formatShortFileSize(ctx, java.io.File(path!!).length()) else tr("unavailable")
                h.fileInfo.text = (if (m.kind == MsgKind.VOICE) m.text + "  " else "") + size
                h.fileBox.setOnClickListener(act {
                    if (ok) { if (m.kind == MsgKind.FILE) openFile(ctx, path!!) else Player.play(ctx, path!!, title) }
                })
                if (m.kind != MsgKind.FILE) {
                    h.wave.visibility = View.VISIBLE
                    h.wave.bars = WaveView.parse(m.extra) ?: WaveView.seeded((path ?: "").hashCode())
                    val cur = path != null && Player.playingPath == path
                    val dur = Player.duration
                    h.wave.progress = if (cur && dur > 0) Player.position.toFloat() / dur else 0f
                    h.wave.setOnClickListener(act {
                        if (ok) { if (cur) Player.seek(h.wave.lastFraction()) else Player.play(ctx, path!!, title) }
                    })
                    h.wave.setOnLongClickListener { longPress(m, h.bubble); true }
                }
            }
            MsgKind.TEXT -> {
                Linkify.addLinks(h.text, Linkify.WEB_URLS)
                Linkify.addLinks(h.text, java.util.regex.Pattern.compile("rivgram://\\+?[A-Za-z0-9_]+"), null)
                if (Repo.previewsOn(chat)) {
                    val mt = Patterns.WEB_URL.matcher(m.text)
                    if (mt.find()) {
                        val url = mt.group()
                        val full = if (url.startsWith("http")) url else "https://$url"
                        val host = Uri.parse(full).host ?: url
                        h.preview.visibility = View.VISIBLE
                        h.preview.text = host + "\n" + full
                        h.preview.setOnClickListener(act {
                            try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(full))) } catch (e: Exception) { }
                        })
                    }
                }
            }
        }

        val showSender = (chat.type == ChatType.GROUP && !m.outgoing && m.sender != null) ||
            (isChannel && chat.signMessages && m.sender != null)
        if (m.fwd != null) {
            h.sender.visibility = View.VISIBLE
            h.sender.text = tr("Forwarded from") + " " + m.fwd
        } else {
            h.sender.visibility = if (showSender) View.VISIBLE else View.GONE
            h.sender.text = m.sender ?: ""
        }
        val meta = SpannableStringBuilder()
        val g = ctx.col(R.color.text2)
        if (m.pinned) meta.icon(ctx, R.drawable.ic_pin, g, 12).append(" ")
        if (m.edited) meta.append(tr("edited")).append("  ")
        if (isChannel) meta.icon(ctx, R.drawable.ic_eye, g, 13).append(" ").append(m.views.toString()).append("  ")
        if (m.reaction != null) meta.append(m.reaction).append("  ")
        meta.append(m.time)
        if (m.outgoing && chat.type != ChatType.CHANNEL && chat.type != ChatType.SAVED) {
            meta.append(" ").icon(ctx, if (m.read) R.drawable.ic_tick_double else R.drawable.ic_tick,
                if (m.read) ctx.col(R.color.accent) else g, 16)
        }
        h.time.text = EmojiFont.spanned(ctx, meta)
        // Long press starts selecting (like Telegram); the same press on a selected message deselects it.
        h.bubble.setOnClickListener { if (selecting()) onToggle(m) }
        h.bubble.setOnLongClickListener { longPress(m, h.bubble); true }
        h.text.setOnClickListener { if (selecting()) onToggle(m) }
        h.text.setOnLongClickListener { longPress(m, h.bubble); true }
        h.fileBox.setOnLongClickListener { longPress(m, h.bubble); true }
        h.packBox.setOnLongClickListener { longPress(m, h.bubble); true }
    }
}

data class MenuEntry(val icon: Int, val title: String, val action: () -> Unit)

class MenuAdapter(private val items: List<MenuEntry>) : RecyclerView.Adapter<MenuAdapter.VH>() {
    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.icon)
        val title: TextView = v.findViewById(R.id.title)
    }

    override fun onCreateViewHolder(p: ViewGroup, t: Int) =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_menu, p, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, i: Int) {
        val e = items[i]
        h.icon.setImageResource(e.icon)
        h.title.text = e.title
        h.itemView.setOnClickListener { e.action() }
    }
}
