# Third-Party Open-Source Notices

TypewriterIME is licensed under the MIT License.
Its bundled offline Chinese & English lexicons (`app/src/main/assets/*.tsv`) are compiled
via `tools/build_lexicon.py` from the following MIT-licensed open-source projects:

1. **pinyin-data** (MIT License)
   - Source: https://github.com/mozillazg/pinyin-data
   - Used for Unicode CJK single-character Pinyin mappings.

2. **phrase-pinyin-data** (MIT License)
   - Source: https://github.com/mozillazg/phrase-pinyin-data
   - Used for disambiguated polyphonic multi-character Chinese phrase Pinyin mappings.

3. **jieba** (MIT License)
   - Source: https://github.com/fxsjy/jieba
   - Used for modern Chinese word & phrase corpus frequency weights.

4. **google-10000-english** (MIT License)
   - Source: https://github.com/first20hours/google-10000-english
   - Used for English word prediction and ranking.

All mechanical typewriter WAV sound effects (`app/src/main/res/raw/*.wav`) are procedurally
synthesized from scratch by `tools/generate_sounds.py` and released under the MIT License.
