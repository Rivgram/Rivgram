package com.rivgram.app

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Repo.load(filesDir)
        EmojiFont.install(this)
        Thread { GifLoader.trim(this) }.start()
        Themes.load(this)
        if (getSharedPreferences("prefs", MODE_PRIVATE).getBoolean("welcomed", false)) Cloud.start(this)
    }
}
