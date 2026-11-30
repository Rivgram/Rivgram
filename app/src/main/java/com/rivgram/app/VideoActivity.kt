package com.rivgram.app

import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.appcompat.app.AppCompatActivity

/** Full-screen video player (beta). */
class VideoActivity : AppCompatActivity() {
    private lateinit var video: VideoView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra("path")
        if (!Repo.isMedia(path)) { finish(); return }
        Player.stop()
        val root = FrameLayout(this)
        root.setBackgroundColor(0xFF000000.toInt())
        video = VideoView(this)
        root.addView(video, FrameLayout.LayoutParams(MATCH, MATCH, Gravity.CENTER))
        val back = ImageButton(this)
        back.setImageResource(R.drawable.ic_back)
        back.setColorFilter(0xFFFFFFFF.toInt())
        back.background = null
        back.setOnClickListener { finish() }
        root.addView(back, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.START).apply { setMargins(dp(8), dp(24), 0, 0) })
        val label = tv(tr("Video") + " (beta)", 13f, 0xCCFFFFFF.toInt())
        root.addView(label, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END).apply { setMargins(0, dp(36), dp(16), 0) })
        setContentView(root)
        val mc = MediaController(this)
        mc.setAnchorView(video)
        video.setMediaController(mc)
        video.setVideoPath(path)
        video.setOnPreparedListener { it.start() }
        video.setOnErrorListener { _, _, _ ->
            snack(this, tr("This video cannot be played"))
            finish()
            true
        }
    }

    override fun onPause() {
        if (::video.isInitialized) video.pause()
        super.onPause()
    }
}
