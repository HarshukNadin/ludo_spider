"""Makes the game's sounds from code (CR-35): a spider's cave, dark and a little mysterious.

Run from the project folder (needs numpy and scipy):
    python3 tools/sound/make_sounds.py src/View/sounds

Each sound has an attack (what is hit), a body (its weight and pitch) and a tail (the cave around it).
The files are stereo: what is far away is duller and has more echo, and the walls answer left and right at other times.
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
    buf[i:i + n] += x[:n] * (gain if x.ndim == buf.ndim else np.asarray(gain))


class Room:
    """The cave. Every part of a sound is put at a place in it: side from -1 (left) to 1, far from 0 (near) to 1."""

    def __init__(self, seconds):
        self.dry = np.zeros((len(t(seconds)), 2))
        self.sent = np.zeros(len(t(seconds)))

    def add(self, x, at, gain=1.0, side=0.0, far=0.0):
        near = low(x, 14_000 * (1 - far) ** 2 + 900) if far > 0 else x
        a = (side * 0.8 + 1) * np.pi / 4
        level = gain * (1 - 0.6 * far)
        put(self.dry[:, 0], near, at, level * np.cos(a) * 1.414)
        put(self.dry[:, 1], near, at, level * np.sin(a) * 1.414)
        put(self.sent, x, at, gain * (0.7 + 0.9 * far))

    def heard(self, amount, decay=0.45, dark=2600):
        """The sound with its echo: a few walls first, then the whole cave, which is not the same left and right."""
        out = self.dry.copy()
        for wall, side, level in ((0.019, 0, 0.30), (0.027, 1, 0.27), (0.041, 1, 0.2), (0.053, 0, 0.17), (0.079, 1, 0.1)):
            put(out[:, side], low(self.sent, 3800), wall, level * amount)
        d = decay * 3
        middle = low(noise(d), 260)
        for side in (0, 1):
            room = (low(noise(d), dark) + 1.5 * middle) * np.exp(-t(d) / decay) * np.minimum(1, t(d) / 0.05)
            room /= np.sqrt(np.sum(room ** 2))
            out[:, side] += fftconvolve(self.sent, np.concatenate((np.zeros(int(0.03 * RATE)), room)))[: len(out)] * amount
        return out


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
    x = x - np.mean(x, axis=0)
    n = int(0.2 * RATE)
    x[-n:] *= np.cos(np.linspace(0, np.pi / 2, n))[:, None] ** 2
    x[: int(0.002 * RATE)] *= np.linspace(0, 1, int(0.002 * RATE))[:, None]
    return np.int16(x / np.max(np.abs(x)) * peak * 32767)


def roll():
    """A bone die on wood. It comes from far back on the right, as on the board, and is near when it lies still."""
    x = Room(1.6)
    at, gap, level = 0.02, 0.17, 1.0
    for i in range(8):
        d, left = 0.14, 0.72 ** i
        f = rng.uniform(0.93, 1.07)
        tap = (band(noise(d), 2200, 7000) * np.exp(-t(d) / 0.003) * 0.6
               + np.sin(2 * np.pi * 1310 * f * t(d)) * np.exp(-t(d) / 0.014) * 0.6
               + np.sin(2 * np.pi * 415 * f * t(d)) * np.exp(-t(d) / 0.024) * 0.7
               + np.sin(2 * np.pi * 128 * t(d)) * np.exp(-t(d) / 0.04) * 0.55)
        x.add(tap, at, level, 0.75 * left, 0.6 * left)
        at += gap
        gap *= 0.76
        level *= 0.82
    x.add(breath(1.2, 220, 800), 0.05, 0.1, -0.3, 0.8)
    return finish(x.heard(0.42, 0.34), 0.62)


def capture():
    """The queen: her legs skitter closer from her corner, she lands, kicks at 0.7 s, and a low note sinks away.

    The game shows the kick KICK_MS after the sound starts (Board3D), so the blow has to stay at KICK."""
    x = Room(2.7)
    at, gap = 0.0, 0.062
    while at < 0.42:
        d, left = 0.05, 1 - at / 0.45
        x.add(band(noise(d), 1500, 5200) * np.exp(-t(d) / 0.006), at, 0.16 + 0.5 * at, 0.9 * left, 0.7 * left)
        at += gap * rng.uniform(0.8, 1.2)
        gap *= 0.93
    d = 0.3
    x.add(np.sin(2 * np.pi * 150 * t(d)) * np.exp(-t(d) / 0.06) + low(noise(d), 500) * np.exp(-t(d) / 0.04), 0.48, 0.4, 0.15, 0.15)
    d = 0.26
    k = t(d) / d
    x.add(band(noise(d), 1400, 6500) * k ** 3 * np.minimum(1, (1 - k) / 0.06), KICK - 0.25, 0.9, 0.25)
    d = 1.5
    fall = 38 + 66 * np.exp(-t(d) / 0.07)
    x.add(np.sin(2 * np.pi * np.cumsum(fall) / RATE) * np.exp(-t(d) / 0.2), KICK, 0.95)
    x.add(band(noise(0.1), 500, 3000) * np.exp(-t(0.1) / 0.012), KICK, 0.9)
    sink = D4 * 2 ** (-t(d) * 0.75)
    for off, level, side in ((0.9985, 0.2, -0.7), (1.0015, 0.2, 0.7), (2.01, 0.16, -0.4), (3.02, 0.08, 0.4)):
        x.add(np.sin(2 * np.pi * np.cumsum(sink * off) / RATE) * np.exp(-t(d) / 0.4) * np.minimum(1, t(d) / 0.02), KICK + 0.02, level, side, 0.3)
    return finish(x.heard(0.5, 0.6), 0.78)


def right():
    """Two glass bells rising by a fifth, like a drop falling into a still pool, and their answer from far away."""
    x = Room(2.2)
    x.add(glass(D5, 1.5, 0.35), 0.0, 0.8, -0.3)
    x.add(glass(A5, 1.5, 0.45), 0.14, 0.9, 0.3)
    x.add(glass(D6, 1.3, 0.3), 0.28, 0.25, 0.7, 0.3)
    x.add(glass(A5, 1.3, 0.3), 0.52, 0.22, -0.8, 0.8)
    x.add(np.sin(2 * np.pi * D3 * t(1.4)) * np.sin(np.pi * t(1.4) / 1.4) ** 2, 0.05, 0.16)
    return finish(x.heard(0.55, 0.6, 4500), 0.6)


def wrong():
    """Two low notes that rub against each other and sink a half step, over a dull thud."""
    x = Room(1.9)
    d = 1.4
    for f, level, side in ((D3, 0.7, 0), (D4, 0.75, -0.5), (D4 * 1.4142, 0.55, 0.5), (D4 * 2.03, 0.3, -0.8), (D4 * 3.01, 0.12, 0.8)):
        bend = f * 2 ** (-np.clip((t(d) - 0.16) / 0.12, 0, 1) / 12)
        x.add(np.sin(2 * np.pi * np.cumsum(bend) / RATE) * np.exp(-t(d) / 0.34) * np.minimum(1, t(d) / 0.012), 0, level * 0.6, side)
    x.add(low(noise(0.3), 240) * np.exp(-t(0.3) / 0.06), 0, 1.0)
    return finish(x.heard(0.5, 0.5, 1500), 0.7)


def win():
    """Plucked threads climb through D minor from left to right and open into D major, over a slow swell."""
    x = Room(3.4)
    for i, f in enumerate((D4, F4, A4, D5, E5, FS5, A5)):
        x.add(glass(f, 1.8, 0.4 + 0.05 * i), 0.02 + 0.13 * i, 0.55 + 0.04 * i, -0.8 + 0.27 * i, 0.35 - 0.05 * i)
    for f, side in ((D5, -0.6), (FS5, 0.2), (A5, 0.6), (D6, -0.1)):
        x.add(glass(f, 2.1, 0.7), 1.05, 0.4, side)
    d = 3.1
    swell = np.sin(np.pi * (t(d) / d) ** 0.7) ** 2
    for f in (D3 / 2, D3, A3, D4):
        for off, side in ((0.997, -0.8), (1.003, 0.8)):
            x.add(np.sin(2 * np.pi * f * off * t(d)) * swell, 0.1, 0.16, side, 0.2)
    return finish(x.heard(0.6, 0.7, 4000), 0.72)


def step():
    """Four small feet on wood, one after the other. It is heard often, so it is soft and short."""
    x = Room(0.62)
    for i, at in enumerate((0.0, 0.021, 0.046, 0.066)):
        d = 0.05
        f = rng.uniform(0.85, 1.15)
        tap = (band(noise(d), 1800, 5200) * np.exp(-t(d) / 0.0025) * 0.5
               + np.sin(2 * np.pi * 620 * f * t(d)) * np.exp(-t(d) / 0.009) * 0.6 + np.sin(2 * np.pi * 210 * t(d)) * np.exp(-t(d) / 0.014) * 0.5)
        x.add(tap, 0.003 + at, (1, 0.6, 0.8, 0.5)[i], (-0.35, 0.35)[i % 2])
    return finish(x.heard(0.3, 0.16, 2200), 0.2)


def home():
    """A spider slides onto the web in the middle: three threads are plucked, and the web hums."""
    x = Room(2.2)
    for i, f in enumerate((A4, D5, A5)):
        x.add(glass(f, 1.7, 0.4), 0.02 + 0.09 * i, 0.7, (-0.5, 0.0, 0.5)[i], 0.1)
    d = 1.6
    for off, side in ((0.996, -0.8), (1.004, 0.8)):
        x.add(np.sin(2 * np.pi * D3 * off * t(d)) * np.sin(np.pi * (t(d) / d) ** 0.5) ** 2, 0.05, 0.3, side)
    return finish(x.heard(0.55, 0.55, 3800), 0.55)


def question():
    """Something wakes in the dark: air is drawn in, and two bells hang a half step apart."""
    x = Room(2.0)
    d = 0.42
    k = t(d) / d
    x.add(band(noise(d), 500, 2600) * k ** 2.5 * np.minimum(1, (1 - k) / 0.08), 0, 0.45, -0.5, 0.4)
    x.add(glass(A4, 1.4, 0.45), 0.4, 0.7, -0.45, 0.15)
    x.add(glass(A4 * 2 ** (1 / 12), 1.3, 0.35), 0.56, 0.42, 0.55, 0.35)
    x.add(np.sin(2 * np.pi * D3 * t(1.4)) * np.sin(np.pi * t(1.4) / 1.4) ** 2, 0.3, 0.35)
    return finish(x.heard(0.6, 0.6, 3000), 0.5)


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else "sounds"
    os.makedirs(out, exist_ok=True)
    for make in (roll, capture, right, wrong, win, step, home, question):
        samples = make()
        wavfile.write(os.path.join(out, make.__name__ + ".wav"), RATE, samples)
        print(f"{make.__name__}.wav: {len(samples) / RATE:.2f} s")
