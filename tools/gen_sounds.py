"""Synthesizes every sound of The Playground and encodes it to .ogg (needs ffmpeg).
Run: python3 tools/gen_sounds.py
All music here is original (composed for this mod).
"""
import os
import subprocess
import tempfile
import wave

import numpy as np

SR = 44100
OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "playground", "sounds")
rng = np.random.default_rng(456)


def t_axis(sec):
    return np.arange(int(SR * sec)) / SR


def lowpass(x, cutoff):
    """One-pole low-pass (vectorised via an exponential FIR kernel)."""
    a = np.exp(-2 * np.pi * cutoff / SR)
    n = int(min(len(x), max(8, 5 / (1 - a + 1e-9))))
    k = (1 - a) * a ** np.arange(n)
    return np.convolve(x, k)[:len(x)]


def highpass(x, cutoff):
    return x - lowpass(x, cutoff)


def env(n, attack, release, hold=None):
    e = np.ones(n)
    a = int(attack * SR)
    if a:
        e[:a] = np.linspace(0, 1, a)
    r = int(release * SR)
    if r:
        e[-r:] *= np.linspace(1, 0, r) ** 2
    return e


def expdec(n, tau):
    return np.exp(-np.arange(n) / (tau * SR))


def reverb(x, amount=0.3, length=1.2):
    n = int(length * SR)
    ir = rng.normal(0, 1, n) * expdec(n, length / 5)
    ir = lowpass(ir, 3500)
    ir[0] = 0
    wet = np.zeros(len(x) + n)
    conv = np.convolve(x, ir)
    wet[:len(conv)] = conv[:len(x) + n]
    out = np.zeros(len(x) + n)
    out[:len(x)] += x
    out += wet / (np.max(np.abs(wet)) + 1e-9) * np.max(np.abs(x)) * amount
    return out


