"""Makes the game's sounds from code (CR-35): a spider's cave, dark and a little mysterious.

Run from the project folder (needs numpy and scipy):
    python3 tools/sound/make_sounds.py src/View/sounds

Each sound has an attack (what is hit), a body (its weight and pitch) and a tail (the cave around it).
All notes come from D minor, so sounds that follow each other fit together. No recordings are used,
and the same files come out on every run.
"""
import os
import sys

import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, fftconvolve, sosfilt

RATE = 44_100
D3, A3, D4, F4, A4, D5, E5, FS5, A5, D6 = 146.83, 220.0, 293.66, 349.23, 440.0, 587.33, 659.26, 739.99, 880.0, 1174.66
KICK = 0.70   # seconds until the queen's kick
rng = np.random.default_rng(8)


def t(d):
    return np.arange(int(RATE * d)) / RATE


def noise(d):
    return rng.standard_normal(len(t(d)))


def band(x, lo, hi):
    return sosfilt(butter(2, [lo, hi], "band", fs=RATE, output="sos"), x)


def low(x, f):
    return sosfilt(butter(2, f, "low", fs=RATE, output="sos"), x)


def put(buf, x, at, gain=1.0):
    i = int(at * RATE)
    n = min(len(x), len(buf) - i)
    buf[i:i + n] += x[:n] * gain


def cave(x, amount, decay=0.45, dark=2600):
    """Echo of a stone room: noise that dies away, duller than the sound itself."""
    d = decay * 3
    room = low(noise(d), dark) * np.exp(-t(d) / decay)
    room[: int(0.012 * RATE)] = 0
    room /= np.sqrt(np.sum(room ** 2))
    return x + fftconvolve(x, room)[: len(x)] * amount


def glass(f, d, tau):
    """A small glass bell: partials that do not line up, the high ones die first; two of each, slightly apart."""
    x = np.zeros(len(t(d)))
    for ratio, level, k in ((1, 1, 1), (2.76, 0.32, 0.5), (5.4, 0.12, 0.25), (0.5, 0.25, 1.2)):
        for off in (-0.0018, 0.0018):
            x += level * np.sin(2 * np.pi * f * ratio * (1 + off) * t(d)) * np.exp(-t(d) / (tau * k))
    return x * np.minimum(1, t(d) / 0.003)


def breath(d, lo, hi):
    """Air moving through the cave: swells and goes."""
    return band(noise(d), lo, hi) * np.sin(np.pi * t(d) / d) ** 2


def finish(x, peak):
    x = x - np.mean(x)
    n = int(0.12 * RATE)
    x[-n:] *= np.cos(np.linspace(0, np.pi / 2, n)) ** 2
    x[: int(0.002 * RATE)] *= np.linspace(0, 1, int(0.002 * RATE))
    return np.int16(x / np.max(np.abs(x)) * peak * 32767)


def roll():
    """A bone die bouncing on wood, faster and softer each time, with a breath of air under it."""
    x = np.zeros(len(t(1.25)))
    at, gap, level = 0.02, 0.15, 1.0
    for _ in range(7):
        d = 0.12
        f = rng.uniform(0.92, 1.08)
        tap = (band(noise(d), 2200, 7000) * np.exp(-t(d) / 0.003) * 0.7
               + np.sin(2 * np.pi * 1310 * f * t(d)) * np.exp(-t(d) / 0.014) * 0.7
               + np.sin(2 * np.pi * 415 * f * t(d)) * np.exp(-t(d) / 0.022) * 0.6)
        put(x, tap, at, level)
        at += gap
        gap *= 0.76
        level *= 0.8
    put(x, breath(1.0, 250, 900), 0.05, 0.1)
    return finish(cave(x, 0.35, 0.28), 0.6)


