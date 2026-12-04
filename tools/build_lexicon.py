#!/usr/bin/env python3
"""
MIT-licensed offline lexicon builder for TypewriterIME.
Fetches open-source MIT datasets:
  1. mozillazg/pinyin-data (MIT)         -> Unicode char -> pinyin
  2. mozillazg/phrase-pinyin-data (MIT)  -> Polyphonic phrase -> pinyin
  3. fxsjy/jieba (MIT)                   -> Modern Chinese frequency lexicon
  4. first20hours/google-10000-english (MIT) -> Top 10,000 English words

Outputs compact UTF-8 TSV assets into app/src/main/assets/:
  - zh_chars.tsv   (char \t py1,py2 \t freq)
  - zh_phrases.tsv (py1 py2 ... \t phrase \t freq)
  - en_words.tsv   (word \t freq)
"""

import os
import re
import unicodedata
import urllib.request
from collections import defaultdict

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(ROOT, "app", "src", "main", "assets")

URLS = {
    "char_pinyin": "https://raw.githubusercontent.com/mozillazg/pinyin-data/master/pinyin.txt",
    "phrase_pinyin": "https://raw.githubusercontent.com/mozillazg/phrase-pinyin-data/master/pinyin.txt",
    "jieba_dict": "https://raw.githubusercontent.com/fxsjy/jieba/master/jieba/dict.txt",
    "en_10k": "https://raw.githubusercontent.com/first20hours/google-10000-english/master/google-10000-english-no-swears.txt",
}

TONE_MAP = str.maketrans({
    "ā": "a", "á": "a", "ǎ": "a", "à": "a",
    "ē": "e", "é": "e", "ě": "e", "è": "e",
    "ī": "i", "í": "i", "ǐ": "i", "ì": "i",
    "ō": "o", "ó": "o", "ǒ": "o", "ò": "o",
    "ū": "u", "ú": "u", "ǔ": "u", "ù": "u",
    "ǖ": "v", "ǘ": "v", "ǚ": "v", "ǜ": "v", "ü": "v",
    "ń": "n", "ň": "n", "ǹ": "n", "ḿ": "m",
})

