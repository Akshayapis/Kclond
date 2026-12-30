package com.shadowstrike.survival;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;

import java.util.concurrent.atomic.AtomicInteger;

/** Tiny procedural sound engine; no network or copyrighted audio files are used. */
public final class SoundManager {
    private final Context context;
    private final AtomicInteger active = new AtomicInteger();
    private volatile int volume = 65;

    public SoundManager(Context context) { this.context = context.getApplicationContext(); }
    public void setVolume(int volume) { this.volume = Math.max(0, Math.min(100, volume)); }

    public void play(String event) {
        if (event == null || event.isEmpty() || volume <= 0 || active.get() >= 5) return;
        active.incrementAndGet();
        new Thread(() -> {
            AudioTrack track = null;
            try {
                int pitch = 180;
                float duration = .12f;
                boolean noise = event.startsWith("shot") || event.equals("explosion") || event.equals("enemyShot");
                if (event.startsWith("shot_")) {
                    int index = Integer.parseInt(event.substring(5));
                    if (index >= 0 && index < GameData.WEAPONS.length) pitch = GameData.WEAPONS[index].soundPitch;
                    duration = .10f + (index % 3) * .025f;
                } else if (event.equals("explosion")) { pitch = 65; duration = .55f; noise = true; }
                else if (event.equals("reload") || event.equals("switch")) { pitch = 420; duration = .16f; }
                else if (event.equals("pickup")) { pitch = 660; duration = .18f; }
                else if (event.equals("victory")) { pitch = 520; duration = .65f; }
                else if (event.equals("defeat") || event.equals("hurt")) { pitch = 110; duration = .35f; }
                else if (event.equals("vehicle")) { pitch = 95; duration = .30f; noise = true; }
                int samples = Math.max(1, (int) (22050 * duration));
                short[] pcm = new short[samples];
                java.util.Random random = new java.util.Random(event.hashCode());
                for (int i = 0; i < samples; i++) {
                    float t = (float) i / 22050f;
                    float envelope = (float) Math.exp(-t * (noise ? 10f : 18f));
                    float wave = noise ? (random.nextFloat() * 2f - 1f) * .75f + (float) Math.sin(t * pitch * 6.28) * .25f
                            : (float) Math.sin(t * pitch * 6.28) * .65f + (float) Math.sin(t * pitch * 12.56) * .20f;
                    pcm[i] = (short) (wave * envelope * 24000 * volume / 100f);
                }
                int min = AudioTrack.getMinBufferSize(22050, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                track = new AudioTrack(AudioManager.STREAM_MUSIC, 22050, AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT, Math.max(min, samples * 2), AudioTrack.MODE_STATIC);
                track.write(pcm, 0, samples);
                track.play();
                Thread.sleep((long) (duration * 1000) + 30);
            } catch (Exception ignored) {
                // Audio is optional on devices without an available output stream.
            } finally {
                if (track != null) track.release();
                active.decrementAndGet();
            }
        }, "shadow-strike-audio").start();
    }

    public void release() { active.set(0); }
}
