#!/usr/bin/env python3
"""Generates all game audio as 16-bit mono WAV files (pure stdlib, no downloads).

Output: app/src/main/res/raw/{stab,shot,gem,win,lose,bgm}.wav
Run:    python3 android/tools/make_sounds.py
"""
import math
import os
import random
import struct
import wave

RATE = 22050
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw")


def write_wav(name, samples):
    path = os.path.join(OUT, name + ".wav")
    peak = max(1e-9, max(abs(s) for s in samples))
    scale = 0.9 / peak if peak > 0.9 else 1.0
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        frames = b"".join(struct.pack("<h", int(max(-1, min(1, s * scale)) * 32767)) for s in samples)
        w.writeframes(frames)
    print("wrote", path, len(samples) / RATE, "s")


def tone(freq, t, kind="sine"):
    p = freq * t
    if kind == "square":
        return 1.0 if (p % 1.0) < 0.5 else -1.0
    if kind == "saw":
        return 2.0 * (p % 1.0) - 1.0
    if kind == "tri":
        return 4.0 * abs((p % 1.0) - 0.5) - 1.0
    return math.sin(2 * math.pi * p)


def n_of(sec):
    return int(sec * RATE)


def stab():
    rnd = random.Random(1)
    out = []
    for i in range(n_of(0.22)):
        t = i / RATE
        noise = rnd.uniform(-1, 1) * math.exp(-t * 60)
        thump = tone(160 * math.exp(-t * 8) + 50, t) * math.exp(-t * 14)
        out.append(0.7 * noise + 0.8 * thump)
    write_wav("stab", out)


def shot():
    rnd = random.Random(2)
    out = []
    for i in range(n_of(0.30)):
        t = i / RATE
        crack = rnd.uniform(-1, 1) * math.exp(-t * 30)
        tick = tone(900 * math.exp(-t * 20) + 200, t, "square") * math.exp(-t * 40) * 0.3
        out.append(0.9 * crack + tick)
    write_wav("shot", out)


def gem():
    out = []
    notes = [(988, 0.09), (1319, 0.22)]
    for freq, dur in notes:
        for i in range(n_of(dur)):
            t = i / RATE
            env = min(1.0, t * 300) * math.exp(-t * 10)
            out.append(0.5 * tone(freq, t) * env + 0.2 * tone(freq * 2, t) * env)
    write_wav("gem", out)


def win():
    out = []
    for freq in [523.25, 659.25, 783.99, 1046.5]:
        for i in range(n_of(0.14)):
            t = i / RATE
            env = min(1.0, t * 200) * math.exp(-t * 6)
            out.append(0.5 * tone(freq, t, "tri") * env)
    for i in range(n_of(0.5)):
        t = i / RATE
        env = min(1.0, t * 200) * math.exp(-t * 5)
        out.append(0.5 * (tone(1046.5, t) + tone(1318.5, t)) * 0.5 * env)
    write_wav("win", out)


def lose():
    out = []
    dur = 0.9
    for i in range(n_of(dur)):
        t = i / RATE
        f = 420 * (1 - t / dur) + 90
        env = min(1.0, t * 100) * (1 - t / dur)
        out.append(0.45 * tone(f, t, "saw") * env)
    write_wav("lose", out)


def bgm():
    """8-second seamless loop: 120 BPM, 16 beats, Am - F - C - G (2 s each)."""
    total = n_of(8.0)
    beat = 0.5
    chords = [
        (110.00, [220.00, 261.63, 329.63]),   # Am
        (87.31, [174.61, 220.00, 261.63]),    # F
        (130.81, [261.63, 329.63, 392.00]),   # C
        (98.00, [196.00, 246.94, 293.66]),    # G
    ]
    rnd = random.Random(7)
    out = [0.0] * total
    for i in range(total):
        t = i / RATE
        chord_idx = int(t / 2.0) % 4
        root, tones = chords[chord_idx]
        # Bass on quarter notes
        bt = (t % beat) / beat
        bass_env = math.exp(-bt * 4)
        v = 0.35 * tone(root, t, "tri") * bass_env
        # Arpeggio on eighth notes
        eighth = t / (beat / 2)
        step = int(eighth) % 3
        at = (t % (beat / 2)) / (beat / 2)
        arp_env = math.exp(-at * 5)
        freq = tones[step] * (2 if int(eighth) % 2 else 1)
        v += 0.18 * tone(freq, t, "sine") * arp_env
        # Soft hat on offbeats
        ht = (t % (beat / 2)) / (beat / 2)
        if ht < 0.08 and int(eighth) % 2 == 1:
            v += 0.08 * rnd.uniform(-1, 1) * math.exp(-ht * 60)
        out[i] = v
    # Fade the loop edges a touch so it is click-free.
    fade = n_of(0.01)
    for i in range(fade):
        out[i] *= i / fade
        out[total - 1 - i] *= i / fade
    write_wav("bgm", out)


def freeze():
    out = []
    for i in range(n_of(0.6)):
        t = i / RATE
        f = 2400 * math.exp(-t * 4) + 300
        env = min(1.0, t * 200) * math.exp(-t * 3)
        out.append(0.4 * tone(f, t, "tri") * env)
    write_wav("freeze", out)


def boom():
    rnd = random.Random(9)
    out = []
    for i in range(n_of(0.6)):
        t = i / RATE
        rumble = tone(70 * math.exp(-t * 3) + 30, t) * math.exp(-t * 5)
        noise = rnd.uniform(-1, 1) * math.exp(-t * 9)
        out.append(0.8 * rumble + 0.6 * noise)
    write_wav("boom", out)


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    stab()
    shot()
    gem()
    win()
    lose()
    bgm()
    freeze()
    boom()
