# Contributing to TypewriterIME (参与贡献)

Thank you for your interest in improving **TypewriterIME**!

## Development Prerequisites
- JDK 17+
- Android SDK (API 35)
- Python 3.10+ (optional, only if regenerating WAV sounds or TSV lexicons)

## Quick Local Build & Test
```bash
# 1. (Optional) Regenerate procedural typewriter audio samples
python tools/generate_sounds.py

# 2. (Optional) Rebuild MIT-licensed Chinese/English offline lexicons
python tools/build_lexicon.py

# 3. Run offline input engine unit tests
./gradlew testDebugUnitTest

# 4. Build Debug & Release APKs
./gradlew assembleDebug assembleRelease
```

## Ideas for Contributions
- **New Mechanical Colorways**: Add vintage Braun, Hermes 3000 Mint Green, or Royal Brass themes in `TypewriterTheme.kt`.
- **Additional Shuangpin Layouts**: Extend `ShuangpinMapper.kt` with Sougou / ABC / custom tables.
- **Acoustic Sound Packs**: Add new procedural synthesis profiles in `tools/generate_sounds.py`.
- **Privacy Rule**: TypewriterIME is strictly **100% offline**. Pull requests must never introduce `android.permission.INTERNET` or third-party telemetry SDKs.
