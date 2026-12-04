<div align="center">

# TypewriterIME · 打字机输入法

**A tactile 2.5D mechanical typewriter keyboard for Android — vintage industrial aesthetics fused with modern Chinese & English typing habits.**

**一款将复古机械打字机拟物美学与现代中英输入习惯融合的开源安卓输入法。**

[中文文档](README.md) · [English](README_EN.md) · [Contributing](CONTRIBUTING.md) · [MIT License](LICENSE)

![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)
![Platform: Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84.svg)
![Privacy: 100% Offline](https://img.shields.io/badge/Network_Permission-ZERO-D82C2C.svg)

</div>

---

## Screenshots

<p align="center">
  <img src="docs/screenshots/01_olivetti_day_en.png" width="23%" alt="Olivetti Silver-White Day Theme" />
  <img src="docs/screenshots/02_chinese_pinyin.png" width="23%" alt="Chinese Full Pinyin Input" />
  <img src="docs/screenshots/03_leica_night.png" width="23%" alt="Leica Matte Black-Gold Night Theme" />
  <img src="docs/screenshots/04_retro_t9_and_app.png" width="23%" alt="Retro 9-Key T9 & Companion App" />
</p>

---

## Highlights

- **Pixel-Crafted 2.5D Mechanical Chassis**:
  - 16 machined top slots with cylindrical brushed-steel typebars extending behind the key matrix.
  - Every key press physically depresses the porcelain keycap (`+4.2dp` drop, tightening shadow) and snaps its linked steel typebar rod upward with damped spring physics — **no tacky flat popup bubbles**.
  - Signature Braun/Olivetti vermilion-red backspace pill key (`⌫`) framed in chrome/brass.
- **Visual Circle, Invisible Rectangular Hitbox**:
  - Circular porcelain-and-chrome keycaps give authentic mechanical breathing room, while touch hit-testing uses contiguous zero-gap rectangular cells with dynamic bigram/prefix hitbox expansion so blind typing feels as effortless as Gboard.
- **Modern Mass-Market Input Habits**:
  - **Chinese Full Pinyin (26-key)** with 9,500 characters + 52,000 modern phrases, Jianpin (`nhsj` → `你好世界`, `dzj` → `打字机`), Viterbi multi-word sentence stitching (`jintiantianqizhenhao` → `今天天气真好`), partial candidate selection, and mixed CN/EN input.
  - **Double Pinyin (双拼)**: Built-in **Xiaohe (小鹤)**, **Ziranma (自然码)**, and **Microsoft (微软)** schemes.
  - **Retro 9-Key T9 (复古九宫格)**: Cash-register rounded-square keycaps with left syllable filter chips.
  - **Spacebar Mechanical Carriage Trackpad**: Drag horizontally on the spacebar to glide the text cursor while the stamped-steel carriage brackets beneath the spacebar slide physically with crisp ratchet ticks.
  - **Swipe-Up Secondary Symbols**: Flick up on letter keys to input numbers (`1–0`) and punctuation cleanly.
  - **Perforated Sticky-Note Clipboard & Emoji/Kaomoji Panel**: Accessible via the `⊞` drawer button.
- **Multi-Modal Acoustic & Haptic Engine**:
  - 9 procedurally modeled zero-latency WAV samples (`5` randomized typebar strikes, hollow spacebar thud, ratchet backspace, basket shift, and an authentic harmonic brass **Carriage Return Bell `"Ding!"`** on Enter).
  - X-axis linear motor `VibrationEffect` haptics with 3 one-tap profiles: **Immersive**, **Office Haptic (Silent)**, and **Silent Night**.
- **Dual Industrial Colorways**:
  - **Olivetti Silver-White (Day)** & **Leica Matte Black-Gold (Night)** with automatic system dark-mode switching.
- **Strictly 100% Offline Privacy**:
  - Declares **ZERO `INTERNET` permission** in `AndroidManifest.xml` (only `VIBRATE`). All lexicons and adaptive user history stay strictly on-device.

---

## Build From Source

```bash
# 1. Run offline input engine unit tests
./gradlew testDebugUnitTest

# 2. Build Release APK
./gradlew assembleRelease
```

Optional asset regeneration scripts (Python 3.10+, stdlib only):

```bash
python tools/generate_sounds.py   # Regenerate all 9 procedural mechanical WAV sounds
python tools/build_lexicon.py     # Rebuild MIT-licensed Chinese & English offline lexicons
```

## License & Attributions

Released under the [MIT License](LICENSE). See [NOTICE.md](NOTICE.md) for MIT lexicon dataset credits.
