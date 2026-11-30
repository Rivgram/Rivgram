package com.rivgram.app

import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory

/** The profile of the official bot (2023 look): logo, verified mark, description. You cannot write to it. */
class BotInfoActivity : BaseActivity() {
    override val screenTitle: String get() = ""

    override fun render() {
        content.setBackgroundColor(col(R.color.screen_bg))
        val bot = Bot.ensure()
        val av = ImageView(this)
        Bot.logo(this)?.let {
            val d = RoundedBitmapDrawableFactory.create(resources, it)
            d.isCircular = true
            av.setImageDrawable(d)
        }
        val mute = QuickAction(if (bot.notifications) R.drawable.ic_bell_off else R.drawable.ic_o_bell,
            if (bot.notifications) tr("Mute") else tr("Unmute")) {
            bot.notifications = !bot.notifications
            Repo.save()
            content.removeAllViews()
            render()
        }
        content.addView(profile2023(av, "Rivgram", tr("bot"), false, true, listOf(mute)), LinearLayout.LayoutParams(MATCH, WRAP))
        val about = content.card()
        about.header(tr("About"))
        about.block(tr("Official Rivgram notifications: security alerts, spam warnings and news. You cannot write to this chat."))
        val facts = content.card()
        facts.row(tr("Verified"), tr("Official Rivgram account"), R.drawable.ic_verified) { }
        facts.divider()
        facts.row(tr("Notifications"), if (bot.notifications) tr("On") else tr("Off"), R.drawable.ic_o_bell) { }
        content.gap(40)
    }
}
