package com.rivgram.app

class NotificationsActivity : BaseActivity() {
    override val screenTitle: String get() = tr("Notifications and Sounds")

    override fun render() {
        val p = Repo.profile
        if (!androidx.core.app.NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            content.row(tr("Allow notifications"), null, R.drawable.ic_o_bell, titleColor = col(R.color.accent)) {
                val i = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                i.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
                startActivity(i)
            }
            content.note(tr("Notifications are off. Without them the Stop button of the player will not appear in the shade."))
        }
        content.row(tr("Play notification sound"), null, R.drawable.ic_o_bell) { Sfx.play(this) }
        content.gap()
        content.header(tr("Message notifications"))
        content.switchRow(tr("Private chats"), null, p.notifMessages) { p.notifMessages = it }
        content.divider()
        content.switchRow(tr("Groups"), null, p.notifGroups) { p.notifGroups = it }
        content.divider()
        content.switchRow(tr("Channels"), null, p.notifChannels) { p.notifChannels = it }
        content.gap()
        content.header(tr("In-app"))
        content.switchRow(tr("In-app sounds"), null, p.sounds) { p.sounds = it }
        content.divider()
        content.switchRow(tr("In-app vibrate"), null, p.vibrate) { p.vibrate = it }
        content.gap()
        content.header(tr("Connection"))
        content.switchRow(tr("Keep connection when the app is closed"), tr("Messages arrive and notify even when you leave the app. Uses a little battery."), SyncService.enabled(this)) { on ->
            getSharedPreferences("prefs", MODE_PRIVATE).edit().putBoolean("bg_sync", on).apply()
            if (on) SyncService.start(applicationContext) else SyncService.stop(applicationContext)
        }
        content.note(tr("If messages are late, allow the app to run in the background in the phone's battery settings."))
    }
}
