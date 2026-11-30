package com.rivgram.app

import android.text.format.Formatter
import androidx.appcompat.app.AlertDialog
import java.io.File

class DataStorageActivity : BaseActivity() {
    override val screenTitle: String get() = tr("Data and Storage")

    /** Files that must stay: profile photo, wallpaper and chat photos. */
    private fun keepSet(): Set<String> {
        val keep = HashSet<String>()
        Repo.profile.avatarPath?.let { keep.add(it) }
        Repo.profile.bgImage?.let { keep.add(it) }
        Repo.chats.forEach { c -> c.avatarPath?.let { keep.add(it) } }
        Repo.packs.forEach { p -> keep.addAll(p.items) }
        return keep
    }

    override fun render() {
        val files = Repo.mediaDir?.listFiles() ?: emptyArray<File>()
        val keep = keepSet()
        var mediaBytes = 0L
        var mediaCount = 0
        for (f in files) {
            if (f.absolutePath in keep) continue
            mediaBytes += f.length()
            mediaCount++
        }
        val stateBytes = File(filesDir, "state.json").length()

        content.header(tr("Disk usage"))
        content.infoRow(Formatter.formatFileSize(this, mediaBytes), tr("Photos, files and voice messages") + " (" + mediaCount + ")")
        content.divider()
        content.infoRow(Formatter.formatFileSize(this, stateBytes), tr("Chats and settings"))
        content.divider()
        content.infoRow(Formatter.formatFileSize(this, GifLoader.cacheSize(this)), tr("GIF cache"))
        content.gap()
        content.row(tr("Clear GIF cache"), null, R.drawable.ic_delete) {
            GifLoader.clear(this)
            content.removeAllViews(); render()
        }
        content.divider()
        content.row(tr("Delete all media"), null, R.drawable.ic_delete, titleColor = col(R.color.danger)) {
            if (mediaCount == 0) return@row
            Sheet.confirm(this, tr("Delete all media?"),
                tr("Photos, files and voice messages in chats will be removed from this phone."), tr("Delete")) {
                for (f in files) if (f.absolutePath !in keep) f.delete()
                content.removeAllViews(); render()
            }
        }
        content.note(tr("Profile photo, wallpaper and chat photos are kept."))
    }
}
