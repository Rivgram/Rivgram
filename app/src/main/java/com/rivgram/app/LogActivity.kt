package com.rivgram.app

import android.os.Bundle

class LogActivity : BaseActivity() {
    private lateinit var chat: Chat
    override val screenTitle: String get() = tr("Recent actions")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        chat = Repo.find(intent.getIntExtra("id", 0)) ?: run { finish(); return }
    }

    override fun render() {
        if (chat.log.isEmpty()) content.block(tr("No actions yet"), 15f, col(R.color.text2))
        chat.log.forEachIndexed { i, s ->
            if (i > 0) content.divider()
            content.block(s, 15f)
        }
    }
}
