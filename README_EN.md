<div align="center">

# TypewriterIME · 打字机输入法

**A tactile 2.5D mechanical typewriter keyboard for Android — vintage industrial aesthetics, swing-lever physics, modern Chinese & English typing habits, and 👻 Haunted Ghost Dictation.**

[中文文档](README.md) · [English](README_EN.md) · [Contributing](CONTRIBUTING.md) · [MIT License](LICENSE)

![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)
![Version: v1.2.0](https://img.shields.io/badge/Version-v1.2.0-252931.svg)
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

- **Photorealistic Nano Banana PBR Texture Engine & "The Keys Swing As You Type" Physics**:
  - Real studio-macro PBR RGBA sprites for rolled polished stainless-steel bezels, milky-white cast acrylic dishes, CNC-chamfered comb slots, brushed cylindrical steel rods, stamped sheet-metal spring clamps with tiny coils & screws, bead-blasted aluminum micro-grain chassis, and pre-baked multi-radius Gaussian softbox shadows.
  - Zero-distortion 3-slice stadium pill compositing ensures Shift, Backspace, Spacebar, and Return keys share identical millimeter-accurate rolled-chrome endcaps with every circular letter key.
  - Every key strike drives underdamped spring depression (`+4.8dp`), ambient occlusion shading, steel rod snap-up, and subtle lateral pendulum lever wobble — **zero tacky flat popup bubbles**.
  - Switching `123` ↔ `ABC` ↔ T9 ripples a staggered column-by-column mechanical basket-shift wave across all keys.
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
- **10-Track Procedural Acoustic WAV & Haptic Engine**:
  - 5 randomized mechanical strike samples, crisp spring **key-release click**, spacebar thud, ratchet backspace, basket shift, and a toothed carriage zip + brass **Carriage Return Bell `"Ding!"`**.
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
