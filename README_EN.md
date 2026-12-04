<div align="center">

# TypewriterIME · 打字机输入法

**A tactile 2.5D mechanical typewriter keyboard for Android — vintage industrial aesthetics, swing-lever physics, modern Chinese & English typing habits, and 👻 Haunted Ghost Dictation.**

[Live Interactive Demo](https://im-midi.github.io/TypewriterIME/preview/) · [Download APK](https://github.com/Im-Midi/TypewriterIME/releases/latest) · [中文文档](README.md) · [English](README_EN.md) · [Contributing](CONTRIBUTING.md) · [MIT License](LICENSE)

![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)
![Version: v1.3.0](https://img.shields.io/badge/Version-v1.3.0-252931.svg)
![Platform: Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84.svg)
![Privacy: 100% Offline](https://img.shields.io/badge/Network_Permission-ZERO-D82C2C.svg)

</div>

---

## Screenshots

<p align="center">
  <img src="docs/screenshots/01_olivetti_day_en.png" width="19%" alt="Olivetti Silver-White Day Theme" />
  <img src="docs/screenshots/02_remington_noir_ghost.png" width="19%" alt="Remington Noir & Haunted Ghost Mode" />
  <img src="docs/screenshots/03_chinese_pinyin.png" width="19%" alt="Chinese Full Pinyin Input" />
  <img src="docs/screenshots/04_leica_night.png" width="19%" alt="Leica Matte Black-Gold Night Theme" />
  <img src="docs/screenshots/05_retro_t9.png" width="19%" alt="Retro 9-Key T9 Layout" />
</p>

---

## Highlights

- **Photorealistic Nano Banana PBR Texture Engine & Sacred 10-Column × 19-Shaft Kinematics**:
  - Real studio-macro PBR RGBA sprites refined with sleek thin rolled-metal bezels (`11.5%` rim band) and smooth matte-satin cast acrylic surfaces, paired with CNC-chamfered comb slots, brushed cylindrical rods, clevis collars, micro coil springs, stamped sheet-metal Spacebar spring clamps, and pre-baked multi-radius Gaussian softbox shadows.
  - Sacred 10-Column × 19-Shaft Grid with zero-distortion 3-slice stadium pill compositing ensures Shift, `123`, Braun crimson `⌫`, Spacebar, and Return keys share identical height `D` and millimeter-accurate rolled-chrome endcaps with every circular letter key (`S-Z-😊` vertical alignment).
  - Every key strike drives `0.935×` perspective depression (`+5.0dp`), ambient occlusion shading, **authentic downward draw-link rod pull (`+5.2dp` inside the top CNC comb slot)**, Spacebar clamp compression, 2nd-order underdamped **upward release spring overshoot**, and subtle lateral pendulum lever wobble — **zero tacky flat popup bubbles**.
  - Switching `123` ↔ `ABC` ↔ T9 ripples a staggered column-by-column mechanical basket-shift wave across all keys.
  - **Interactive Browser Playground**: Try the [**Live Online Demo (GitHub Pages)**](https://im-midi.github.io/TypewriterIME/preview/) or open [`preview/index.html`](preview/index.html) directly in any browser to test tactile click/touch & physical keyboard typing, 0.25× slow-motion kinematics inspection, Spacebar clamp trackpad dragging, FFT-calibrated WebAudio synthesis, all 3 colorways, and Haunted Ghost auto-typing.
  - **Three Classic Industrial Colorways**:
    - **Olivetti Day**: Silver-white matte chassis + porcelain white circular caps + Braun crimson `⌫`.
    - **Remington Noir**: Cool silver matte chassis + charcoal-black circular caps + gunmetal bezels + burgundy wine-red `⌫`.
    - **Leica Night**: Anodized dark charcoal chassis + obsidian caps + champagne-brass rims + amber-red `⌫` (with Auto System Dark Mode).
- **👻 Haunted Ghost Typewriter Mode**:
  - Tap the **Ghost button (`👻`)** on the right of the candidate bar to reveal the live animated **cursive ink-loop scribble waveform**.
  - Speak via Android's on-device `SpeechRecognizer` (or trigger Haunted Clipboard/Demo auto-typing) and watch the mechanical keycaps **physically depress and clack on their own** as the ghost types for you!
- **Modern Mass-Market Input Habits**:
  - **Visual Circle, Invisible Rectangular Hitbox** with dynamic bigram next-letter hitbox compensation.
  - **Offline Chinese Engine (MIT Lexicon)**: 9,500 chars + 52,000 phrases + 9,899 English words; 26-key Full Pinyin sentence stitching, Jianpin, partial selection, **Xiaohe / Ziranma / Microsoft Shuangpin**, and **Retro 9-Key T9**.
  - **Spacebar Mechanical Carriage Trackpad**: Drag across the spacebar to glide the text cursor while the stamped-steel brackets below slide physically with ratchet ticks.
  - **Perforated Sticky-Note Clipboard & Emoji/Kaomoji Panel** inside the `⊞` drawer.
- **FFT-Calibrated 10-Track Procedural Acoustic WAV & Haptic Engine**:
  - 5 randomized scooped-mid mechanical strike samples (`12ms` `6.75kHz` snap + `136Hz` thock), crisp `8ms` `7.2kHz` spring **key-release tick**, deep `112Hz` spacebar stabilizer thock + `+44ms` bail click, double-pawl backspace, `204ms` 4-step ratchet basket shift, and a toothed carriage zip + brass **Carriage Return Bell `"Ding!"`**.
- **Zero-Network Privacy Guarantee**:
  - Declares **ZERO `INTERNET` permission** in `AndroidManifest.xml` (only `VIBRATE` and optional `RECORD_AUDIO` for Haunted Ghost dictation).

---

## Build From Source

```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

Optional asset regeneration (Python 3.10+, stdlib only):

```bash
python tools/generate_sounds.py
python tools/build_lexicon.py
```

## License & Attributions

Released under the [MIT License](LICENSE). See [NOTICE.md](NOTICE.md) for MIT lexicon attributions.
