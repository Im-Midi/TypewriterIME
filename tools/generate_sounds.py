#!/usr/bin/env python3
"""
FFT-calibrated mechanical typewriter sound synthesizer for TypewriterIME v1.3.0.
Matches the exact dry, punchy acoustic profile measured from real mechanical typewriter strikes:
  - Scooped mid-range (no electronic 1.5-2.7kHz sine ping)
  - Ultra-tight ~12ms key-down mechanical strike (6.2-7.8kHz escapement snap + 95-165Hz platen thock)
  - Crisp ~8ms high-frequency key-release spring tick ('chick')
  - Deep 90-155Hz stabilizer spacebar thock + wire-bail release tick
  - Authentic 204ms 4-step mechanical ratchet cascade for 123/ABC/Shift mode switches
  - Crisp toothed carriage slide zip + margin latch stop + vintage Olivetti brass bell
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
    scale = 0.90 / peak if peak > 1e-6 else 1.0
    pcm = bytearray()
    for s in samples:
        v = max(-1.0, min(1.0, s * scale))
        pcm.extend(struct.pack("<h", int(v * 32767)))
    with wave.open(path, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SAMPLE_RATE)
        wf.writeframes(bytes(pcm))
    print(f"Generated {filename} ({len(samples)/SAMPLE_RATE*1000:.1f}ms, {os.path.getsize(path)} bytes)")


def biquad_bandpass(samples: list[float], center_hz: float, q: float) -> list[float]:
    w0 = 2.0 * math.pi * center_hz / SAMPLE_RATE
    alpha = math.sin(w0) / (2.0 * q)
    b0, b1, b2 = alpha, 0.0, -alpha
    a0, a1, a2 = 1.0 + alpha, -2.0 * math.cos(w0), 1.0 - alpha
    b0 /= a0; b1 /= a0; b2 /= a0; a1 /= a0; a2 /= a0
    out = [0.0] * len(samples)
    x1 = x2 = y1 = y2 = 0.0
    for i, x0 in enumerate(samples):
        y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        out[i] = y0
        x2, x1 = x1, x0
        y2, y1 = y1, y0
    return out


def synth_key_strike(seed: int, pitch: float = 1.0) -> list[float]:
    """FFT-calibrated dry mechanical strike: t90 ~ 10-12ms, scooped mid, crisp 6.8kHz snap + 135Hz body thock."""
    rng = random.Random(seed)
    dur = 0.044
    n = int(SAMPLE_RATE * dur)
    raw = [rng.uniform(-1.0, 1.0) for _ in range(n)]
    snap_hi = biquad_bandpass(raw, 6750.0 * pitch, 1.45)
    snap_air = biquad_bandpass(raw, 4300.0 * pitch, 1.8)
    body_lo = biquad_bandpass(raw, 148.0 * pitch, 1.1)

    f_body = 136.0 * pitch
    f_sub = 88.0 * pitch
    samples = [0.0] * n
    for i in range(n):
        t = i / SAMPLE_RATE
        # Razor-sharp dry escapement snap (0..4ms)
        e_snap = math.exp(-t / 0.0024)
        e_air = math.exp(-t / 0.0042)
        # Tight damped platen/aluminum body thock (0..11ms)
        e_body = math.exp(-t / 0.0068)
        # Micro typebar seat double-tap (~8ms)
        t2 = t - 0.0078
        e_seat = math.exp(-t2 / 0.0026) if t2 >= 0.0 else 0.0

        sig = (
            2.15 * snap_hi[i] * e_snap
            + 0.78 * snap_air[i] * e_air
            + 0.92 * body_lo[i] * e_body
            + 0.44 * math.sin(2.0 * math.pi * f_body * t) * e_body
            + 0.24 * math.sin(2.0 * math.pi * f_sub * t) * math.exp(-t / 0.009)
            + 0.42 * snap_hi[i] * e_seat
        )
        if i > n - 90:
            sig *= (n - i) / 90.0
        samples[i] = sig
    return samples


def synth_key_release() -> list[float]:
    """Crisp dry 8ms key-up spring escapement tick ('chick') fired on finger/key release."""
    rng = random.Random(202615)
    dur = 0.024
    n = int(SAMPLE_RATE * dur)
    raw = [rng.uniform(-1.0, 1.0) for _ in range(n)]
    hi_tick = biquad_bandpass(raw, 7200.0, 1.9)
    mid_tick = biquad_bandpass(raw, 3600.0, 2.2)

    samples = [0.0] * n
    for i in range(n):
        t = i / SAMPLE_RATE
        e_hi = math.exp(-t / 0.0018)
        e_mid = math.exp(-t / 0.0034)
        sig = 1.9 * hi_tick[i] * e_hi + 0.55 * mid_tick[i] * e_mid
        if i > n - 60:
            sig *= (n - i) / 60.0
        samples[i] = sig
    return samples


def synth_spacebar() -> list[float]:
    """Deep stabilizer-bar mechanical thock (lo=0.62) + crisp 48ms bail-wire settle click."""
    rng = random.Random(202611)
    dur = 0.074
    n = int(SAMPLE_RATE * dur)
    raw = [rng.uniform(-1.0, 1.0) for _ in range(n)]
    lo_n = biquad_bandpass(raw, 128.0, 1.2)
    hi_n = biquad_bandpass(raw, 5600.0, 1.7)

    samples = [0.0] * n
    for i in range(n):
        t = i / SAMPLE_RATE
        e_lo = math.exp(-t / 0.0115)
        e_hi = math.exp(-t / 0.0028)
        t2 = t - 0.044
        e_bail = math.exp(-t2 / 0.0024) if t2 >= 0.0 else 0.0
        sig = (
            1.65 * lo_n[i] * e_lo
            + 0.72 * math.sin(2.0 * math.pi * 112.0 * t) * e_lo
            + 0.36 * math.sin(2.0 * math.pi * 76.0 * t) * math.exp(-t / 0.015)
            + 0.95 * hi_n[i] * e_hi
            + 0.42 * hi_n[i] * e_bail
        )
        if i > n - 120:
            sig *= (n - i) / 120.0
        samples[i] = sig
    return samples


def synth_backspace() -> list[float]:
    """Snappy dry escapement pawl back-step click."""
    rng = random.Random(202612)
    dur = 0.042
    n = int(SAMPLE_RATE * dur)
    raw = [rng.uniform(-1.0, 1.0) for _ in range(n)]
    pawl_hi = biquad_bandpass(raw, 5900.0, 2.0)
    stop_lo = biquad_bandpass(raw, 195.0, 1.3)

    samples = [0.0] * n
    for i in range(n):
        t = i / SAMPLE_RATE
        e1 = math.exp(-t / 0.0022)
        t2 = t - 0.0085
        e2 = math.exp(-t2 / 0.0025) if t2 >= 0.0 else 0.0
        sig = (
            1.85 * pawl_hi[i] * e1
            + 0.68 * stop_lo[i] * math.exp(-t / 0.0065)
            + 0.92 * pawl_hi[i] * e2
        )
        if i > n - 80:
            sig *= (n - i) / 80.0
        samples[i] = sig
    return samples


def synth_shift_cascade() -> list[float]:
    """Authentic 204ms 4-step mechanical basket-shift ratchet cascade matching Video 1 (0, 32, 112, 200ms)."""
    rng = random.Random(202613)
    dur = 0.245
    n = int(SAMPLE_RATE * dur)
    raw = [rng.uniform(-1.0, 1.0) for _ in range(n)]
    hi_n = biquad_bandpass(raw, 5800.0, 1.8)
    mid_n = biquad_bandpass(raw, 1650.0, 2.0)
    lo_n = biquad_bandpass(raw, 260.0, 1.5)

    # 4 mechanical ratchet clicks measured in Video 1 123/ABC transitions
    hits = [
        (0.000, 1.00, 0.25, 0.0028),
        (0.032, 0.54, 0.42, 0.0032),
        (0.112, 0.48, 0.35, 0.0034),
        (0.200, 0.42, 0.78, 0.0055),
    ]
    samples = [0.0] * n
    for i in range(n):
        t = i / SAMPLE_RATE
        sig = 0.0
        for onset, a_hi, a_mid, decay in hits:
            dt = t - onset
            if dt >= 0.0:
                env = math.exp(-dt / decay)
                sig += (a_hi * hi_n[i] + a_mid * mid_n[i] + 0.18 * lo_n[i]) * env
        if i > n - 180:
            sig *= (n - i) / 180.0
        samples[i] = sig
    return samples


def synth_carriage_bell_return() -> list[float]:
    """Toothed mechanical carriage return zip + solid margin latch clunk + clear vintage Olivetti brass bell."""
    rng = random.Random(202614)
    dur = 0.46
    n = int(SAMPLE_RATE * dur)
    raw = [rng.uniform(-1.0, 1.0) for _ in range(n)]
    tooth_n = biquad_bandpass(raw, 5100.0, 2.1)
    zip_n = biquad_bandpass(raw, 2300.0, 1.8)
    stop_n = biquad_bandpass(raw, 180.0, 1.4)

    partials = [
        (2093.0, 0.84, 0.140),
        (4196.0, 0.38, 0.088),
        (5860.0, 0.20, 0.052),
        (2103.0, 0.18, 0.125),
    ]
    samples = [0.0] * n
    for i in range(n):
        t = i / SAMPLE_RATE
        # 1. Crisp toothed carriage slide zip (0..135ms)
        zip_sig = 0.0
        if t <= 0.135:
            tz = t / 0.135
            zip_env = math.sin(math.pi * tz) ** 0.7
            teeth = max(0.0, math.sin(2.0 * math.pi * (120.0 * t + 190.0 * t * t))) ** 2.2
            zip_sig = (0.78 * tooth_n[i] + 0.55 * zip_n[i]) * zip_env * (0.25 + 0.75 * teeth)

        # 2. Solid margin stop clunk at 130ms
        ts = t - 0.128
        stop_sig = 0.0
        if ts >= 0.0:
            stop_sig = (
                0.95 * stop_n[i] * math.exp(-ts / 0.008)
                + 0.48 * math.sin(2.0 * math.pi * 145.0 * ts) * math.exp(-ts / 0.011)
                + 0.55 * tooth_n[i] * math.exp(-ts / 0.0024)
            )

        # 3. Clean short brass carriage bell starting at 48ms
        tb = t - 0.048
        bell = 0.0
        if tb >= 0.0:
            for freq, amp, decay in partials:
                bell += amp * math.sin(2.0 * math.pi * freq * tb) * math.exp(-tb / decay)

        sig = zip_sig + stop_sig + bell * 0.78
        if i > n - 350:
            sig *= (n - i) / 350.0
        samples[i] = sig
    return samples


def main() -> None:
    pitches = [0.92, 0.96, 1.00, 1.04, 1.09]
    for idx, pitch in enumerate(pitches, start=1):
        write_wav(f"key_strike_{idx}.wav", synth_key_strike(3000 + idx * 41, pitch))
    write_wav("key_release.wav", synth_key_release())
    write_wav("key_space.wav", synth_spacebar())
    write_wav("key_backspace.wav", synth_backspace())
    write_wav("key_shift.wav", synth_shift_cascade())
    write_wav("carriage_bell_return.wav", synth_carriage_bell_return())
    print("All 10 FFT-calibrated typewriter WAVs generated successfully.")


if __name__ == "__main__":
    main()
