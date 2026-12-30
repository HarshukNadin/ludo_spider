"""Mixes the game sounds (CR-40) from single takes that were made with ElevenLabs.

Run from the project folder on a Mac (afconvert reads the MP3 files; needs numpy and scipy):
    python tools/sound/mix_sounds.py src/View/sounds

takes/ holds one plain sound per file; takes.json says how each was made. Here they are cut where the
sound begins, layered, and placed on the moment of the animation: the die touches the stone, the queen kicks.
"""
import os
import subprocess
import sys
import tempfile

import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, resample_poly, sosfilt

RATE = 44100
HERE = os.path.dirname(os.path.abspath(__file__))
DIE = [0.304, 0.656, 0.855, 0.950]     # Board3D.DIE_TIMES x ROLL_MS
GRAB, SLAM = 0.640, 0.612               # Board3D.GRAB_MS and SLAM_MS


def take(name, pitch=1.0, cut=True):
    """A take at full level, from the moment it begins. A pitch below 1 makes it deeper and longer."""
    with tempfile.TemporaryDirectory() as d:
        wav = os.path.join(d, "a.wav")
        subprocess.run(["afconvert", "-f", "WAVE", "-d", "LEI16@44100", "-c", "2", os.path.join(HERE, "takes", name + ".mp3"), wav], check=True)
        x = wavfile.read(wav)[1] / 32768.0
    if cut:
        loud = np.abs(x).max(1)
        x = x[max(0, np.argmax(loud > 0.12 * loud.max()) - 90):]
    if pitch != 1:
        at = np.arange(0, len(x) - 1, pitch)
        x = np.stack([np.interp(at, np.arange(len(x)), x[:, c]) for c in (0, 1)], 1)
    return x / np.abs(x).max()


def band(x, kind, hz):
    return sosfilt(butter(2, hz, kind, fs=RATE, output="sos"), x, axis=0)


def to_peak(x, at):
    """Cuts x so that its loudest moment comes `at` seconds after the start."""
    peak = int(np.abs(x).max(1).argmax()) - int(at * RATE)
    return x[peak:] if peak > 0 else np.concatenate([np.zeros((-peak, 2)), x])


def fade(x, seconds, out):
    n = int(seconds * RATE)
    x = x[:n].copy()
    k = min(int(out * RATE), len(x))
    x[-k:] *= np.linspace(1, 0, k)[:, None] ** 1.6
    return x


def mix(seconds, *layers):
    """layers: (sound, start in seconds, level)"""
    out = np.zeros((int(seconds * RATE), 2))
    for x, at, level in layers:
        i = int(at * RATE)
        x = x[:max(0, len(out) - i)]
        out[i:i + len(x)] += level * x
    return out


def save(out, name, x, peak=0.9, drive=1.0, rate=RATE):
    x = np.tanh(drive * x / np.abs(x).max()) / np.tanh(drive)
    n = int(0.002 * rate)
    x[:n] *= np.linspace(0, 1, n)[:, None]
    n = int(0.06 * rate)
    x[-n:] *= np.linspace(1, 0, n)[:, None]
    wavfile.write(os.path.join(out, name + ".wav"), rate, np.int16(np.clip(x / np.abs(x).max() * peak, -1, 1) * 32767))


