package com.rivgram.app

import android.content.Intent
import androidx.appcompat.app.AlertDialog

class PrivacyActivity : BaseActivity() {
    override val screenTitle: String get() = tr("Privacy and Security")
    private val who = arrayOf("Everybody", "My contacts", "Nobody")

    override fun render() {
        val p = Repo.profile
        content.header(tr("Privacy"))
        content.row(tr("Last seen and online"), tr(p.lastSeen), R.drawable.ic_person) {
            choose(tr("Who can see my last seen"), who, p.lastSeen) { v -> p.lastSeen = v; again() }
        }
        content.divider()
        content.row(tr("Groups and channels"), tr(p.addToGroups), R.drawable.ic_group) {
            choose(tr("Who can add me to groups"), who, p.addToGroups) { v -> p.addToGroups = v; again() }
        }
        content.note(tr("These choices are saved now. The server will apply them to other users."))
        content.header(tr("Data"))
        content.row(tr("Delete all my data"), icon = R.drawable.ic_delete, titleColor = col(R.color.danger)) {
            Sheet.confirm(this, tr("Delete all chats, photos and profile?"), tr("This cannot be undone."), tr("Delete")) {
                Repo.reset()
                startActivity(Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            }
        }
        content.gap(40)
    }

    private fun again() { content.removeAllViews(); render() }
}
