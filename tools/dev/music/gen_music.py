#!/usr/bin/env python3
"""
Tokito Launcher: renders the original menu music.

Everything here is synthesized from scratch (oscillators, noise, filters). There are no samples and no copied
melodies: the tracks only follow the common "killstreak" energy (fast tempo, pumping bass, big drops) with
original chord progressions and patterns.

usage: gen_music.py <out_dir> [track_id ...]      (writes <out_dir>/<id>.ogg, needs ffmpeg with libvorbis)
"""
import functools
import os
import subprocess
import sys
import wave

import numpy as np
from scipy import signal

SR = 44100
RNG = np.random.default_rng(20261128)


def hz(m):
    return 440.0 * 2.0 ** ((m - 69) / 12.0)


# --------------------------------------------------------------------------------------------- filters
@functools.lru_cache(maxsize=256)
def _sos(kind, fc, order):
    fc = min(float(fc), SR * 0.45)
    return signal.butter(order, fc, kind, fs=SR, output="sos")


def lp(x, fc, order=2):
    return signal.sosfilt(_sos("low", round(fc, 1), order), x)


def hp(x, fc, order=2):
    return signal.sosfilt(_sos("high", round(fc, 1), order), x)


# --------------------------------------------------------------------------------------------- oscillators
def osc_saw(freq, n, phase=0.0):
    f = np.broadcast_to(np.asarray(freq, dtype=np.float64), (n,))
    dt = f / SR
    ph = (phase + np.cumsum(dt)) % 1.0
    y = 2.0 * ph - 1.0
    m = ph < dt
    x = ph[m] / dt[m]
    y[m] -= x + x - x * x - 1.0
    m = ph > 1.0 - dt
    x = (ph[m] - 1.0) / dt[m]
    y[m] -= x * x + x + x + 1.0
    return y


def osc_pulse(freq, n, width=0.5, phase=0.0):
    y = osc_saw(freq, n, phase) - osc_saw(freq, n, phase + width)
    return y - y.mean()


def osc_sine(freq, n, phase=0.0):
    f = np.broadcast_to(np.asarray(freq, dtype=np.float64), (n,))
    return np.sin(2.0 * np.pi * (phase + np.cumsum(f) / SR))


def osc_tri(freq, n, phase=0.0):
    f = np.broadcast_to(np.asarray(freq, dtype=np.float64), (n,))
    ph = (phase + np.cumsum(f) / SR) % 1.0
    return 4.0 * np.abs(ph - 0.5) - 1.0


def tarr(n):
    return np.arange(n) / SR