def capture():
    """The queen: her legs skitter closer, she lands, kicks at 0.7 s, and a low note sinks away.

    The game shows the kick KICK_MS after the sound starts (Board3D), so the blow has to stay at KICK."""
    x = np.zeros(len(t(2.1)))
    at, gap = 0.0, 0.062
    while at < 0.42:
        d = 0.05
        put(x, band(noise(d), 1500, 5200) * np.exp(-t(d) / 0.006), at, 0.12 + 0.5 * at)
        at += gap * rng.uniform(0.8, 1.2)
        gap *= 0.93
    d = 0.3
    put(x, np.sin(2 * np.pi * 190 * t(d)) * np.exp(-t(d) / 0.05) + low(noise(d), 500) * np.exp(-t(d) / 0.04), 0.48, 0.35)
    d = 0.26
    k = t(d) / d
    whip = band(noise(d), 1400, 6500) * k ** 3 * np.minimum(1, (1 - k) / 0.06)
    put(x, whip, KICK - 0.25, 1.0)
    d = 1.1
    fall = 41 + 62 * np.exp(-t(d) / 0.07)
    put(x, np.sin(2 * np.pi * np.cumsum(fall) / RATE) * np.exp(-t(d) / 0.12), KICK, 0.7)
    put(x, band(noise(0.1), 500, 3000) * np.exp(-t(0.1) / 0.012), KICK, 0.9)
    sink = D4 * 2 ** (-t(d) * 0.75)
    for off, level in ((0.9985, 0.4), (1.0015, 0.4), (2.01, 0.3), (3.02, 0.15)):
        put(x, np.sin(2 * np.pi * np.cumsum(sink * off) / RATE) * np.exp(-t(d) / 0.32) * np.minimum(1, t(d) / 0.02), KICK + 0.02, level)
    return finish(cave(x, 0.5), 0.75)


def right():
    """Two glass bells rising by a fifth, like a drop falling into a still pool."""
    x = np.zeros(len(t(1.7)))
    put(x, glass(D5, 1.5, 0.35), 0.0, 0.8)
    put(x, glass(A5, 1.5, 0.45), 0.14, 0.9)
    put(x, glass(D6, 1.3, 0.3), 0.28, 0.25)
    return finish(cave(x, 0.55, 0.5, 4500), 0.6)


def wrong():
    """Two low notes that rub against each other and sink a half step, over a dull thud."""
    x = np.zeros(len(t(1.4)))
    d = 1.2
    for f, level in ((D3, 0.6), (D4, 0.8), (D4 * 1.4142, 0.6), (D4 * 2.03, 0.35), (D4 * 3.01, 0.15)):
        bend = f * 2 ** (-np.clip((t(d) - 0.16) / 0.12, 0, 1) / 12)
        put(x, np.sin(2 * np.pi * np.cumsum(bend) / RATE) * np.exp(-t(d) / 0.3) * np.minimum(1, t(d) / 0.012), 0, level * 0.6)
    put(x, low(noise(0.3), 240) * np.exp(-t(0.3) / 0.05), 0, 0.8)
    return finish(cave(x, 0.5, 0.4, 1500), 0.7)


def win():
    """Plucked threads climb through D minor and open into D major, over a slow swell."""
    x = np.zeros(len(t(3.2)))
    for i, f in enumerate((D4, F4, A4, D5, E5, FS5, A5)):
        put(x, glass(f, 1.8, 0.4 + 0.05 * i), 0.02 + 0.13 * i, 0.55 + 0.04 * i)
    for f in (D5, FS5, A5, D6):
        put(x, glass(f, 2.1, 0.7), 1.05, 0.4)
    d = 2.9
    swell = np.sin(np.pi * (t(d) / d) ** 0.7) ** 2
    for f in (D3, A3, D4):
        for off in (0.997, 1.003):
            put(x, np.sin(2 * np.pi * f * off * t(d)) * swell, 0.1, 0.16)
    return finish(cave(x, 0.6, 0.6, 4000), 0.7)


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else "sounds"
    os.makedirs(out, exist_ok=True)
    for make in (roll, capture, right, wrong, win):
        samples = make()
        wavfile.write(os.path.join(out, make.__name__ + ".wav"), RATE, samples)
        print(f"{make.__name__}.wav: {len(samples) / RATE:.2f} s")
