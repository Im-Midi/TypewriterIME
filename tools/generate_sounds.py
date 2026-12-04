#!/usr/bin/env python3
"""
Procedural mechanical typewriter sound effect synthesizer for TypewriterIME.
Generates 9 deterministic, zero-leading-silence, 44.1kHz 16-bit mono WAV files
into app/src/main/res/raw/ using physical acoustic modeling (100% original, MIT).
"""

import math
import os
import random
import struct
import wave

SAMPLE_RATE = 44100
OUT_DIR = os.path.join(
    os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
    "app", "src", "main", "res", "raw"
)


def write_wav(filename: str, samples: list[float]) -> None:
    os.makedirs(OUT_DIR, exist_ok=True)
    path = os.path.join(OUT_DIR, filename)
    peak = max((abs(s) for s in samples), default=1.0)
    scale = 0.92 / peak if peak > 1e-6 else 1.0
    pcm = bytearray()
    for s in samples:
        v = max(-1.0, min(1.0, s * scale))
        pcm.extend(struct.pack("<h", int(v * 32767)))
    with wave.open(path, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SAMPLE_RATE)
        wf.writeframes(bytes(pcm))
    print(f"Generated {filename} ({len(samples)} samples, {len(samples)/SAMPLE_RATE*1000:.1f}ms, {os.path.getsize(path)} bytes)")


def biquad_bandpass(samples: list[float], center_hz: float, q: float) -> list[float]:
    w0 = 2.0 * math.pi * center_hz / SAMPLE_RATE
    alpha = math.sin(w0) / (2.0 * q)
    b0 = alpha
    b1 = 0.0
    b2 = -alpha
    a0 = 1.0 + alpha
    a1 = -2.0 * math.cos(w0)
    a2 = 1.0 - alpha

    b0 /= a0
    b1 /= a0
    b2 /= a0
    a1 /= a0
    a2 /= a0

    out = [0.0] * len(samples)
    x1 = x2 = y1 = y2 = 0.0
    for i, x0 in enumerate(samples):
        y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        out[i] = y0
        x2, x1 = x1, x0
        y2, y1 = y1, y0
    return out


def synth_key_strike(seed: int, pitch_shift: float = 1.0) -> list[float]:
    rng = random.Random(seed)
    dur = 0.062
    n = int(SAMPLE_RATE * dur)
    raw_noise = [rng.uniform(-1.0, 1.0) for _ in range(n)]
    metal_noise = biquad_bandpass(raw_noise, 3150.0 * pitch_shift, 2.8)
    clack_noise = biquad_bandpass(raw_noise, 1450.0 * pitch_shift, 1.6)
    platen_noise = biquad_bandpass(raw_noise, 240.0 * pitch_shift, 1.4)

    samples = [0.0] * n
    f_metal1 = 2680.0 * pitch_shift
    f_metal2 = 4120.0 * pitch_shift
    f_platen = 215.0 * pitch_shift

    for i in range(n):
        t = i / SAMPLE_RATE
        # Immediate sharp impact transient (0..4ms)
        env_transient = math.exp(-t / 0.0022)
        # Platen rubber roller thud (0..18ms)
        env_platen = math.exp(-t / 0.0085)
        # Secondary keybar linkage rebound click (~14ms later)
        t2 = t - 0.0135
        env_rebound = math.exp(-t2 / 0.0045) if t2 >= 0.0 else 0.0

        sig = (
            1.65 * metal_noise[i] * env_transient
            + 0.95 * clack_noise[i] * math.exp(-t / 0.0055)
            + 0.72 * platen_noise[i] * env_platen
            + 0.34 * math.sin(2.0 * math.pi * f_metal1 * t) * math.exp(-t / 0.004)
            + 0.22 * math.sin(2.0 * math.pi * f_metal2 * t) * math.exp(-t / 0.0028)
            + 0.42 * math.sin(2.0 * math.pi * f_platen * t) * env_platen
            + 0.36 * clack_noise[i] * env_rebound
        )
        # Short smooth tail fade to prevent click at end
        if i > n - 120:
            sig *= (n - i) / 120.0
        samples[i] = sig
    return samples