def edge(n, a=0.003, r=0.012):
    """short fade in and out, so a note never clicks"""
    e = np.ones(n)
    na = min(int(a * SR), n // 2)
    nr = min(int(r * SR), n // 2)
    if na > 0:
        e[:na] = np.linspace(0, 1, na)
    if nr > 0:
        e[n - nr:] *= np.linspace(1, 0, nr)
    return e


# --------------------------------------------------------------------------------------------- mixer
class Buf:
    def __init__(self, n):
        self.n = n
        self.l = np.zeros(n)
        self.r = np.zeros(n)

    def add(self, x, start, gain=1.0, pan=0.0):
        ang = (pan + 1.0) * np.pi / 4.0
        l = x * np.cos(ang) * gain
        r = x * np.sin(ang) * gain
        m = len(x)
        start = int(start) % self.n
        k = min(m, self.n - start)
        self.l[start:start + k] += l[:k]
        self.r[start:start + k] += r[:k]
        rest = m - k
        if rest > 0:  # the end of the note wraps to the start: the loop is seamless
            rest = min(rest, self.n)
            self.l[:rest] += l[k:k + rest]
            self.r[:rest] += r[k:k + rest]


# --------------------------------------------------------------------------------------------- drums
def mk_kick(f0=50.0, sweep=140.0, tail=0.34, punch=1.2, body=0.17):
    n = int(tail * SR)
    t = tarr(n)
    f = f0 + sweep * np.exp(-t / 0.032)
    y = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / body)
    y += RNG.standard_normal(n) * np.exp(-t / 0.004) * 0.22
    y = np.tanh(y * punch * 1.3)
    return y * edge(n, 0.0008, 0.04)


def mk_snare(tail=0.26, tone=188.0, noise=0.95):
    n = int(tail * SR)
    t = tarr(n)
    nz = hp(RNG.standard_normal(n), 1300) * np.exp(-t / 0.085)
    bd = np.sin(2 * np.pi * np.cumsum(tone * (1 + 0.3 * np.exp(-t / 0.018))) / SR) * np.exp(-t / 0.05)
    return np.tanh((nz * noise + bd * 0.65) * 1.5) * edge(n, 0.0005, 0.03)


def mk_clap(tail=0.3):
    n = int(tail * SR)
    t = tarr(n)
    y = np.zeros(n)
    nz = lp(hp(RNG.standard_normal(n), 900), 5200)
    for k, off in enumerate((0.0, 0.011, 0.023)):
        s = int(off * SR)
        env = np.zeros(n)
        env[s:] = np.exp(-(t[:n - s]) / (0.012 if k < 2 else 0.09))
        y += nz * env
    return np.tanh(y * 0.9) * edge(n, 0.0005, 0.04)


def mk_hat(open_=False, bright=7200):
    n = int((0.32 if open_ else 0.07) * SR)
    t = tarr(n)
    y = hp(RNG.standard_normal(n), bright) * np.exp(-t / (0.11 if open_ else 0.02))
    return y * edge(n, 0.0004, 0.01)


def mk_crash(tail=2.2):
    n = int(tail * SR)
    t = tarr(n)
    y = hp(RNG.standard_normal(n), 3500) * np.exp(-t / 0.7)
    return y * edge(n, 0.0005, 0.2)


def mk_impact(tail=1.8, f=48.0):
    n = int(tail * SR)
    t = tarr(n)
    boom = np.sin(2 * np.pi * np.cumsum(f * (1 + 1.2 * np.exp(-t / 0.2))) / SR) * np.exp(-t / 0.7)
    nz = lp(RNG.standard_normal(n), 1800) * np.exp(-t / 0.25) * 0.5
    return np.tanh((boom + nz) * 1.4) * edge(n, 0.0005, 0.3)


def mk_riser(n, f_from=200.0, f_to=2400.0):
    t = tarr(n)
    ramp = np.linspace(0, 1, n)
    nz = hp(RNG.standard_normal(n), 1800) * ramp ** 2.2
    glide = f_from * (f_to / f_from) ** ramp
    saw = lp(osc_saw(glide, n), 3200) * ramp ** 1.6 * 0.45
    return (nz * 0.55 + saw) * edge(n, 0.01, 0.02)


def mk_reverse_crash(n):
    c = mk_crash(2.0)
    c = c[: int(1.6 * SR)][::-1]
    if len(c) > n:
        c = c[-n:]
    return np.concatenate([np.zeros(n - len(c)), c])


# --------------------------------------------------------------------------------------------- voices
def v_bass(freq, n, kind, bpm):
    t = tarr(n)
    sub = np.sin(2 * np.pi * freq * t)
    if kind == "saw":
        s = osc_saw(freq, n) * 0.65 + osc_pulse(freq, n, 0.5) * 0.35
        k = np.exp(-t / 0.10)
        y = lp(s, 450) * (1 - k) + lp(s, 3400) * k
        y = np.tanh(y * 1.6) * 0.8 + sub * 0.75
    elif kind == "808":
        f = freq * (1 + 0.9 * np.exp(-t / 0.03))
        y = np.tanh(2.4 * np.sin(2 * np.pi * np.cumsum(f) / SR)) * np.exp(-t / 1.1)
        y += 0.15 * np.sin(2 * np.pi * np.cumsum(f * 2) / SR) * np.exp(-t / 0.2)
    elif kind == "wobble":
        s = osc_saw(freq, n) * 0.7 + osc_saw(freq * 2 ** (9 / 1200), n, 0.3) * 0.5
        rate = bpm / 60.0 * 2.0
        lfo = 0.5 + 0.5 * np.sin(2 * np.pi * rate * t - np.pi / 2)
        y = lp(s, 240) * (1 - lfo) + lp(s, 2600) * lfo
        y = np.tanh(y * 2.4) * 0.75 + sub * 0.6
    elif kind == "reese":
        s = sum(osc_saw(freq * 2 ** (d / 1200), n, phase=RNG.random()) for d in (-19, -7, 7, 19)) / 4
        y = lp(s, 900) * 0.95 + sub * 0.5
        y = np.tanh(y * 1.5)
    elif kind == "tri":
        y = osc_tri(freq, n) * 0.9
    else:  # sine
        y = sub
    return y * edge(n, 0.004, 0.02)


def v_supersaw(freq, n, voices=7, spread=16.0, cutoff=7500, a=0.004, r=0.07, tau=None, cut_env=None):
    det = np.linspace(-spread, spread, voices)
    s = sum(osc_saw(freq * 2 ** (d / 1200), n, phase=RNG.random()) for d in det) / voices
    if cut_env is not None:
        t = tarr(n)
        k = np.exp(-t / cut_env)
        s = lp(s, cutoff * 0.25) * (1 - k) + lp(s, cutoff) * k
    else:
        s = lp(s, cutoff)
    y = s * edge(n, a, r)
    if tau:
        y *= np.exp(-tarr(n) / tau)
    return y


def v_pluck(freq, n, tau=0.16, cutoff=6000):
    s = (osc_saw(freq, n) + osc_saw(freq * 1.004, n, 0.2)) * 0.5
    t = tarr(n)
    k = np.exp(-t / 0.05)
    s = lp(s, cutoff * 0.18) * (1 - k) + lp(s, cutoff) * k
    return s * np.exp(-t / tau) * edge(n, 0.002, 0.02)


def v_keys(freq, n):
    t = tarr(n)
    idx = 1.5 * np.exp(-t / 0.4) + 0.15
    mod = np.sin(2 * np.pi * freq * 1.0 * t)
    y = np.sin(2 * np.pi * freq * t + idx * mod) * np.exp(-t / 1.1)
    y += 0.18 * np.sin(2 * np.pi * freq * 2 * t) * np.exp(-t / 0.5)
    return y * edge(n, 0.004, 0.05)


def v_chip(freq, n, width=0.25, tau=0.2):
    y = osc_pulse(freq, n, width)
    t = tarr(n)
    return y * (0.35 + 0.65 * np.exp(-t / tau)) * edge(n, 0.001, 0.01)


def v_pad(freq, n, cutoff=1500):
    return v_supersaw(freq, n, voices=5, spread=14, cutoff=cutoff, a=0.5, r=0.7)


def v_brass(freq, n):
    y = v_supersaw(freq, n, voices=5, spread=9, cutoff=3600, a=0.03, r=0.12, cut_env=0.35)
    return np.tanh(y * 1.6)


# --------------------------------------------------------------------------------------------- music helpers
def chord(root, q):
    return [root, root + (3 if q == "m" else 4), root + 7]


def tones(root, q):
    third = 3 if q == "m" else 4
    return [root, root + third, root + 7, root + 12, root + 12 + third, root + 19, root + 24]


PROGS = {
    "A": [(0, "m"), (8, "M"), (3, "M"), (10, "M")],      # i VI III VII
    "B": [(0, "m"), (5, "m"), (8, "M"), (7, "M")],       # i iv VI V
    "C": [(0, "m"), (10, "M"), (8, "M"), (10, "M")],     # i VII VI VII
    "D": [(0, "m"), (3, "M"), (10, "M"), (8, "M")],      # i III VII VI
    "E": [(0, "m"), (8, "M"), (10, "M"), (7, "M")],      # i VI VII V
}

ARP = [
    [0, 1, 2, 3, 2, 1, 2, 3, 4, 3, 2, 3, 2, 1, 0, 1],
    [0, 2, 1, 3, 2, 4, 3, 5, 4, 3, 2, 1, 2, 3, 1, 0],
    [3, 4, 5, 4, 3, 4, 2, 3, 4, 5, 6, 5, 4, 3, 2, 3],
]
HOOK = [(0, 4, 4), (4, 3, 2), (6, 4, 2), (8, 5, 4), (12, 4, 2), (14, 3, 2)]  # step, tone index, length (steps)

DRUMS = {
    "four": dict(kick={0, 4, 8, 12}, snare={4, 12}, hat={2, 6, 10, 14}, hat16=False, openhat={14}),
    "trap": dict(kick={0, 7, 11}, snare={8}, hat=set(range(16)), hat16=True, openhat={15}),
    "break": dict(kick={0, 6, 10}, snare={4, 12}, hat={0, 2, 4, 6, 8, 10, 12, 14}, hat16=False, openhat={15}),
    "dnb": dict(kick={0, 10}, snare={4, 12}, hat={2, 6, 10, 14}, hat16=True, openhat={7}),
    "lofi": dict(kick={0, 7, 10}, snare={4, 12}, hat={0, 2, 4, 6, 8, 10, 12, 14}, hat16=False, openhat=set()),
}

# (step, length in steps, semitones above the chord root)
BASSP = {
    "offbeat": [(0, 2, 0), (2, 2, 0), (6, 2, 0), (8, 2, 0), (10, 2, 0), (14, 2, 12)],
    "slide808": [(0, 6, 0), (7, 3, 0), (10, 6, 0)],
    "long": [(0, 8, 0), (8, 8, 0)],
    "wob": [(0, 6, 0), (6, 2, 12), (8, 6, 0), (14, 2, 7)],
    "reese": [(0, 10, 0), (10, 6, 7)],
    "walk": [(0, 4, 0), (4, 4, 7), (8, 4, 0), (12, 4, 12)],
}

STAB_STEPS = {0, 3, 6, 10, 12}


def render(spec):
    bpm = spec["bpm"]
    step = 60.0 / bpm / 4.0 * SR
    bars = spec["bars"]
    n = int(round(bars * 16 * step))
    prog = PROGS[spec["prog"]]
    key = spec["key"]
    style = DRUMS[spec["drums"]]
    kinds = spec.get("bass", "saw")
    lead_kind = spec.get("lead", "supersaw")
    swing = spec.get("swing", 0.0)

    def pos(bar, st):
        sw = swing * step if (st % 2 == 1) else 0.0
        return int(round((bar * 16 + st) * step + sw))

    # drum samples
    kick_s = mk_kick(**spec.get("kick", {}))
    snare_s = mk_snare(**spec.get("snare", {}))
    clap_s = mk_clap()
    hat_c = mk_hat(False, spec.get("hat_bright", 7200))
    hat_o = mk_hat(True, spec.get("hat_bright", 7200))
    crash_s = mk_crash()
    impact_s = mk_impact()

    drums = Buf(n)      # kick, hats (no sidechain)
    snr = Buf(n)        # snare + clap (goes to the reverb too)
    bass = Buf(n)
    lead = Buf(n)
    pad = Buf(n)
    fx = Buf(n)
    kicks = []

    layers = []
    for count, names in spec["sections"]:
        layers += [names] * count
    layers = layers[:bars]

    prev_names = set()
    for bar in range(bars):
        names = layers[bar]
        first = names - prev_names  # layers that start in this bar
        prev_names = names
        root_off, q = prog[bar % len(prog)]
        root = key + root_off
        tn_lead = tones(root + 36, q)       # lead register
        tn_stab = tones(root + 24, q)
        ch_pad = chord(root + 24, q)

        # ---- drums
        if "kick" in names or "kick_soft" in names:
            soft = "kick_soft" in names and "kick" not in names
            ks = style["kick"] if not soft else {0, 4, 8, 12}
            for s in sorted(ks):
                p = pos(bar, s)
                drums.add(kick_s, p, 0.55 if soft else 1.0)
                kicks.append(p)
        if "snare" in names:
            for s in sorted(style["snare"]):
                p = pos(bar, s)
                snr.add(snare_s, p, 0.8)
                if spec["drums"] in ("four", "break"):
                    snr.add(clap_s, p, 0.45)
            if spec["drums"] == "break":
                snr.add(snare_s, pos(bar, 15), 0.25)
        if "hat" in names or "hat_soft" in names:
            g = 0.22 if "hat_soft" in names and "hat" not in names else 0.34
            for s in range(16):
                if s in style["hat"]:
                    drums.add(hat_o if s in style["openhat"] else hat_c, pos(bar, s), g * (1.0 if s % 4 == 2 else 0.8))
                elif style["hat16"]:
                    drums.add(hat_c, pos(bar, s), g * 0.45)
        if "roll" in names and (bar + 1 == bars or "roll" not in layers[min(bar + 1, bars - 1)]):
            for s, v in ((0, .35), (4, .45), (8, .55), (10, .6), (12, .7), (13, .75), (14, .85), (15, 1.0)):
                snr.add(snare_s, pos(bar, s), v * 0.8)
        if "crash" in first:
            drums.add(crash_s, pos(bar, 0), 0.5)
            fx.add(impact_s, pos(bar, 0), 0.55)
        if "crash2" in names and bar % 2 == 0:
            drums.add(crash_s, pos(bar, 0), 0.32)

        # ---- risers: the last two bars of a build
        if "riser" in names and (bar + 1 == bars or "riser" not in layers[min(bar + 1, bars - 1)]):
            ln = int(2 * 16 * step)
            start = pos(bar, 0) - int(16 * step)
            fx.add(mk_riser(ln), start, 0.42)
            fx.add(mk_reverse_crash(int(16 * step)), pos(bar, 0), 0.3)

        # ---- bass
        if "bass" in names:
            kind = kinds
            for s, ln, off in BASSP[spec.get("bassp", "offbeat")]:
                f = hz(root + off + (0 if kind != "808" else 0))
                dur = int(ln * step * (0.92 if kind != "reese" else 1.0))
                bass.add(v_bass(f, dur, kind, bpm), pos(bar, s), spec.get("bass_gain", 0.9))
        # ---- pad
        if "pad" in names:
            for m in ch_pad:
                pad.add(v_pad(hz(m), int(16 * step * 1.0)), pos(bar, 0), spec.get("pad_gain", 0.11), pan=RNG.uniform(-.5, .5))
        # ---- arpeggio
        if "arp" in names or "arp_soft" in names:
            patt = ARP[spec.get("arp", 0)]
            g = spec.get("arp_gain", 0.26) * (0.55 if ("arp_soft" in names and "arp" not in names) else 1.0)
            for s in range(16):
                m = tn_lead[patt[s] % len(tn_lead)]
                f = hz(m)
                dur = int(step * 1.6)
                if lead_kind == "chip":
                    note = v_chip(f, dur, spec.get("width", 0.25), 0.09)
                else:
                    note = v_pluck(f, dur, 0.13, 6500)
                lead.add(note, pos(bar, s), g * (1.0 if s % 4 == 0 else 0.78), pan=-0.3 if s % 2 else 0.3)
        # ---- stabs / brass
        if "stab" in names:
            steps = spec.get("stab_steps", STAB_STEPS)
            for s in sorted(steps):
                for m in chord(root + 24, q):
                    dur = int(step * 1.8)
                    if lead_kind == "brass":
                        lead.add(v_brass(hz(m), int(step * 3.2)), pos(bar, s), spec.get("stab_gain", 0.12), pan=RNG.uniform(-.4, .4))
                    elif lead_kind == "chip":
                        lead.add(v_chip(hz(m), dur, 0.5, 0.1), pos(bar, s), spec.get("stab_gain", 0.12) * 0.8)
                    else:
                        lead.add(v_supersaw(hz(m), dur, tau=0.28, cutoff=5200), pos(bar, s), spec.get("stab_gain", 0.12), pan=RNG.uniform(-.4, .4))
        # ---- melody (the hook)
        if "melody" in names:
            for s, ti, ln in HOOK:
                m = tn_lead[(ti + spec.get("hook_shift", 0)) % len(tn_lead)]
                dur = int(ln * step * 0.95)
                if lead_kind == "chip":
                    note = v_chip(hz(m), dur, 0.5, 0.3)
                elif spec.get("hook_voice") == "keys":
                    note = v_keys(hz(m), int(ln * step * 1.6))
                else:
                    note = v_supersaw(hz(m), dur, voices=7, spread=14, cutoff=6200, a=0.01, r=0.1)
                lead.add(note, pos(bar, s), spec.get("hook_gain", 0.2), pan=0.0)
        # ---- electric piano chords (lo-fi)
        if "keys" in names:
            voicing = [root + 12, root + 12 + (3 if q == "m" else 4), root + 12 + 7, root + 12 + 10 if q == "m" else root + 12 + 11]
            for i, m in enumerate(voicing):
                lead.add(v_keys(hz(m + 12), int(step * 12)), pos(bar, 0) + int(i * 0.012 * SR), 0.16, pan=-0.2 + 0.13 * i)
            for i, m in enumerate(voicing[:3]):
                lead.add(v_keys(hz(m + 12), int(step * 6)), pos(bar, 8) + int(i * 0.012 * SR), 0.12, pan=-0.2 + 0.13 * i)

    # ---- vinyl crackle (lo-fi)
    crackle = np.zeros(n)
    if spec.get("crackle"):
        idx = RNG.integers(0, n, size=int(n / SR * 22))
        crackle[idx] = RNG.uniform(-1, 1, size=len(idx))
        crackle = hp(lp(crackle, 7000), 600) * 0.05

    # ---- sidechain: the bass, pads and leads breathe with the kick
    duck = np.ones(n)
    depth = spec.get("duck", 0.7)
    seg = int(0.34 * SR)
    env = 1.0 - depth * np.exp(-np.arange(seg) / (0.11 * SR))
    for p in kicks:
        a = p % n
        k = min(seg, n - a)
        duck[a:a + k] = np.minimum(duck[a:a + k], env[:k])

    # ---- reverb send (snare, leads, pads)
    def reverb(xl, xr, decay, wet):
        nir = int(decay * 1.7 * SR)
        t = tarr(nir)
        irl = lp(RNG.standard_normal(nir) * np.exp(-t / (decay / 3.0)), 5500)
        irr = lp(RNG.standard_normal(nir) * np.exp(-t / (decay / 3.0)), 5500)
        irl /= np.sqrt(np.sum(irl ** 2)) + 1e-9
        irr /= np.sqrt(np.sum(irr ** 2)) + 1e-9
        out = []
        for x, ir in ((xl, irl), (xr, irr)):
            y = signal.fftconvolve(x, ir)
            o = y[:n].copy()
            tail = y[n:]
            o[:len(tail)] += tail
            out.append(o * wet)
        return out

    send_l = snr.l * 0.5 + lead.l * 0.5 + pad.l * 0.4
    send_r = snr.r * 0.5 + lead.r * 0.5 + pad.r * 0.4
    rl, rr = reverb(send_l, send_r, spec.get("reverb", 1.3), spec.get("wet", 0.55))

    # a small speaker (a phone) can not play the lowest octaves: the bass and the kick also get upper harmonics, so they
    # are still heard there
    def enhance(x):
        return hp(np.tanh(lp(x, 220) * 3.5), 150) * 0.3

    L = (drums.l + enhance(drums.l) * 0.7 + snr.l + fx.l + crackle
         + (bass.l + lead.l + pad.l + enhance(bass.l)) * duck + rl)
    R = (drums.r + enhance(drums.r) * 0.7 + snr.r + fx.r + crackle
         + (bass.r + lead.r + pad.r + enhance(bass.r)) * duck + rr)

    # ---- master: low cut, glue, loudness
    out = np.stack([hp(L, 28), hp(R, 28)], axis=1)
    if spec.get("crush"):
        bits = spec["crush"]
        out = np.round(out * (2 ** (bits - 1))) / (2 ** (bits - 1))
        out = out.repeat(1, axis=0)
    rms = np.sqrt(np.mean(out ** 2)) + 1e-9
    out = out * (spec.get("rms", 0.16) / rms)
    out = np.tanh(out * spec.get("drive", 1.25)) / np.tanh(spec.get("drive", 1.25))
    peak = np.max(np.abs(out))
    out = out * (0.89 / peak)
    return out, n


def write_ogg(out, path):
    wav = path[:-4] + ".wav"
    pcm = np.clip(out * 32767.0, -32768, 32767).astype(np.int16)
    with wave.open(wav, "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(pcm.tobytes())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-c:a", "libvorbis", "-q:a", "2.5", path], check=True)
    os.remove(wav)


