#!/usr/bin/env python3
"""Generates CoinPulse's alert sounds (original, synthesized from scratch, no samples).

Each sound starts with a soft heartbeat "thump" (the Pulse in CoinPulse), then a short chime:
  pulse_up.wav    - rising two-note chime   (price went above your line)
  pulse_down.wav  - falling two-note chime  (price went below your line)
  pulse_big.wav   - quick racing arpeggio   (big move in a short time)

Usage:  python3 tools/make_sounds.py      (writes into app/src/main/res/raw/)
Note: Android locks a notification channel's sound once created. If you change these after
release, bump the channel ids in Notifier.kt (e.g. alert_up_v1 -> alert_up_v2).
"""
import math
import os
import struct
import wave

RATE = 44100
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw")


def silence(seconds):
    return [0.0] * int(RATE * seconds)


def mix(buf, start, samples, gain=1.0):
    i0 = int(start * RATE)
    need = i0 + len(samples)
    if len(buf) < need:
        buf.extend([0.0] * (need - len(buf)))
    for i, s in enumerate(samples):
        buf[i0 + i] += s * gain


def thump(freq=58.0, length=0.16):
    """A soft low heartbeat: a sine whose pitch drops a little, with a fast decay."""
    n = int(RATE * length)
    out, phase = [], 0.0
    for i in range(n):
        t = i / RATE
        f = freq * (1.35 - 0.35 * min(1.0, t / 0.05))
        phase += 2 * math.pi * f / RATE
        attack = min(1.0, t / 0.004)
        out.append(math.sin(phase) * attack * math.exp(-t * 28))
    return out


def chime(freq, length=0.45, decay=7.5):
    """A bell-like note: fundamental plus soft overtones, quick attack, smooth decay."""
    partials = [(1.0, 1.0), (2.0, 0.28), (3.0, 0.10), (4.2, 0.05)]
    n = int(RATE * length)
    out = []
    for i in range(n):
        t = i / RATE
        attack = min(1.0, t / 0.006)
        env = attack * math.exp(-t * decay)
        s = sum(a * math.sin(2 * math.pi * freq * m * t) * math.exp(-t * decay * (m - 1) * 0.6) for m, a in partials)
        out.append(s * env)
    return out


def finish(buf, name, peak_db=-3.0):
    tail = int(RATE * 0.02)  # fade the last 20 ms to avoid clicks
    for i in range(tail):
        buf[-tail + i] *= 1 - i / tail
    peak = max(abs(s) for s in buf) or 1.0
    scale = (10 ** (peak_db / 20)) / peak
    path = os.path.join(OUT, name)
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, s * scale)) * 32767)) for s in buf))
    print(f"wrote {os.path.relpath(path)}  ({len(buf) / RATE:.2f}s)")


def main():
    os.makedirs(OUT, exist_ok=True)

    # Up: "ba-dum" heartbeat, then G5 -> D6 rising.
    up = silence(0.8)
    mix(up, 0.00, thump(), 0.55)
    mix(up, 0.12, thump(64), 0.8)
    mix(up, 0.10, chime(783.99), 0.55)
    mix(up, 0.24, chime(1174.66, 0.55), 0.6)
    finish(up, "pulse_up.wav")

    # Down: one heavy beat, then B5 -> E5 falling.
    down = silence(0.85)
    mix(down, 0.00, thump(52, 0.22), 0.9)
    mix(down, 0.10, chime(987.77), 0.55)
    mix(down, 0.26, chime(659.25, 0.58, 6.0), 0.65)
    finish(down, "pulse_down.wav")

    # Big move: racing heartbeat, then A5 C#6 E6 A6 run.
    big = silence(0.95)
    for k, t in enumerate([0.0, 0.09, 0.18]):
        mix(big, t, thump(60 + 4 * k, 0.12), 0.6)
    for k, f in enumerate([880.0, 1108.73, 1318.51, 1760.0]):
        mix(big, 0.16 + 0.07 * k, chime(f, 0.5 if k == 3 else 0.3, 8.0), 0.5)
    finish(big, "pulse_big.wav")


if __name__ == "__main__":
    main()