def write(name, sig, peak=0.85):
    sig = np.asarray(sig, float)
    sig = sig / (np.max(np.abs(sig)) + 1e-9) * peak
    pcm = (sig * 32767).astype(np.int16)
    os.makedirs(OUT, exist_ok=True)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as f:
        tmp = f.name
    with wave.open(tmp, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(pcm.tobytes())
    dst = os.path.join(OUT, name + ".ogg")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", tmp, "-c:a", "libvorbis", "-q:a", "5", dst], check=True)
    os.unlink(tmp)
    print("wrote", name, f"{len(sig) / SR:.2f}s")


def midi(n):
    return 440.0 * 2 ** ((n - 69) / 12)


def music_box_note(freq, dur, vel=1.0):
    t = t_axis(dur)
    # Steel-comb tine: fundamental + inharmonic partials, bright attack that decays fast.
    s = (np.sin(2 * np.pi * freq * t) * expdec(len(t), 0.9)
         + 0.45 * np.sin(2 * np.pi * freq * 2.76 * t) * expdec(len(t), 0.25)
         + 0.25 * np.sin(2 * np.pi * freq * 5.40 * t) * expdec(len(t), 0.08)
         + 0.12 * np.sin(2 * np.pi * freq * 8.93 * t) * expdec(len(t), 0.03))
    click = rng.normal(0, 1, len(t)) * expdec(len(t), 0.002) * 0.3
    return (s + click) * vel * env(len(t), 0.001, 0.02)


def place(buf, sig, at):
    i = int(at * SR)
    j = min(len(buf), i + len(sig))
    buf[i:j] += sig[:j - i]


# ---------------------------------------------------------------- weapons
def gunshot(low, tail, crack):
    n = int(SR * (0.15 + tail))
    t = np.arange(n) / SR
    noise = rng.normal(0, 1, n)
    body = lowpass(noise, 2500) * expdec(n, 0.03) * 1.5
    snap = highpass(noise, 3000) * expdec(n, 0.004) * crack
    f = low * (1 + 2.5 * np.exp(-t * 40))
    thump = np.sin(2 * np.pi * np.cumsum(f) / SR) * expdec(n, 0.07) * 1.4
    tail_n = lowpass(noise, 900) * expdec(n, tail / 3) * 0.5
    s = body + snap + thump + tail_n
    s = np.tanh(s * 2.0)
    return reverb(s, 0.35, tail + 0.4)


def click(n_len=0.03, tone=3000, amp=1.0):
    n = int(SR * n_len)
    t = np.arange(n) / SR
    return (highpass(rng.normal(0, 1, n), 1500) * expdec(n, 0.003)
            + 0.6 * np.sin(2 * np.pi * tone * t) * expdec(n, 0.006)) * amp


def reload_sound():
    buf = np.zeros(int(SR * 1.1))
    place(buf, click(0.04, 1800, 0.9), 0.02)          # mag release
    slide = lowpass(rng.normal(0, 1, int(SR * 0.18)), 1800) * env(int(SR * 0.18), 0.02, 0.06) * 0.35
    place(buf, slide, 0.08)                            # mag out
    place(buf, click(0.05, 1200, 1.2), 0.48)           # mag seated
    place(buf, click(0.03, 2600, 0.5), 0.52)
    place(buf, lowpass(rng.normal(0, 1, int(SR * 0.08)), 2500) * 0.5, 0.78)  # charging handle back
    place(buf, click(0.05, 1500, 1.3), 0.88)           # bolt forward
    return reverb(buf, 0.12, 0.3)


# ---------------------------------------------------------------- Miss Pip
def pip_song():
    """Original: a bouncy music-box phrase that climbs, stalls on a wrong note, and stops dead."""
    bpm = 135
    beat = 60 / bpm
    # (midi, beats)
    melody = [(76, .5), (79, .5), (81, 1), (79, .5), (76, .5), (74, 1),
              (76, .5), (79, .5), (84, .75), (83, .25), (81, .5), (79, .5),
              (78, .5), (79, .5), (81, .5), (78, 1.5)]
    total = sum(b for _, b in melody) * beat
    buf = np.zeros(int(SR * (total + 0.05)))
    at = 0.0
    for i, (m, b) in enumerate(melody):
        place(buf, music_box_note(midi(m), 1.2, 0.9), at)
        if i % 2 == 0:
            place(buf, music_box_note(midi(m - 24), 1.0, 0.35), at)  # left-hand bass
        at += b * beat
    # A faint warped tape-hiss bed so it feels like it's coming out of the doll.
    hiss = lowpass(rng.normal(0, 1, len(buf)), 4000) * 0.02
    buf = buf + hiss
    # Sharp stop: cut, with a 6 ms declick only.
    cut = len(buf)
    buf[-int(SR * 0.006):] *= np.linspace(1, 0, int(SR * 0.006))
    return buf[:cut]


def pip_scan():
    n = int(SR * 0.6)
    t = np.arange(n) / SR
    f = 70 + 260 * np.clip(t / 0.4, 0, 1) ** 0.7
    saw = 2 * ((np.cumsum(f) / SR) % 1) - 1
    whirr = lowpass(saw, 1800) * env(n, 0.01, 0.1) * (t < 0.42)
    grind = lowpass(rng.normal(0, 1, n), 2500) * 0.15 * (t < 0.42)
    s = whirr + grind
    place(s, click(0.06, 900, 2.0), 0.42)
    place(s, click(0.04, 2400, 1.0), 0.45)
    return reverb(s, 0.25, 0.6)


# ---------------------------------------------------------------- facility
def bell():
    n = int(SR * 1.6)
    t = np.arange(n) / SR
    ring = (np.sin(2 * np.pi * 1180 * t) + 0.6 * np.sin(2 * np.pi * 2960 * t) + 0.3 * np.sin(2 * np.pi * 4100 * t))
    clapper = 0.5 + 0.5 * np.sign(np.sin(2 * np.pi * 24 * t))
    s = ring * (0.4 + 0.6 * clapper) * env(n, 0.005, 0.5) * (t < 1.1)
    return reverb(s, 0.4, 1.0)


def alarm():
    n = int(SR * 2.4)
    t = np.arange(n) / SR
    f = 650 + 500 * (0.5 - 0.5 * np.cos(2 * np.pi * t / 1.2))
    ph = np.cumsum(f) / SR
    s = np.sign(np.sin(2 * np.pi * ph)) * 0.5 + np.sin(2 * np.pi * ph * 2) * 0.3
    s = lowpass(s, 3500) * env(n, 0.02, 0.15)
    return reverb(s, 0.3, 0.8)


def chime_note(freq, dur):
    t = t_axis(dur)
    return (np.sin(2 * np.pi * freq * t) * expdec(len(t), 0.7)
            + 0.3 * np.sin(2 * np.pi * freq * 2 * t) * expdec(len(t), 0.4)
            + 0.15 * np.sin(2 * np.pi * freq * 3.01 * t) * expdec(len(t), 0.2)) * env(len(t), 0.004, 0.1)


def announce():
    buf = np.zeros(int(SR * 2.0))
    for i, m in enumerate((72, 76, 79)):
        place(buf, chime_note(midi(m), 1.4), i * 0.28)
    return reverb(buf, 0.45, 1.4)


def music_box():
    """Original lullaby phrase in a minor key, slower and sadder than Pip's song."""
    beat = 0.42
    melody = [(69, 1), (72, 1), (76, 2), (74, 1), (72, 1), (71, 2), (72, 1), (69, 1), (71, 1), (68, 1), (69, 4)]
    buf = np.zeros(int(SR * (sum(b for _, b in melody) * beat + 1.5)))
    at = 0.0
    for m, b in melody:
        place(buf, music_box_note(midi(m), 1.6, 0.8), at)
        place(buf, music_box_note(midi(m - 12), 1.4, 0.25), at)
        at += b * beat
    return reverb(buf, 0.35, 1.2)


def waltz():
    """Original 3/4 waltz (accordion-ish lead over oom-pah-pah) for Mingle. ~19 s, loops cleanly."""
    bpm = 156
    beat = 60 / bpm
    bars = 16
    total = bars * 3 * beat
    n = int(SR * total)
    buf = np.zeros(n)
    # chord roots per bar (G major): G D Em C | G D C D | G Bm C Am | G D G G
    roots = [55, 50, 52, 48, 55, 50, 48, 50, 55, 47, 48, 45, 55, 50, 55, 55]
    minor = {52, 47, 45}

    def tone(freq, dur, kind):
        t = t_axis(dur)
        if kind == "bass":
            s = np.sin(2 * np.pi * freq * t) + 0.3 * np.sin(4 * np.pi * freq * t)
            return s * expdec(len(t), 0.25) * env(len(t), 0.005, 0.05)
        if kind == "chord":
            s = sum(np.sin(2 * np.pi * f * t) for f in freq)
            return lowpass(np.sign(s) * 0.3 + s * 0.2, 2500) * expdec(len(t), 0.12) * env(len(t), 0.004, 0.05)
        vib = 1 + 0.006 * np.sin(2 * np.pi * 5.5 * t)
        ph = np.cumsum(freq * vib) / SR
        s = (np.sign(np.sin(2 * np.pi * ph)) * 0.35 + np.sin(2 * np.pi * ph) * 0.6 + 0.25 * np.sin(2 * np.pi * ph * 1.005))
        return lowpass(s, 3000) * env(len(t), 0.02, 0.06)

    for bar, r in enumerate(roots):
        t0 = bar * 3 * beat
        place(buf, tone(midi(r - 12), beat * 0.9, "bass") * 0.9, t0)
        third = r + (3 if r in minor else 4)
        chord = [midi(r), midi(third), midi(r + 7)]
        place(buf, tone(chord, beat * 0.5, "chord") * 0.35, t0 + beat)
        place(buf, tone(chord, beat * 0.5, "chord") * 0.35, t0 + 2 * beat)
    # melody: (midi, beats); 48 beats total
    mel = [(74, 2), (71, 1), (79, 2), (78, 1), (76, 1.5), (74, .5), (72, 1), (71, 3),
           (74, 2), (71, 1), (72, 1), (74, 1), (76, 1), (78, 3), (74, 3),
           (79, 2), (78, 1), (74, 2), (71, 1), (72, 1.5), (74, .5), (76, 1), (69, 3),
           (71, 1), (72, 1), (74, 1), (78, 2), (76, 1), (79, 3), (79, 2), (-1, 1)]
    at = 0.0
    for m, b in mel:
        if m > 0:
            place(buf, tone(midi(m), b * beat * 0.95, "lead") * 0.5, at)
        at += b * beat
    # Gentle loop-friendly edges.
    fade = int(SR * 0.03)
    buf[:fade] *= np.linspace(0, 1, fade)
    buf[-fade:] *= np.linspace(1, 0, fade)
    return buf


# ---------------------------------------------------------------- misc
def drum():
    n = int(SR * 0.7)
    t = np.arange(n) / SR
    f = 55 + 90 * np.exp(-t * 30)
    s = np.sin(2 * np.pi * np.cumsum(f) / SR) * expdec(n, 0.18)
    s += lowpass(rng.normal(0, 1, n), 1500) * expdec(n, 0.02) * 0.6
    return reverb(np.tanh(s * 1.5), 0.3, 0.8)


def coin_rain():
    buf = np.zeros(int(SR * 2.0))
    for _ in range(70):
        at = rng.uniform(0, 1.6) ** 1.3
        f = rng.uniform(2200, 5200)
        t = t_axis(0.25)
        tink = (np.sin(2 * np.pi * f * t) + 0.5 * np.sin(2 * np.pi * f * 2.3 * t)) * expdec(len(t), 0.05)
        place(buf, tink * rng.uniform(0.2, 0.7), at)
    return reverb(buf, 0.3, 0.8)


def heartbeat():
    buf = np.zeros(int(SR * 0.9))

    def thump(f, amp):
        n = int(SR * 0.18)
        t = np.arange(n) / SR
        return np.sin(2 * np.pi * f * t) * expdec(n, 0.05) * env(n, 0.006, 0.03) * amp

    place(buf, thump(55, 1.0), 0.0)
    place(buf, thump(48, 0.7), 0.22)
    return lowpass(buf, 400)


def whoosh():
    n = int(SR * 0.8)
    t = np.arange(n) / SR
    s = rng.normal(0, 1, n)
    out = np.zeros(n)
    for i, cut in enumerate((400, 900, 1800, 3000)):
        band = lowpass(s, cut) - (lowpass(s, cut * 0.5) if i else 0)
        out += band * np.exp(-((t - 0.35 - i * 0.03) / 0.16) ** 2)
    return out


def sting():
    n = int(SR * 2.2)
    t = np.arange(n) / SR
    s = np.zeros(n)
    for m in (38, 45, 50, 51, 57):  # low cluster with a minor second
        f = midi(m)
        ph = np.cumsum(f * (1 + 0.003 * np.sin(2 * np.pi * 4 * t))) / SR
        s += (2 * (ph % 1) - 1) * 0.3
    s = lowpass(s, 1600) * env(n, 0.01, 0.8) * expdec(n, 0.9)
    d = drum()
    s[:min(n, len(d))] += d[:min(n, len(d))] * 0.8
    return reverb(s, 0.5, 1.6)


def main():
    write("rifle_shot", gunshot(85, 0.45, 1.0))
    write("pistol_shot", gunshot(60, 0.8, 0.7), 0.9)
    write("reload", reload_sound())
    write("dry_fire", np.concatenate([click(0.03, 2800, 1.0), np.zeros(int(SR * 0.05))]), 0.6)
    write("pip_song", pip_song())
    write("pip_scan", pip_scan())
    write("bell", bell(), 0.7)
    write("alarm", alarm(), 0.7)
    write("announce", announce(), 0.7)
    write("music_box", music_box(), 0.7)
    write("waltz", waltz(), 0.75)
    write("drum", drum())
    write("coin_rain", coin_rain(), 0.7)
    write("heartbeat", heartbeat(), 0.9)
    write("whoosh", whoosh(), 0.7)
    write("sting", sting(), 0.85)


if __name__ == "__main__":
    main()