def synth_spacebar() -> list[float]:
    rng = random.Random(202601)
    dur = 0.088
    n = int(SAMPLE_RATE * dur)
    raw = [rng.uniform(-1.0, 1.0) for _ in range(n)]
    body_n = biquad_bandpass(raw, 165.0, 1.5)
    bar_n = biquad_bandpass(raw, 980.0, 2.0)
    latch_n = biquad_bandpass(raw, 2400.0, 3.0)

    samples = [0.0] * n
    for i in range(n):
        t = i / SAMPLE_RATE
        env_body = math.exp(-t / 0.017)
        env_bar = math.exp(-t / 0.007)
        t2 = t - 0.022
        env_spring = math.exp(-t2 / 0.009) if t2 >= 0.0 else 0.0

        sig = (
            1.45 * body_n[i] * env_body
            + 0.85 * bar_n[i] * env_bar
            + 0.60 * math.sin(2.0 * math.pi * 132.0 * t) * env_body
            + 0.28 * math.sin(2.0 * math.pi * 265.0 * t) * math.exp(-t / 0.011)
            + 0.45 * latch_n[i] * env_spring
        )
        if i > n - 160:
            sig *= (n - i) / 160.0
        samples[i] = sig
    return samples


def synth_backspace() -> list[float]:
    rng = random.Random(202602)
    dur = 0.056
    n = int(SAMPLE_RATE * dur)
    raw = [rng.uniform(-1.0, 1.0) for _ in range(n)]
    pawl_n = biquad_bandpass(raw, 3600.0, 3.2)
    gear_n = biquad_bandpass(raw, 1750.0, 2.2)

    samples = [0.0] * n
    for i in range(n):
        t = i / SAMPLE_RATE
        # Crisp double-step escapement ratchet click
        e1 = math.exp(-t / 0.0026)
        t2 = t - 0.009
        e2 = math.exp(-t2 / 0.0038) if t2 >= 0.0 else 0.0
        sig = (
            1.5 * pawl_n[i] * e1
            + 0.85 * gear_n[i] * math.exp(-t / 0.006)
            + 0.40 * math.sin(2.0 * math.pi * 3100.0 * t) * e1
            + 0.95 * pawl_n[i] * e2
            + 0.30 * math.sin(2.0 * math.pi * 2350.0 * max(0.0, t2)) * e2
        )
        if i > n - 120:
            sig *= (n - i) / 120.0
        samples[i] = sig
    return samples


def synth_shift() -> list[float]:
    rng = random.Random(202603)
    dur = 0.072
    n = int(SAMPLE_RATE * dur)
    raw = [rng.uniform(-1.0, 1.0) for _ in range(n)]
    mech_n = biquad_bandpass(raw, 620.0, 1.8)
    click_n = biquad_bandpass(raw, 2100.0, 2.6)

    samples = [0.0] * n
    for i in range(n):
        t = i / SAMPLE_RATE
        e_low = math.exp(-t / 0.014)
        e_hi = math.exp(-t / 0.004)
        sig = (
            1.1 * mech_n[i] * e_low
            + 0.9 * click_n[i] * e_hi
            + 0.55 * math.sin(2.0 * math.pi * 175.0 * t) * e_low
        )
        if i > n - 120:
            sig *= (n - i) / 120.0
        samples[i] = sig
    return samples