def main(out):
    os.makedirs(out, exist_ok=True)
    stone, thud, chatter, boom, deep = take("stone1"), take("stone2"), take("dice2"), take("boom1"), take("boom2")
    low = fade(band(deep, "low", 170), 0.5, 0.45)
    hit = [(1.0, 0.86), (0.72, 0.97), (0.5, 1.09), (0.36, 1.18)]
    roll = []
    for at, (level, pitch) in zip(DIE, hit):
        s = fade(take("stone1", pitch), 0.6, 0.4)
        roll += [(s, at, level), (fade(take("stone2", pitch), 0.5, 0.4), at, 0.55 * level), (low, at, 0.55 * level)]
    roll.append((fade(chatter, 0.7, 0.4), DIE[2], 0.25))
    save(out, "roll", mix(1.7, *roll), 0.85, 1.4)

    legs, hiss, crack = take("skitter"), take("hiss"), take("crack", 0.85)
    blow = to_peak(crack, 0.0)
    # The leap, the grip, and the hiss while she holds the spider up.
    save(out, "capture", mix(1.75, (fade(legs, 0.6, 0.1), 0.02, 0.45), (blow, GRAB, 0.9), (to_peak(low, 0.0), GRAB, 0.8),
                             (fade(to_peak(hiss, 0.25), 0.7, 0.2), 0.92, 0.50)), 0.97, 0.4)
    # Through the air, and down on the stone.
    save(out, "slam", mix(2.2, (fade(take("silk", 0.8), 0.6, 0.15), 0.0, 0.35), (to_peak(boom, 0.0), SLAM, 1.0), (blow, SLAM, 0.7), (fade(stone, 0.8, 0.6), SLAM, 0.7),
                          (fade(band(legs, "high", 900), 0.6, 0.4), 1.0, 0.10)), 0.97, 1.2)

    save(out, "step", mix(0.62, (fade(legs, 0.16, 0.1), 0.0, 0.8), (fade(take("stone2", 1.5), 0.3, 0.25), 0.03, 0.35)), 0.42)
    save(out, "home", mix(2.6, (take("silk"), 0.0, 0.45), (fade(take("bell", 0.75), 2.3, 1.6), 0.28, 0.75), (low, 0.28, 0.6)), 0.7)
    save(out, "question", mix(2.4, (fade(to_peak(take("dread", cut=False), 0.75), 2.4, 1.3), 0.0, 1.0), (fade(take("bell", 0.5), 1.6, 1.3), 0.75, 0.22)), 0.7)
    save(out, "right", mix(2.0, (take("right", 0.8), 0.0, 1.0), (fade(take("crystal"), 1.6, 1.2), 0.12, 0.30), (low, 0.0, 0.25)), 0.65)
    save(out, "wrong", mix(1.9, (take("wrong", 0.85), 0.0, 1.0), (low, 0.0, 0.7), (fade(crack, 0.4, 0.3), 0.0, 0.16)), 0.75)
    save(out, "click", mix(0.55, (fade(take("click", 0.8), 0.3, 0.2), 0.004, 1.0), (fade(low, 0.16, 0.14), 0.0, 0.25)), 0.32)
    save(out, "leap", mix(0.95, (take("silk", 1.1), 0.0, 0.8), (fade(band(legs, "high", 700), 0.3, 0.2), 0.0, 0.3)), 0.45)
    if os.path.exists(os.path.join(HERE, "takes", "victory.mp3")):
        save(out, "win", fade(take("victory"), 9.0, 2.5), 0.9)

    # The music goes round without a gap: the end is laid over the beginning. Half the rate is enough for low strings.
    beat = 8.0                          # two bars at 60 beats a minute
    # Laptop speakers cannot play the deepest part, so most of it goes and the strings and the flute come forward.
    x = np.tanh(2.2 * take("theme", cut=False))
    x = band(band(x, "high", 110), "high", 70) + 0.10 * x
    a, b, over = int(4 * beat * RATE), int(12 * beat * RATE), int(2.0 * RATE)
    loop = x[a:b].copy()
    k = np.linspace(0, 1, over)[:, None]
    loop[:over] = loop[:over] * np.sqrt(k) + x[b:b + over] * np.sqrt(1 - k)
    wind = take("night", cut=False)
    wind = np.concatenate([wind] * (len(loop) // len(wind) + 1))[:len(loop)]
    loop = loop / np.abs(loop).max() + 0.10 * wind
    more = RATE // 2                    # some of the other end on both sides, so the filter sees no gap
    loop = resample_poly(np.concatenate([loop[-more:], loop, loop[:more]]), 1, 2, axis=0)[more // 2:-(more // 2)]
    loop = loop / np.abs(loop).max() * 0.6
    wavfile.write(os.path.join(out, "music.wav"), RATE // 2, np.int16(loop * 32767))


if __name__ == "__main__":
    main(sys.argv[1])