S_KILL = [
    (4, {"pad", "hat_soft", "arp_soft"}),                                                         # 0-3   intro
    (3, {"pad", "kick", "hat", "arp", "riser"}),                                                  # 4-6   build
    (1, {"pad", "kick", "hat", "arp", "riser", "roll"}),                                          # 7     snare roll
    (7, {"kick", "snare", "hat", "bass", "arp", "stab", "pad", "crash"}),                         # 8-14  drop A
    (1, {"kick", "snare", "hat", "bass", "arp", "stab", "pad", "roll"}),                          # 15    fill
    (4, {"pad", "melody", "hat_soft", "riser"}),                                                  # 16-19 break
    (4, {"kick", "snare", "hat", "bass", "arp", "stab", "pad", "melody", "crash"}),               # 20-23 drop B
    (4, {"kick", "snare", "hat", "bass", "arp", "stab", "pad", "melody", "crash2"}),              # 24-27
    (4, {"pad", "kick_soft", "hat", "arp_soft"}),                                                 # 28-31 outro
]

SPECS = {
    # ------------------------------------------------------------ killstreak tiers (more intense each time)
    "tk_streak_05": dict(bpm=140, key=33, prog="A", drums="four", bass="saw", bassp="offbeat", bars=32, arp=0,
                         sections=S_KILL, duck=0.65, lead="pluck", reverb=1.2),
    "tk_streak_10": dict(bpm=150, key=29, prog="B", drums="trap", bass="808", bassp="slide808", bars=32, arp=1,
                         sections=S_KILL, duck=0.55, lead="supersaw", bass_gain=0.85, hat_bright=8000, arp_gain=0.36, stab_gain=0.18),
    "tk_streak_25": dict(bpm=160, key=38 - 12, prog="C", drums="break", bass="wobble", bassp="wob", bars=32, arp=2,
                         sections=S_KILL, duck=0.75, lead="pluck", kick=dict(punch=1.5), stab_gain=0.14),
    "tk_streak_50": dict(bpm=170, key=28, prog="D", drums="dnb", bass="reese", bassp="reese", bars=32, arp=1,
                         sections=S_KILL, duck=0.6, lead="supersaw", stab_gain=0.14, bass_gain=1.0, drive=1.5),
    "tk_streak_100": dict(bpm=174, key=31, prog="E", drums="dnb", bass="reese", bassp="reese", bars=32, arp=2,
                          lead="brass", stab_steps={0, 6, 12}, stab_gain=0.16, duck=0.6, drive=1.7, bass_gain=1.0,
                          sections=[(s[0], s[1] | ({"crash2", "melody"} if "bass" in s[1] else set())) for s in S_KILL]),
    # ------------------------------------------------------------ chill
    "tk_chill_horizonte": dict(bpm=84, key=36, prog="B", drums="lofi", bass="sine", bassp="walk", bars=24, swing=0.12,
                               sections=[(2, {"pad", "keys"}), (6, {"kick", "snare", "hat", "bass", "keys", "pad"}),
                                         (8, {"kick", "snare", "hat", "bass", "keys", "pad", "melody"}),
                                         (6, {"kick", "snare", "hat", "bass", "keys", "pad"}), (2, {"pad", "keys"})],
                               hook_voice="keys", hook_gain=0.16, duck=0.3, crackle=True, reverb=1.8, wet=0.7,
                               kick=dict(f0=46, sweep=80, punch=0.8), hat_bright=6000, rms=0.11, drive=1.1, bass_gain=0.8),
    "tk_chill_luar": dict(bpm=76, key=34, prog="D", drums="lofi", bass="sine", bassp="long", bars=24, swing=0.14,
                          sections=[(2, {"pad", "keys"}), (6, {"kick", "snare", "hat", "bass", "keys", "pad"}),
                                    (8, {"kick", "snare", "hat", "bass", "keys", "pad", "melody"}),
                                    (6, {"kick", "snare", "hat", "bass", "keys", "pad"}), (2, {"pad", "keys"})],
                          hook_voice="keys", hook_shift=1, hook_gain=0.15, duck=0.3, crackle=True, reverb=2.0, wet=0.75,
                          kick=dict(f0=44, sweep=70, punch=0.7), hat_bright=5600, rms=0.10, drive=1.1, bass_gain=0.8),
    # ------------------------------------------------------------ retro 8-bit
    "tk_retro_aventura": dict(bpm=138, key=45, prog="A", drums="four", bass="tri", bassp="offbeat", bars=32, lead="chip", arp=0,
                              sections=S_KILL, duck=0.25, width=0.25, arp_gain=0.17, stab_gain=0.09, hook_gain=0.14,
                              bass_gain=0.8, reverb=0.6, wet=0.25, crush=7, hat_bright=9000, rms=0.14),
    "tk_retro_nivel": dict(bpm=150, key=40, prog="E", drums="break", bass="tri", bassp="walk", bars=32, lead="chip", arp=2,
                           sections=S_KILL, duck=0.25, width=0.125, arp_gain=0.17, stab_gain=0.09, hook_gain=0.14,
                           bass_gain=0.8, reverb=0.6, wet=0.25, crush=7, hat_bright=9000, rms=0.14),
}


def main():
    out_dir = sys.argv[1]
    only = sys.argv[2:]
    os.makedirs(out_dir, exist_ok=True)
    for tid, spec in SPECS.items():
        if only and tid not in only:
            continue
        pcm, n = render(spec)
        path = os.path.join(out_dir, tid + ".ogg")
        write_ogg(pcm, path)
        dur = n / SR
        rms = 20 * np.log10(np.sqrt(np.mean(pcm ** 2)) + 1e-9)
        # the seam of the loop: the difference between the last and the first 20 ms
        seam = np.max(np.abs(pcm[-10:, 0] - pcm[:10, 0]))
        print(f"{tid}: {dur:.1f}s  rms {rms:.1f} dBFS  peak {np.max(np.abs(pcm)):.2f}  seam {seam:.3f}  "
              f"{os.path.getsize(path) // 1024} KB", flush=True)
        np.save(os.path.join(out_dir, tid + ".npy"), pcm[::8].astype(np.float32)) if os.environ.get("TK_KEEP") else None


if __name__ == "__main__":
    main()
