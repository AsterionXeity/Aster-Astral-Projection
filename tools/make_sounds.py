"""Makes the mod's own astral sounds from nothing but maths (no samples), as mono Ogg files the game can place in the world.

  astral_hum.ogg   a seamless 16 second loop: a deep soft drone, glassy shimmer, a far-off breath and faint star chimes
  rift_open.ogg    a gate opening: a swell that rises out of the dark and blooms into a chord
  rift_pass.ogg    going through: a short airy rush with a falling sparkle
  star_call.ogg    a constellation called: a low horn of the sky opening, and its stars ringing out one by one
  star_fall.ogg    a star let go: a bright chime and a whistle falling away
  star_impact.ogg  a star landing: a crack, a thump and glass scattering
  star_gather.ogg  the stars drawing together: a rising chord and a climbing run of bells
  star_great.ogg   the great star landing: a deep blow, a roar that rolls away, and a long bright ring
  hole_burst.ogg   a black hole's end: everything drawn in to nothing, a beat of silence, and the burst

  hole_pull.ogg    a loop: the draught into a hole, rising for ever; hole_charge the whooshing riser of one in the hands; block_rip1-4 stone torn loose; block_swallow1-3 gone over the edge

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


def fade(x, seconds):
    return x * np.minimum(1, (len(x) - np.arange(len(x))) / (seconds * SR))


def sweep(n, f0, f1, curve=1.0):
    """A tone gliding from one pitch to another."""
    t = np.arange(n) / n
    return np.sin(2 * np.pi * np.cumsum(f0 * (f1 / f0) ** (t ** curve)) / SR)


def thump(n, at, f0, f1, amp, decay):
    """A drum of air: a tone that drops as it dies."""
    m = n - int(at * SR)
    t = np.arange(m) / SR
    x = np.sin(2 * np.pi * np.cumsum(f1 + (f0 - f1) * np.exp(-t / (decay * 0.35))) / SR) * np.exp(-t / decay) * np.minimum(1, t / 0.004)
    return np.pad(x * amp, (n - m, 0))


def bells(n, notes):
    x = np.zeros(n + 6 * SR)
    for at, f, a, d in notes:
        x += bell(len(x), at, f, a, d)
    return x


def star_call():
    n = int(2.6 * SR)
    t = np.arange(n) / SR
    rise = np.minimum(1, t / 1.5) ** 2 * np.exp(-np.maximum(0, t - 1.9) / 0.5)
    x = np.zeros(n)
    # the horn of the sky opening: a low fifth swelling, a hair out of tune with itself
    for f, a in ((49, .5), (73.42, .5), (98, .4), (146.83, .3), (196, .22), (293.66, .14), (392, .08)):
        x += a * rise * (np.sin(2 * np.pi * f * t) + 0.5 * np.sin(2 * np.pi * f * 1.006 * t + 1.0))
    x += 0.3 * noise(n, 300, 1800) * rise ** 1.5 + 0.22 * sweep(n, 180, 1400, 2.0) * rise ** 2
    x = np.pad(x, (0, 6 * SR))
    # its stars coming out one by one
    x += bells(n, [(0.25 + 0.21 * i, f, 0.13 + 0.012 * i, 0.8) for i, f in enumerate((587.33, 783.99, 880, 1174.66, 1318.5, 1567.98, 1760, 2349.3))])
    y = space(x[:int(4.4 * SR)], 3.5, 0.45, False)[:int(6.0 * SR)]
    save('star_call', fade(y, 1.2), 0.85)


def star_fall():
    n = int(0.75 * SR)
    t = np.arange(n) / SR
    env = np.minimum(1, t / 0.02) * np.exp(-t / 0.32)
    x = 0.4 * sweep(n, 3400, 520, 0.7) * env + 0.25 * sweep(n, 5100, 780, 0.7) * env + 0.3 * noise(n, 2000, 9000) * env * np.minimum(1, t / 0.2)
    x = np.pad(x, (0, 4 * SR)) + bells(n + 4 * SR, [(0.0, 2093, 0.3, 0.3), (0.03, 3135.96, 0.2, 0.22), (0.07, 4186, 0.1, 0.18)])[:n + 4 * SR]
    y = space(x[:int(1.4 * SR)], 1.4, 0.3, False)[:int(2.0 * SR)]
    save('star_fall', fade(y, 0.5), 0.7)


def star_impact():
    n = int(1.2 * SR)
    t = np.arange(n) / SR
    x = thump(n, 0, 190, 46, 1.0, 0.22) + 0.6 * noise(n, 900, 9000) * np.exp(-t / 0.035) + 0.35 * noise(n, 120, 700) * np.exp(-t / 0.18)
    x = np.pad(x, (0, 5 * SR))
    x += bells(n + 5 * SR, [(0.01 + 0.035 * i, f, 0.16 - 0.015 * i, 0.4) for i, f in enumerate((1760, 2349.3, 1975.5, 2637, 3135.96, 3520))])[:len(x)]
    y = space(x[:int(2.0 * SR)], 2.0, 0.3, False)[:int(3.2 * SR)]
    save('star_impact', fade(y, 0.8), 0.9)


def star_gather():
    n = int(1.25 * SR)
    t = np.arange(n) / SR
    rise = (t / t[-1]) ** 2.4
    x = np.zeros(n)
    for f, a in ((110, .5), (164.81, .4), (220, .35), (329.63, .3), (440, .22), (659.26, .16)):
        x += a * rise * np.sin(2 * np.pi * np.cumsum(f * (0.6 + 0.4 * (t / t[-1]) ** 2)) / SR)
    x += 0.4 * noise(n, 600, 6000) * rise ** 1.6 + 0.25 * sweep(n, 300, 3200, 2.2) * rise
    x = np.pad(x, (0, 5 * SR))
    # a run of bells climbing, quicker and quicker
    at, notes = 0.05, []
    for i, f in enumerate((659.26, 783.99, 987.77, 1174.66, 1318.5, 1567.98, 1975.5, 2349.3, 2637, 3135.96, 3951, 4699)):
        notes.append((at, f, 0.1 + 0.01 * i, 0.3))
        at += 0.17 * 0.88 ** i
    x += bells(n + 5 * SR, notes)[:len(x)]
    y = space(x[:int(1.9 * SR)], 1.8, 0.3, False)[:int(2.6 * SR)]
    save('star_gather', fade(y, 0.6), 0.85)


def star_great():
    n = int(4.0 * SR)
    t = np.arange(n) / SR
    # the blow, the roar rolling away under it, the air torn above it
    x = thump(n, 0, 130, 30, 1.2, 0.7) + 0.7 * thump(n, 0.06, 80, 24, 1.0, 1.1)
    x += 0.9 * noise(n, 1200, 10000) * np.exp(-t / 0.05) + 0.7 * noise(n, 60, 500) * np.exp(-t / 0.9) * (0.7 + 0.3 * np.sin(2 * np.pi * 9 * t))
    x += 0.3 * noise(n, 400, 3000) * np.exp(-t / 0.5)
    x = np.pad(x, (0, 6 * SR))
    # and the ring of it: a wide bright chord left hanging
    x += bells(n + 6 * SR, [(0.02 + 0.05 * i, f, 0.2 - 0.012 * i, 1.6) for i, f in enumerate((293.66, 440, 587.33, 880, 1174.66, 1318.5, 1760, 2349.3, 2637, 3520))])[:len(x)]
    y = space(x[:int(6.5 * SR)], 4.5, 0.4, False)[:int(9.0 * SR)]
    save('star_great', fade(y, 2.0), 0.95)


def hole_burst():
    pre = int(0.85 * SR)
    t = np.arange(pre) / SR
    pull = (t / t[-1]) ** 2.5
    # everything drawn in: a tone and the air falling together, faster and faster, cut dead
    x = 0.6 * sweep(pre, 60, 900, 2.6) * pull + 0.5 * noise(pre, 200, 5000) * pull + 0.3 * sweep(pre, 2400, 300, 0.6) * pull
    x[-int(0.01 * SR):] *= np.linspace(1, 0, int(0.01 * SR))
    gap = int(0.09 * SR)
    n = int(3.0 * SR)
    u = np.arange(n) / SR
    y = thump(n, 0, 110, 26, 1.3, 0.8) + 0.8 * noise(n, 800, 9000) * np.exp(-u / 0.06) + 0.6 * noise(n, 50, 400) * np.exp(-u / 0.8)
    y += 0.3 * sweep(n, 1800, 90, 0.5) * np.exp(-u / 0.5)
    x = np.concatenate((x, np.zeros(gap), y, np.zeros(5 * SR)))
    x += bells(len(x), [(0.95 + 0.06 * i, f, 0.12, 1.2) for i, f in enumerate((220, 329.63, 466.16, 659.26, 932.33, 1318.5))])[:len(x)]
    z = space(x[:int(5.5 * SR)], 4.0, 0.4, False)[:int(8.0 * SR)]
    save('hole_burst', fade(z, 1.8), 0.95)


def drive(x, k):
    """Pushed into the red: louder, rougher, never past the edge."""
    return np.tanh(x * k) / np.tanh(k)


def quasar_gather():
    n = int(3.7 * SR)
    t = np.arange(n) / SR
    k = t / t[-1]
    rise = k ** 2.2
    # the deep of the sky bending: a chord sinking in from above while the air is drawn up into it
    x = 0.7 * rise * drive(np.sin(2 * np.pi * np.cumsum(34 + 22 * k) / SR) + 0.6 * np.sin(2 * np.pi * np.cumsum(51.3 + 33 * k) / SR), 2.2)
    for f, a in ((110, .22), (164.8, .2), (233.1, .16), (329.6, .12), (466.2, .08)):
        x += a * rise * np.sin(2 * np.pi * np.cumsum(f * (2.0 - 1.0 * k ** 0.6)) / SR + 3 * np.sin(2 * np.pi * 0.7 * t))
    x += 0.5 * noise(n, 90, 900) * rise + 0.45 * noise(n, 900, 9000) * k ** 4 + 0.3 * sweep(n, 90, 2600, 2.6) * k ** 3
    x *= 1 + 0.35 * np.sin(2 * np.pi * np.cumsum(2 + 22 * k ** 2) / SR) * k
    x[-int(0.03 * SR):] *= np.linspace(1, 0, int(0.03 * SR))
    x = np.pad(x, (0, 4 * SR)) + bells(n + 4 * SR, [(0.3 + 0.28 * i, f, 0.05 + 0.012 * i, 0.9) for i, f in enumerate((932.3, 1318.5, 1108.7, 1568, 1864.7, 2217.5, 2637, 3136, 3729.3, 4434.9))])[:n + 4 * SR]
    y = space(x[:int(4.6 * SR)], 3.0, 0.35, False)[:int(5.6 * SR)]
    save('quasar_gather', fade(y, 1.0), 0.95)


def quasar_ignite():
    n = int(4.5 * SR)
    t = np.arange(n) / SR
    x = drive(1.5 * thump(n, 0, 150, 27, 1.0, 0.9) + 0.8 * thump(n, 0.05, 90, 21, 1.0, 1.6), 2.0)
    x += 0.9 * noise(n, 1500, 12000) * np.exp(-t / 0.07) + 0.8 * noise(n, 60, 700) * np.exp(-t / 1.1) * (0.75 + 0.25 * np.sin(2 * np.pi * 13 * t))
    # the jet itself: a tearing scream coming down
    x += 0.5 * drive(sweep(n, 1900, 130, 0.35) + 0.7 * sweep(n, 2860, 197, 0.35), 3.0) * np.exp(-t / 0.7) + 0.3 * noise(n, 2500, 9000) * np.exp(-t / 0.9)
    x = np.pad(x, (0, 5 * SR)) + bells(n + 5 * SR, [(0.03 * i, f, 0.15, 1.8) for i, f in enumerate((233.1, 349.2, 466.2, 698.5, 932.3, 1396.9, 1864.7))])[:n + 5 * SR]
    y = space(x[:int(6 * SR)], 4.0, 0.35, False)[:int(8.0 * SR)]
    save('quasar_ignite', fade(y, 2.0), 0.97)


def quasar_burn():
    """Four seconds that overlap each other by one: in and out softly, so they run together."""
    n = 4 * SR
    t = np.arange(n) / SR
    env = np.minimum(1, t / 1.0) * np.minimum(1, (4.0 - t) / 1.0)
    x = drive(noise(n, 40, 220) * 2.2 + 0.7 * np.sin(2 * np.pi * 41 * t + 2 * np.sin(2 * np.pi * 3 * t)), 1.8)
    x += 0.55 * noise(n, 500, 5000) * (0.7 + 0.3 * np.sin(2 * np.pi * 11 * t + np.sin(2 * np.pi * 1.7 * t) * 3)) + 0.2 * drive(np.sin(2 * np.pi * 466.2 * t + 5 * np.sin(2 * np.pi * 7 * t)) + np.sin(2 * np.pi * 311 * t), 2)
    save('quasar_burn', x * env, 0.85)


def quasar_collapse():
    n = int(2.0 * SR)
    t = np.arange(n) / SR
    k = t / t[-1]
    pull = k ** 2.0
    x = 0.8 * drive(sweep(n, 45, 1300, 3.0) + 0.6 * sweep(n, 67, 1950, 3.0), 2.5) * pull + 0.7 * noise(n, 200, 7000) * pull ** 1.3 + 0.4 * sweep(n, 3200, 240, 0.7) * pull
    x += 0.8 * np.sin(2 * np.pi * np.cumsum(38 + 30 * k) / SR) * np.minimum(1, t / 0.2)
    x[-int(0.012 * SR):] *= np.linspace(1, 0, int(0.012 * SR))
    save('quasar_collapse', x, 0.95)


def nova():
    gap = int(0.10 * SR)
    n = int(7.0 * SR)
    t = np.arange(n) / SR
    # a crack like the sky splitting, the blow, then a roar that goes away over the land and comes back from the hills
    x = drive(1.8 * thump(n, 0, 120, 22, 1.0, 1.5) + 1.1 * thump(n, 0.12, 70, 18, 1.0, 2.6) + 0.7 * thump(n, 0.9, 60, 20, 1.0, 1.4), 2.4)
    x += 1.1 * noise(n, 1200, 14000) * np.exp(-t / 0.09) + 1.0 * drive(noise(n, 40, 420) * 2, 1.6) * np.exp(-t / 1.9) * (0.7 + 0.3 * np.sin(2 * np.pi * 7 * t + 2 * np.sin(2 * np.pi * 1.3 * t)))
    x += 0.45 * noise(n, 400, 3500) * np.exp(-t / 1.0) + 0.35 * noise(n, 80, 900) * np.exp(-((t - 1.7) / 0.8) ** 2)
    x = np.concatenate((np.zeros(gap), x, np.zeros(6 * SR)))
    x += bells(len(x), [(0.12 + 0.045 * i, f, 0.17 - 0.008 * i, 2.6) for i, f in enumerate((116.5, 174.6, 233.1, 349.2, 466.2, 698.5, 932.3, 1396.9, 1864.7, 2793.8))])[:len(x)]
    y = space(x[:int(10 * SR)], 6.0, 0.4, False)[:int(13 * SR)]
    save('nova', fade(y, 4.0), 0.98)


def end_omen():
    """The sky giving way: horns a tritone apart out of the deep, swelling for ten seconds, and a bell that tolls."""
    n = 11 * SR
    t = np.arange(n) / SR
    x = np.zeros(n)
    for at, f, a in ((0.2, 36.7, 1.0), (2.4, 51.9, 1.0), (4.6, 34.6, 1.2), (6.8, 48.9, 1.2), (8.6, 32.7, 1.4)):
        u = np.maximum(0, t - at)
        env = np.minimum(1, u / 0.5) * np.exp(-np.maximum(0, u - 1.4) / 0.8)
        brass = sum(np.sin(2 * np.pi * f * k * t + 0.25 * k * np.sin(2 * np.pi * 4.5 * t)) / k ** 0.85 for k in range(1, 11))
        x += a * 0.35 * env * drive(brass, 1.8)
    k = t / t[-1]
    x += 0.4 * noise(n, 30, 160) * k + 0.25 * noise(n, 300, 2500) * k ** 3 + 0.2 * np.sin(2 * np.pi * np.cumsum(60 + 500 * k ** 4) / SR) * k ** 2
    x = np.pad(x, (0, 4 * SR)) + bells(n + 4 * SR, [(0.1 + 2.2 * i, f, 0.5, 2.2) for i, f in enumerate((155.6, 110, 155.6, 110, 77.8))])[:n + 4 * SR]
    y = space(x[:int(12 * SR)], 5.0, 0.4, False)[:int(14 * SR)]
    save('end_omen', fade(y, 3.0), 0.97)


def end_wave():
    """Everything going at once: a beat of nothing, the blow, a wall of roar that will not stop, a choir burning in it."""
    n = 16 * SR
    t = np.arange(n) / SR
    x = drive(2.2 * thump(n, 0, 110, 17, 1.0, 2.6) + 1.4 * thump(n, 0.25, 60, 15, 1.0, 4.0) + 0.8 * thump(n, 2.2, 50, 16, 1.0, 2.0) + 0.8 * thump(n, 4.6, 46, 15, 1.0, 2.5), 3.0)
    long = np.minimum(1, t / 0.3) * np.exp(-np.maximum(0, t - 7.0) / 3.0)
    x += 1.0 * drive(noise(n, 28, 300) * 2.4, 2.0) * long * (0.8 + 0.2 * np.sin(2 * np.pi * 5 * t + 3 * np.sin(2 * np.pi * 0.6 * t)))
    x += 0.4 * noise(n, 400, 6000) * long * (0.6 + 0.4 * np.sin(2 * np.pi * 0.4 * t) ** 2) + 1.2 * noise(n, 1500, 15000) * np.exp(-t / 0.12)
    for i, f in enumerate((146.8, 220, 311.1, 440, 622.3, 880)):
        x += 0.10 * long * np.sin(2 * np.pi * f * t + 1.6 * np.sin(2 * np.pi * (4.8 + 0.3 * i) * t) + i)
    x = np.concatenate((np.zeros(int(0.12 * SR)), x))
    y = space(x, 6.0, 0.35, False)[:int(18 * SR)]
    save('end_wave', fade(y, 5.0), 0.98)


def hole_pull():
    """A loop of eight seconds that never stops rising: tones climbing out of the deep for ever, and a wind drawn in by gulps."""
    T, n = 8.0, 8 * SR
    t = np.arange(n) / SR
    x, phase = np.zeros(n), 0.0
    for i in range(8):
        # each tone ends where the next one up begins, in pitch, loudness and phase, so the seam cannot be heard
        f = 27.5 * 2 ** (i + t / T)
        x += np.exp(-0.5 * ((i + t / T - 2.6) / 1.35) ** 2) * np.sin(phase + 2 * np.pi * (np.cumsum(f) - f[0]) / SR)
        phase += 2 * np.pi * np.sum(f) / SR
    x = 0.5 * drive(x, 1.6)
    gulp = (t * 1.5) % 1.0
    suck = np.minimum(gulp ** 2.2, (1 - gulp) / 0.10).clip(0, 1)
    low, air = noise(n, 60, 420), noise(n, 700, 6000)
    x += 0.9 * drive(low * 2, 1.5) * (0.55 + 0.45 * suck) + 0.55 * air * (0.25 + 0.75 * suck) + 0.35 * noise(n, 1800, 3200) * suck ** 2
    x += 0.35 * np.sin(2 * np.pi * 36 * t + 1.5 * np.sin(2 * np.pi * 0.5 * t))
    save('hole_pull', x, 0.9)


def hole_charge():
    """A loop of six seconds, played faster as a hole is charged: one whoosh running into the next round the hands, and a chord that never stops climbing."""
    T, n = 6.0, 6 * SR
    t = np.arange(n) / SR
    x, phase = np.zeros(n), 0.0
    for i in range(7):
        f = 55 * 2 ** (i + t / T)
        x += np.exp(-0.5 * ((i + t / T - 2.4) / 1.1) ** 2) * (np.sin(phase + 2 * np.pi * (np.cumsum(f) - f[0]) / SR) + 0.5 * np.sin(1.5 * phase + 3 * np.pi * (np.cumsum(f) - f[0]) / SR))
        phase += 2 * np.pi * np.sum(f) / SR
    x = 0.30 * x / np.abs(x).max()
    # three bands of air, each swelling after the one below it: every whoosh sweeps upward, with no edge anywhere that could knock
    for lo, hi, a, late in ((220, 900, 0.55, 0.0), (700, 2600, 0.60, 0.16), (2200, 7500, 0.42, 0.32)):
        x += a * noise(n, lo, hi) * (0.22 + 0.78 * (0.5 - 0.5 * np.cos(2 * np.pi * (t / 1.5 - late))) ** 2)
    save('hole_charge', space(x, 1.6, 0.22, True), 0.9)


def block_rip():
    """Stone tearing out of the ground: a crack, roots and gravel giving way, and the air rushing in after it."""
    for v, (deep, k) in enumerate(((150, 1.0), (118, 1.25), (185, 0.85), (96, 1.45)), 1):
        n = int(1.25 * k * SR)
        t = np.arange(n) / SR
        x = 1.2 * drive(thump(n, 0.0, deep, deep * 0.3, 1.0, 0.16 * k) + 0.6 * thump(n, 0.07 * k, deep * 1.6, deep * 0.5, 1.0, 0.09), 2.0)
        x += 0.9 * noise(n, 900, 8000) * np.exp(-t / 0.022)
        # gravel: a few hundred small knocks, thick at first
        grit = np.zeros(n)
        at = (rng.exponential(0.16 * k, 260) * SR).astype(int)
        at = at[at < n]
        np.add.at(grit, at, rng.uniform(-1, 1, len(at)))
        ring = np.arange(int(0.02 * SR)) / SR
        for f, a in ((420 * deep / 150, 1.0), (1150, 0.7), (2600, 0.45)):
            x += 0.5 * a * np.convolve(grit, np.sin(2 * np.pi * f * ring) * np.exp(-ring / 0.004))[:n]
        u = np.clip((t - 0.10 * k) / (0.95 * k), 0, 1)
        x += (0.55 * noise(n, 300, 3500) + 0.22 * sweep(n, 120, 1500, 2.0)) * u ** 1.8 * np.clip((1 - u) / 0.12, 0, 1)
        y = space(x, 1.4, 0.22, False)[:n + int(0.5 * SR)]
        save(f'block_rip{v}', fade(y, 0.5), 0.92)


def block_swallow():
    """Over the edge and gone: a fall in pitch that never lands, and a breath shut off behind it."""
    for v, (f, k) in enumerate(((620, 1.0), (460, 1.2), (820, 0.85)), 1):
        n = int(0.9 * k * SR)
        t = np.arange(n) / SR
        x = 0.9 * drive(sweep(n, f, 28, 0.45) + 0.5 * sweep(n, f * 1.5, 41, 0.45), 1.8) * np.exp(-t / (0.32 * k)) * np.minimum(1, t / 0.015)
        x += 0.6 * noise(n, 250, 4500) * np.minimum(1, t / (0.16 * k)) ** 2 * np.exp(-np.maximum(0, t - 0.16 * k) / 0.05) + 0.9 * thump(n, 0.16 * k, 90, 24, 1.0, 0.22 * k)
        y = space(np.pad(x, (0, SR // 2)) + bells(n + SR // 2, [(0.15 * k, f * 3, 0.05, 0.3), (0.19 * k, f * 4.5, 0.035, 0.3)])[:n + SR // 2], 1.8, 0.3, False)[:n + int(0.8 * SR)]
        save(f'block_swallow{v}', fade(y, 0.7), 0.9)


os.makedirs(OUT, exist_ok=True)
which = os.sys.argv[1:] or ['hum', 'swell', 'rush', 'star_call', 'star_fall', 'star_impact', 'star_gather', 'star_great', 'hole_burst', 'quasar_gather', 'quasar_ignite', 'quasar_burn', 'quasar_collapse', 'nova', 'end_omen', 'end_wave', 'hole_pull', 'hole_charge', 'block_rip', 'block_swallow']
for name in which:
    globals()[name]()