# High-frequency everyday modern Chinese phrases guaranteed at top rank
CURATED_ZH_PHRASES = [
    ("ni hao", "你好", 950000),
    ("ni hao shi jie", "你好世界", 900000),
    ("da zi ji", "打字机", 880000),
    ("shu ru fa", "输入法", 880000),
    ("da zi ji shu ru fa", "打字机输入法", 850000),
    ("mei wen ti", "没问题", 820000),
    ("jin tian", "今天", 900000),
    ("tian qi", "天气", 860000),
    ("zhen hao", "真好", 820000),
    ("jin tian tian qi zhen hao", "今天天气真好", 780000),
    ("wei xin", "微信", 850000),
    ("kai yuan", "开源", 820000),
    ("an zhuo", "安卓", 800000),
    ("shou ji", "手机", 840000),
    ("jian pan", "键盘", 840000),
    ("ji xie jian pan", "机械键盘", 790000),
    ("shou gan", "手感", 780000),
    ("xie xie", "谢谢", 900000),
    ("bu ke qi", "不客气", 800000),
    ("hao de", "好的", 920000),
    ("shou dao", "收到", 860000),
    ("ming tian jian", "明天见", 800000),
    ("zhou mo yu kuai", "周末愉快", 780000),
    ("wan an", "晚安", 850000),
    ("zao an", "早安", 830000),
    ("ha ha ha", "哈哈哈", 860000),
    ("ha ha ha ha", "哈哈哈哈", 850000),
    ("mei guan xi", "没关系", 810000),
    ("dui bu qi", "对不起", 820000),
    ("xin ku le", "辛苦了", 810000),
    ("zen me yang", "怎么样", 830000),
    ("wei shen me", "为什么", 860000),
    ("shen me shi hou", "什么时候", 810000),
    ("bu zhi dao", "不知道", 850000),
    ("ke yi", "可以", 910000),
    ("mei you", "没有", 920000),
    ("wo men", "我们", 930000),
    ("ni men", "你们", 890000),
    ("ta men", "他们", 890000),
    ("shi me", "什么", 850000),
    ("shen me", "什么", 930000),
    ("zhe ge", "这个", 920000),
    ("na ge", "那个", 900000),
    ("yi xia", "一下", 890000),
    ("yi qi", "一起", 870000),
    ("xi huan", "喜欢", 880000),
    ("fei chang", "非常", 880000),
    ("te bie", "特别", 860000),
    ("jiu shi", "就是", 910000),
    ("yin wei", "因为", 900000),
    ("suo yi", "所以", 900000),
    ("dan shi", "但是", 900000),
    ("ru guo", "如果", 890000),
    ("sui ran", "虽然", 870000),
    ("hai shi", "还是", 890000),
    ("yi jing", "已经", 890000),
    ("xian zai", "现在", 900000),
    ("shi jian", "时间", 890000),
    ("di fang", "地方", 860000),
    ("peng you", "朋友", 870000),
    ("gong zuo", "工作", 880000),
    ("xue xi", "学习", 870000),
    ("sheng huo", "生活", 870000),
    ("shi jie", "世界", 870000),
    ("zhong guo", "中国", 890000),
    ("bei jing", "北京", 850000),
    ("shang hai", "上海", 850000),
    ("shen zhen", "深圳", 840000),
    ("guang zhou", "广州", 840000),
    ("hang zhou", "杭州", 830000),
    ("cheng du", "成都", 830000),
    ("dian nao", "电脑", 840000),
    ("ruan jian", "软件", 840000),
    ("cheng xu", "程序", 830000),
    ("she ji", "设计", 840000),
    ("ti yan", "体验", 840000),
    ("pi fu", "皮肤", 820000),
    ("fu gu", "复古", 810000),
    ("yin xiao", "音效", 810000),
    ("zhen dong", "震动", 800000),
    ("jian tie ban", "剪贴板", 800000),
    ("shuang pin", "双拼", 800000),
    ("jiu gong ge", "九宫格", 800000),
    ("xiao he", "小鹤", 780000),
]


def fetch_text(url: str) -> str:
    print(f"Downloading {url} ...")
    req = urllib.request.Request(url, headers={"User-Agent": "TypewriterIME-LexiconBuilder/1.0"})
    with urllib.request.urlopen(req, timeout=30) as resp:
        return resp.read().decode("utf-8", errors="ignore")


def strip_tone(py: str) -> str:
    s = unicodedata.normalize("NFC", py.strip().lower()).translate(TONE_MAP)
    s = re.sub(r"[^a-z]", "", s)
    # Normalize u after j/q/x/y, keep v for lv/nv
    if s.startswith(("j", "q", "x", "y")) and "v" in s:
        s = s.replace("v", "u")
    return s


def is_cjk_char(ch: str) -> bool:
    cp = ord(ch)
    return 0x4E00 <= cp <= 0x9FFF


def is_all_cjk(word: str) -> bool:
    return bool(word) and all(is_cjk_char(c) for c in word)


