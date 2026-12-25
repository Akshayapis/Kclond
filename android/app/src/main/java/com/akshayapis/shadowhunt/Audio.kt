package com.akshayapis.shadowhunt

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool

/** Sound effects (SoundPool) and looping background music (MediaPlayer). */
class Audio(private val ctx: Context) {

    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(8)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val ids = HashMap<String, Int>()
    private var bgm: MediaPlayer? = null

    var enabled = true
        private set

    init {
        val map = mapOf(
            "stab" to R.raw.stab,
            "shot" to R.raw.shot,
            "gem" to R.raw.gem,
            "win" to R.raw.win,
            "lose" to R.raw.lose,
            "freeze" to R.raw.freeze,
            "boom" to R.raw.boom
        )
        for ((name, res) in map) ids[name] = pool.load(ctx, res, 1)
    }

    fun play(name: String) {
        if (!enabled) return
        ids[name]?.let { pool.play(it, 0.9f, 0.9f, 1, 0, 1f) }
    }

    /** Toggles all sound. Returns the new state. */
    fun toggle(): Boolean {
        enabled = !enabled
        if (enabled) resumeBgm() else pauseBgm()
        return enabled
    }

    fun resumeBgm() {
        if (!enabled) return
        if (bgm == null) {
            bgm = MediaPlayer.create(ctx, R.raw.bgm)?.apply {
                isLooping = true
                setVolume(0.3f, 0.3f)
            }
        }
        bgm?.start()
    }

    fun pauseBgm() {
        bgm?.let { if (it.isPlaying) it.pause() }
    }

    fun release() {
        pool.release()
        bgm?.release()
        bgm = null
    }
}