def synth_key_release() -> list[float]:
    """Crisp subtle spring escapement release click ('chick') on finger lift."""
    rng = random.Random(202605)
    dur = 0.030
    n = int(SAMPLE_RATE * dur)
    raw = [rng.uniform(-1.0, 1.0) for _ in range(n)]
    spring_n = biquad_bandpass(raw, 3900.0, 3.6)
    body_n = biquad_bandpass(raw, 1150.0, 2.0)

    samples = [0.0] * n
    for i in range(n):
        t = i / SAMPLE_RATE
        e_hi = math.exp(-t / 0.0020)
        e_mid = math.exp(-t / 0.0055)
        sig = (
            1.35 * spring_n[i] * e_hi
            + 0.55 * body_n[i] * e_mid
            + 0.28 * math.sin(2.0 * math.pi * 3450.0 * t) * e_hi
        )
        if i > n - 80:
            sig *= (n - i) / 80.0
        samples[i] = sig
    return samples


def synth_carriage_bell_return() -> list[float]:
    """Authentic mechanical toothed carriage zip ('zrrrrt-clack!') + Olivetti brass bell 'DING!'."""
    rng = random.Random(202604)
    dur = 0.50
    n = int(SAMPLE_RATE * dur)
    raw = [rng.uniform(-1.0, 1.0) for _ in range(n)]
    zip_n = biquad_bandpass(raw, 2100.0, 2.2)
    tooth_n = biquad_bandpass(raw, 4200.0, 3.2)
    stop_n = biquad_bandpass(raw, 780.0, 1.8)

    # Brass bell partials (C7-ish 2093Hz + natural metallic overtones)
    partials = [
        (2093.0, 0.92, 0.155),
        (4195.0, 0.44, 0.095),
        (5860.0, 0.24, 0.060),
        (8340.0, 0.12, 0.032),
        (2104.0, 0.20, 0.135),
    ]

    samples = [0.0] * n
    for i in range(n):
        t = i / SAMPLE_RATE
        # 1. Rapid toothed roller escapement zip (0.00s..0.135s) like Video 1 00:08 & 00:18
        zip_sig = 0.0
        if t <= 0.140:
            tz = t / 0.140
            zip_env = math.sin(math.pi * tz) ** 0.75
            # Distinct gear teeth pulsing (~125Hz accelerating slightly)
            tooth_phase = 2.0 * math.pi * (115.0 * t + 180.0 * t * t)
            tooth_pulse = max(0.0, math.sin(tooth_phase)) ** 2.0
            zip_sig = (0.72 * zip_n[i] + 0.52 * tooth_n[i]) * zip_env * (0.30 + 0.70 * tooth_pulse)

        # 2. Mechanical margin latch stop clunk at t=0.135s
        ts = t - 0.132
        stop_sig = 0.0
        if ts >= 0.0:
            stop_sig = (
                0.85 * stop_n[i] * math.exp(-ts / 0.008)
                + 0.45 * math.sin(2.0 * math.pi * 190.0 * ts) * math.exp(-ts / 0.012)
            )

        # 3. Warm Olivetti brass carriage bell starting sharply at t=0.055s
        tb = t - 0.055
        bell = 0.0
        if tb >= 0.0:
            for freq, amp, decay in partials:
                bell += amp * math.sin(2.0 * math.pi * freq * tb) * math.exp(-tb / decay)
            bell += 0.48 * tooth_n[i] * math.exp(-tb / 0.0022)

        sig = zip_sig + stop_sig + bell * 0.88
        if i > n - 400:
            sig *= (n - i) / 400.0
        samples[i] = sig
    return samples


def main() -> None:
    pitches = [0.94, 0.98, 1.01, 1.05, 1.09]
    for idx, pitch in enumerate(pitches, start=1):
        write_wav(f"key_strike_{idx}.wav", synth_key_strike(1000 + idx * 37, pitch))
    write_wav("key_space.wav", synth_spacebar())
    write_wav("key_backspace.wav", synth_backspace())
    write_wav("key_shift.wav", synth_shift())
    write_wav("key_release.wav", synth_key_release())
    write_wav("carriage_bell_return.wav", synth_carriage_bell_return())
    print("All 10 mechanical typewriter WAV samples generated successfully.")


if __name__ == "__main__":
    main()
