package com.akshayapis.shadowhunt

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.WindowManager

class MainActivity : Activity() {

    private lateinit var audio: Audio
    private lateinit var game: GameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        audio = Audio(this)
        game = GameView(this, audio)
        setContentView(game)
    }

    override fun onResume() {
        super.onResume()
        hideSystemUi()
        audio.resumeBgm()
    }

    override fun onPause() {
        super.onPause()
        audio.pauseBgm()
    }

    override fun onDestroy() {
        super.onDestroy()
        audio.release()
    }

    @Suppress("DEPRECATION")
    private fun hideSystemUi() {
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }
}
