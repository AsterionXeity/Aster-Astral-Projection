"""Makes the mod's own astral sounds from nothing but maths (no samples), as mono Ogg files the game can place in the world.

  astral_hum.ogg   a seamless 16 second loop: a deep soft drone, glassy shimmer, a far-off breath and faint star chimes
  rift_open.ogg    a gate opening: a swell that rises out of the dark and blooms into a chord
  rift_pass.ogg    going through: a short airy rush with a falling sparkle

Usage: python tools/make_sounds.py   (needs numpy, scipy and soundfile)
"""
import os
import numpy as np
import soundfile as sf

SR = 44100
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'common-res', 'assets', 'asterian_astral', 'sounds')
rng = np.random.default_rng(7)


def noise(n, lo, hi):
    """Noise between two pitches; made in one circle, so it loops without a seam."""
    f = np.fft.rfftfreq(n, 1 / SR)
    shape = np.exp(-0.5 * (np.log(np.maximum(f, 1.0) / np.sqrt(lo * hi)) / (0.5 * np.log(hi / lo))) ** 2)
    x = np.fft.irfft(shape * np.exp(2j * np.pi * rng.random(len(f))), n)
    return x / np.abs(x).max()


def bell(n, at, freq, amp, decay):
    """A glass star; what rings past the end comes round to the start."""
    t = np.arange(int(decay * 6 * SR)) / SR
    x = sum(a * np.sin(2 * np.pi * freq * r * t) * np.exp(-t / (decay * d)) for r, a, d in ((1, 1, 1), (2.01, .35, .6), (2.76, .22, .4), (5.4, .08, .2)))
    x *= amp * np.minimum(1, t / 0.012)
    out = np.zeros(n)
    np.add.at(out, (int(at * SR) + np.arange(len(x))) % n, x)
    return out


def space(x, seconds, wet, loop):
    """A wide soft echo, as of a very large place."""
    m = int(seconds * SR)
    ir = rng.standard_normal(m) * np.exp(-np.arange(m) / (m / 5))
    n = len(x) if loop else len(x) + m
    f = np.fft.rfftfreq(n, 1 / SR)
    w = np.fft.irfft(np.fft.rfft(x, n) * np.fft.rfft(ir, n) / (1 + (f / 3500) ** 2), n)
    dry = np.pad(x, (0, n - len(x)))
    return dry * (1 - wet) + w / np.abs(w).max() * np.abs(x).max() * wet


def save(name, x, peak):
    x = x - x.mean()
    x = x / np.abs(x).max() * peak
    path = os.path.join(OUT, name + '.ogg')
    data = x.astype(np.float32)
    with sf.SoundFile(path, 'w', SR, 1, format='OGG', subtype='VORBIS') as f:
        for i in range(0, len(data), 4096):
            f.write(data[i:i + 4096])
    rms = np.sqrt((x ** 2).mean())
    print(f'{name}: {len(x) / SR:.2f}s rms {rms:.3f} seam {abs(x[0] - x[-1]):.4f} {os.path.getsize(path) // 1024} KB')


def hum():
    n = 16 * SR
    t = np.arange(n) / SR
    whole = lambda f: round(f * 16) / 16  # every tone fits the loop a whole number of times
    slow = lambda k, p: 0.5 + 0.5 * np.sin(2 * np.pi * k * t / 16 + p)
    x = np.zeros(n)
    # the drone: A and E, each a pair of tones a hair apart, each pair breathing at its own pace and never quite silent
    for f, a, k, p, d in ((55, .30, 1, 0, 1), (82.41, .26, 2, 1.7, 2), (110, .30, 1, 3.1, 3), (164.81, .24, 3, .6, 2), (220, .17, 2, 4, 5), (329.63, .09, 1, 5.2, 4)):
        breath = 0.6 + 0.4 * slow(k, p)
        x += a * breath * (np.sin(2 * np.pi * whole(f) * t + p) + 0.45 * np.sin(2 * np.pi * (whole(f) + d / 16) * t + 2.3 * p))
    # the shimmer: high still tones of a wide open chord, drifting in and out
    for i, f in enumerate((440, 493.88, 659.26, 830.61, 987.77, 1318.5)):
        x += 0.035 * np.sin(2 * np.pi * whole(f) * t + 0.8 * np.sin(2 * np.pi * 3 * t / 16 + i)) * slow(1 + i % 3, i * 1.9) ** 3
    x += 0.10 * noise(n, 250, 900) * slow(1, 2.2) ** 2 + 0.03 * noise(n, 2500, 7000) * slow(2, 0.4) ** 2
    for at, f, a in ((1.3, 1318.5, .07), (4.9, 1975.5, .045), (7.2, 1661.2, .055), (10.4, 2637, .035), (12.1, 1479.98, .055), (14.6, 2217.5, .035)):
        x += bell(n, at, f, a, 0.9)
    save('astral_hum', space(x, 3.5, 0.45, True), 0.7)


def swell():
    n = int(2.2 * SR)
    t = np.arange(n) / SR
    rise = np.minimum(1, t / 1.0) ** 2.2 * np.exp(-np.maximum(0, t - 1.0) / 0.45)
    x = np.zeros(n)
    for f, a in ((55, .6), (110, .4), (164.81, .3), (220, .25), (329.63, .18), (493.88, .12), (659.26, .08)):
        glide = f * (1 - 0.28 * np.exp(-t / 0.4))
        x += a * np.sin(2 * np.pi * np.cumsum(glide) / SR) * rise
    x += 0.35 * noise(n, 400, 2600) * rise ** 1.5
    for i, f in enumerate((659.26, 987.77, 1318.5, 1661.2, 1975.5)):
        b = bell(n + 6 * SR, 0.85 + i * 0.07, f, 0.16, 0.7)
        x = np.pad(x, (0, len(b) - len(x))) + b
    y = space(x[:int(3.2 * SR)], 2.5, 0.4, False)[:int(4.5 * SR)]
    save('rift_open', y * np.minimum(1, (len(y) - np.arange(len(y))) / (0.8 * SR)), 0.8)


def rush():
    n = int(0.9 * SR)
    t = np.arange(n) / SR
    env = np.minimum(1, t / 0.16) ** 1.5 * np.exp(-np.maximum(0, t - 0.16) / 0.2)
    f = 700 * np.exp(-t / 0.45) + 120
    x = 0.5 * noise(n, 500, 3000) * env + 0.45 * np.sin(2 * np.pi * np.cumsum(f) / SR) * env * 0.6 + 0.4 * np.sin(2 * np.pi * 73.4 * t) * env
    x = np.pad(x, (0, SR))
    for i, g in enumerate((2637, 1975.5, 1661.2, 1318.5, 987.77)):
        x += bell(len(x) + 4 * SR, 0.1 + i * 0.06, g, 0.11, 0.35)[:len(x)]
    y = space(x, 1.6, 0.35, False)[:int(2.2 * SR)]
    save('rift_pass', y * np.minimum(1, (len(y) - np.arange(len(y))) / (0.5 * SR)), 0.75)


os.makedirs(OUT, exist_ok=True)
hum()
swell()
rush()