def main() -> None:
    os.makedirs(ASSETS_DIR, exist_ok=True)

    # 1. Parse char -> list of normalized pinyins from mozillazg/pinyin-data
    char_pinyins: dict[str, list[str]] = {}
    for line in fetch_text(URLS["char_pinyin"]).splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        m = re.match(r"U\+([0-9A-Fa-f]+):\s*([^#]+)", line)
        if not m:
            continue
        cp = int(m.group(1), 16)
        if not (0x4E00 <= cp <= 0x9FFF):
            continue
        ch = chr(cp)
        pys = []
        for raw in m.group(2).split(","):
            norm = strip_tone(raw)
            if norm and norm not in pys:
                pys.append(norm)
        if pys:
            char_pinyins[ch] = pys
    print(f"Loaded {len(char_pinyins)} CJK char pinyin mappings.")

    # 2. Parse phrase -> exact disambiguated pinyin from mozillazg/phrase-pinyin-data
    phrase_exact_py: dict[str, str] = {}
    for line in fetch_text(URLS["phrase_pinyin"]).splitlines():
        line = line.strip()
        if not line or line.startswith("#") or ":" not in line:
            continue
        word, py_str = line.split(":", 1)
        word = word.strip()
        if not is_all_cjk(word) or len(word) < 2 or len(word) > 8:
            continue
        syllables = [strip_tone(tok) for tok in py_str.strip().split()]
        if len(syllables) == len(word) and all(syllables):
            phrase_exact_py[word] = " ".join(syllables)
    print(f"Loaded {len(phrase_exact_py)} disambiguated phrase pinyin mappings.")

    # 3. Parse jieba frequency dictionary for single chars & modern multi-char phrases
    char_freq: dict[str, int] = defaultdict(int)
    phrase_freq: dict[str, int] = defaultdict(int)
    for line in fetch_text(URLS["jieba_dict"]).splitlines():
        parts = line.strip().split()
        if len(parts) < 2:
            continue
        word = parts[0]
        try:
            freq = int(parts[1])
        except ValueError:
            continue
        if not is_all_cjk(word):
            continue
        if len(word) == 1:
            if freq > char_freq[word]:
                char_freq[word] = freq
        elif 2 <= len(word) <= 6:
            if freq > phrase_freq[word]:
                phrase_freq[word] = freq
            # Also accumulate character frequency from phrases so every common char has realistic rank
            for ch in word:
                char_freq[ch] += max(1, freq // 20)

    # Boost essential single characters so primary homophones rank intuitively
    top_char_boost = [
        ("的", 9000000), ("了", 6000000), ("是", 5800000), ("我", 5500000),
        ("你", 5200000), ("他", 4800000), ("她", 4700000), ("在", 4600000),
        ("有", 4500000), ("不", 4500000), ("这", 4300000), ("那", 4000000),
        ("好", 4200000), ("大", 3800000), ("小", 3600000), ("来", 3500000),
        ("去", 3500000), ("说", 3400000), ("看", 3400000), ("想", 3300000),
        ("要", 3400000), ("会", 3300000), ("能", 3200000), ("对", 3100000),
        ("吗", 3200000), ("吧", 3100000), ("啊", 3000000), ("呢", 3000000),
        ("哦", 2800000), ("嗯", 2800000), ("打", 2600000), ("字", 2600000),
        ("机", 2600000), ("中", 3500000), ("人", 4000000), ("一", 5000000),
        ("个", 4600000), ("上", 3800000), ("下", 3500000), ("天", 3200000),
        ("年", 3200000), ("月", 3000000), ("日", 3000000), ("时", 3100000),
        ("分", 2900000), ("秒", 2400000), ("家", 3100000), ("们", 3500000),
        ("到", 3400000), ("就", 4100000), ("都", 3900000), ("也", 3900000),
        ("和", 3800000), ("与", 3000000), ("为", 3500000), ("把", 3200000),
        ("被", 3000000), ("让", 3100000), ("给", 3200000), ("很", 3600000),
        ("真", 3000000), ("太", 3100000), ("多", 3200000), ("少", 2700000),
    ]
    for ch, boost in top_char_boost:
        char_freq[ch] = max(char_freq[ch], boost)

    # Write zh_chars.tsv (top 9,500 characters covering all 8,105 standard chars + common variants)
    char_rows = []
    for ch, pys in char_pinyins.items():
        f = char_freq.get(ch, 1)
        char_rows.append((f, ch, ",".join(pys[:4])))
    char_rows.sort(key=lambda x: (-x[0], x[1]))
    char_rows = char_rows[:9500]
    zh_chars_path = os.path.join(ASSETS_DIR, "zh_chars.tsv")
    with open(zh_chars_path, "w", encoding="utf-8", newline="\n") as out:
        for f, ch, pys in char_rows:
            out.write(f"{ch}\t{pys}\t{f}\n")
    print(f"Wrote {zh_chars_path}: {len(char_rows)} chars ({os.path.getsize(zh_chars_path)} bytes)")

    # Build zh_phrases.tsv (top 52,000 high-frequency modern phrases)
    phrase_entries: dict[tuple[str, str], int] = {}

    for word, freq in phrase_freq.items():
        if word in phrase_exact_py:
            py = phrase_exact_py[word]
        else:
            # Fallback to primary reading of each character if every char is known
            syls = []
            ok = True
            for ch in word:
                pys = char_pinyins.get(ch)
                if not pys:
                    ok = False
                    break
                syls.append(pys[0])
            if not ok:
                continue
            py = " ".join(syls)
        key = (py, word)
        if freq > phrase_entries.get(key, 0):
            phrase_entries[key] = freq

    # Include disambiguated phrases that may not be in jieba top list (moderate freq)
    for word, py in phrase_exact_py.items():
        key = (py, word)
        if key not in phrase_entries and len(word) <= 4:
            phrase_entries[key] = 25

    # Inject curated modern phrases with strong priority
    for py, word, freq in CURATED_ZH_PHRASES:
        key = (py, word)
        phrase_entries[key] = max(phrase_entries.get(key, 0), freq)

    ranked_phrases = sorted(phrase_entries.items(), key=lambda kv: (-kv[1], len(kv[0][1]), kv[0][1]))
    ranked_phrases = ranked_phrases[:52000]
    zh_phrases_path = os.path.join(ASSETS_DIR, "zh_phrases.tsv")
    with open(zh_phrases_path, "w", encoding="utf-8", newline="\n") as out:
        for (py, word), freq in ranked_phrases:
            out.write(f"{py}\t{word}\t{freq}\n")
    print(f"Wrote {zh_phrases_path}: {len(ranked_phrases)} phrases ({os.path.getsize(zh_phrases_path)} bytes)")

    # 4. Build en_words.tsv (top 10,000 English words + curated modern tech/everyday words)
    en_raw = [w.strip().lower() for w in fetch_text(URLS["en_10k"]).splitlines() if w.strip().isalpha()]
    en_freq: dict[str, int] = {}
    total = len(en_raw)
    for idx, w in enumerate(en_raw):
        en_freq[w] = max(10, (total - idx) * 10)

    # Ensure classic demo pair & modern words rank cleanly (so "swi" -> "swi" | swim | swing!)
    en_boosts = {
        "swim": 180000,
        "swing": 165000,
        "switch": 150000,
        "swift": 135000,
        "typewriter": 140000,
        "keyboard": 145000,
        "android": 155000,
        "github": 150000,
        "kotlin": 140000,
        "olivetti": 120000,
        "hello": 180000,
        "world": 180000,
        "thanks": 175000,
        "please": 175000,
        "awesome": 140000,
        "coffee": 140000,
        "design": 155000,
        "modern": 145000,
    }
    for w, f in en_boosts.items():
        en_freq[w] = max(en_freq.get(w, 0), f)

    en_sorted = sorted(en_freq.items(), key=lambda kv: (-kv[1], kv[0]))
    en_path = os.path.join(ASSETS_DIR, "en_words.tsv")
    with open(en_path, "w", encoding="utf-8", newline="\n") as out:
        for w, f in en_sorted:
            out.write(f"{w}\t{f}\n")
    print(f"Wrote {en_path}: {len(en_sorted)} words ({os.path.getsize(en_path)} bytes)")


if __name__ == "__main__":
    main()
