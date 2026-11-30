package com.rivgram.app

import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog

class SettingsActivity : BaseActivity() {
    override val screenTitle: String get() = ""

    private val pickAvatar = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) saveAvatar(uri)
    }

    private fun reload() { content.removeAllViews(); render() }

    override fun onPause() {
        Thread { Cloud.pushProfile() }.start()
        super.onPause()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.settings, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.findItem(R.id.action_edit_name)?.title = tr("Edit profile")
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_edit_name) {
            startActivity(Intent(this, EditProfileActivity::class.java))
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun saveAvatar(uri: Uri) {
        Thread {
            val f = copyUriToMedia(this, uri, "jpg", 25L * 1024 * 1024)
            runOnUiThread {
                if (isFinishing) { f?.delete(); return@runOnUiThread }
                if (f == null) {
                    snack(this, tr("Could not load the photo"))
                    return@runOnUiThread
                }
                Repo.deleteMedia(Repo.profile.avatarPath)
                Repo.profile.avatarPath = f.absolutePath
                Repo.save()
                reload()
            }
        }.start()
    }

    private fun photoSheet() {
        val items = mutableListOf(Sheet.Item(tr("Choose from gallery"), R.drawable.ic_image) { pickAvatar.launch("image/*") })
        if (Repo.isMedia(Repo.profile.avatarPath)) {
            items.add(Sheet.Item(tr("Remove photo"), R.drawable.ic_delete, true) {
                Repo.deleteMedia(Repo.profile.avatarPath)
                Repo.profile.avatarPath = null
                Repo.save()
                reload()
            })
        }
        Sheet.show(this, tr("Profile photo"), items)
    }

    override fun render() {
        val p = Repo.profile
        content.setBackgroundColor(col(R.color.screen_bg))
        val line = listOf(p.phone, if (p.username.isNotBlank()) "@" + p.username else "").filter { it.isNotBlank() }.joinToString("  \u2022  ")
        val actions = listOf(
            QuickAction(R.drawable.ic_camera, tr("Set photo")) { photoSheet() },
            QuickAction(R.drawable.ic_edit, tr("Edit")) { startActivity(Intent(this, EditProfileActivity::class.java)) },
            QuickAction(R.drawable.ic_arrow_forward_gray, tr("Share")) {
                val text = if (p.username.isNotBlank()) "@" + p.username else p.name
                (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("me", text))
                snack(this, tr("Copied"))
            }
        )
        content.addView(profile2023(meAvatar(96), p.name, line, false, false, actions), LinearLayout.LayoutParams(MATCH, WRAP))

        val acc = content.card()
        acc.header(tr("Account"))
        acc.infoRow(p.name, tr("Name")) {
            Sheet.edit(this, tr("Name"), p.name, 64, null, false, { v ->
                if (v.isEmpty()) tr("Name can't be empty") else null
            }) { v -> Repo.renameMe(v); Repo.save(); Thread { Cloud.pushProfile() }.start(); reload() }
        }
        acc.divider()
        acc.infoRow(if (p.username.isBlank()) "" else "@" + p.username, tr("Username")) {
            Sheet.edit(this, tr("Username"), p.username, 33, "username", false, { v ->
                val u = v.removePrefix("@").lowercase()
                if (u.isEmpty() || Regex("[a-z][a-z0-9_]{4,31}").matches(u)) null else tr("5-32 letters, digits or _, starting with a letter")
            }) { v ->
                val u = v.removePrefix("@").lowercase()
                if (u == p.username) return@edit
                Cloud.usernameTaken(u) { taken ->
                    if (taken) snack(this, tr("This username is already taken"))
                    else { p.username = u; Repo.save(); Thread { Cloud.pushProfile() }.start(); reload() }
                }
            }
        }
        acc.divider()
        acc.infoRow(p.phone, tr("Phone number"))
        acc.divider()
        acc.infoRow(p.bio, tr("Bio")) {
            Sheet.edit(this, tr("Bio"), p.bio, 140, null, true, null) { v -> p.bio = v; Repo.save(); Thread { Cloud.pushProfile() }.start(); reload() }
        }

        val set = content.card()
        set.header(tr("Settings"))
        set.row(tr("Notifications and Sounds"), null, R.drawable.ic_o_bell) { startActivity(Intent(this, NotificationsActivity::class.java)) }
        set.row(tr("Privacy and Security"), null, R.drawable.ic_o_lock) { startActivity(Intent(this, PrivacyActivity::class.java)) }
        set.row(tr("Data and Storage"), null, R.drawable.ic_o_pie) { startActivity(Intent(this, DataStorageActivity::class.java)) }
        set.row(tr("Chat Settings"), null, R.drawable.ic_o_chat) { startActivity(Intent(this, ChatSettingsActivity::class.java)) }
        set.row(tr("Stickers"), null, R.drawable.ic_emoji) { startActivity(Intent(this, StickersActivity::class.java)) }
        set.row(tr("Language"), null, R.drawable.ic_o_globe) { startActivity(Intent(this, LanguageActivity::class.java)) }

        val about = content.card()
        about.header(tr("About"))
        about.row(tr("Check for updates"), Updater.versionLabel(this), R.drawable.ic_arrow_forward_gray) { Updater.checkAndShow(this) }
        about.divider()
        about.infoRow(Cloud.statusText(), tr("Server")) { Cloud.retry(applicationContext); reload() }
        about.divider()
        about.infoRow(Cloud.me ?: "-", tr("Account ID (tap to copy)")) {
            val id = Cloud.me
            if (id != null) {
                (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("id", id))
                snack(this, tr("Copied"))
            }
        }
        val footer = tv("Rivgram " + Updater.versionLabel(this), 13f, col(R.color.text2))
        footer.gravity = Gravity.CENTER
        footer.setPadding(0, dp(18), 0, dp(24))
        content.addView(footer, LinearLayout.LayoutParams(MATCH, WRAP))
    }
}
