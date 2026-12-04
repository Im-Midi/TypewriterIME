package io.github.immidi.typewriterime.engine

/**
 * Retro 9-Key (T9) Chinese Pinyin Decoder.
 * Decodes numeric sequences (2..9) such as "64426" -> "ni hao" -> "你好",
 * while providing interactive left-column syllable filter chips ("ni", "mi", ...).
 */
class T9Decoder(
    private val lexicon: LexiconRepository,
    private val userHistory: UserHistoryStore
) {

    fun decode(digitsRaw: String, lockedSyllable: String? = null, maxCandidates: Int = 36): DecodeResult {
        val digits = digitsRaw.filter { it in '2'..'9' }
        if (digits.isEmpty()) {
            return DecodeResult("", emptyList(), emptyList())
        }

        // 1. Collect candidate leading syllables matching prefixes of digits (longest first)
        val leadingSyllables = LinkedHashMap<String, Int>()
        val maxLead = minOf(6, digits.length)
        for (len in maxLead downTo 1) {
            val code = digits.substring(0, len)
            val syls = PinyinTable.T9_SYLLABLES_BY_DIGITS[code].orEmpty()
            for (syl in syls) {
                if (!leadingSyllables.containsKey(syl)) {
                    leadingSyllables[syl] = len
                }
            }
        }
        val filterChips = leadingSyllables.keys
            .sortedWith(
                compareByDescending<String> { lexicon.getCharsExact(it).firstOrNull()?.freq ?: 0 }
                    .thenByDescending { it.length }
            )
            .take(10)

        val out = LinkedHashMap<String, Candidate>()
        fun addCandidate(c: Candidate) {
            val prev = out[c.text]
            if (prev == null || c.score > prev.score) {
                out[c.text] = c
            }
        }

        // 2. Direct full-sequence T9 phrase lookup (e.g. "64426" -> "你好")
        val directPhrases = lexicon.getPhrasesByT9(digits)
        var bestDisplayPy = ""
        for (entry in directPhrases) {
            if (lockedSyllable != null && !entry.pinyin.startsWith("$lockedSyllable ") && entry.pinyin != lockedSyllable) {
                continue
            }
            if (bestDisplayPy.isEmpty()) bestDisplayPy = entry.pinyin.replace(' ', '\'')
            val sc = 50_000_000L + entry.freq.toLong() + userHistory.getBoost(entry.text)
            addCandidate(Candidate(entry.text, entry.text, digits.length, score = sc))
        }

        // 3. Prefix T9 phrase matching for partial digit strings (longest sub-prefix down to 2)
        if (digits.length >= 3) {
            for (len in (digits.length - 1) downTo 2) {
                val sub = digits.substring(0, len)
                val subPhrases = lexicon.getPhrasesByT9(sub)
                for (entry in subPhrases.take(6)) {
                    if (lockedSyllable != null && !entry.pinyin.startsWith("$lockedSyllable ") && entry.pinyin != lockedSyllable) {
                        continue
                    }
                    val sc = 24_000_000L + len * 1_500_000L + entry.freq.toLong() + userHistory.getBoost(entry.text)
                    addCandidate(Candidate(entry.text, entry.text, len, score = sc))
                }
            }
        }

        // 4. Single characters from leading valid T9 syllables (or locked syllable)
        val activeLeadSyls = if (lockedSyllable != null && leadingSyllables.containsKey(lockedSyllable)) {
            listOf(lockedSyllable)
        } else {
            filterChips
        }

        for ((idx, syl) in activeLeadSyls.withIndex()) {
            val consumed = leadingSyllables[syl] ?: syl.length
            if (bestDisplayPy.isEmpty()) bestDisplayPy = syl
            val chars = lexicon.getCharsExact(syl)
            val base = if (consumed == digits.length) 32_000_000L else 12_000_000L
            for (ch in chars.take(15)) {
                val sc = base + ch.freq.toLong() + userHistory.getBoost(ch.text) - idx * 80_000L
                addCandidate(Candidate(ch.text, ch.text, consumed, score = sc))
            }
        }

        // Raw digits fallback at end
        addCandidate(Candidate(digits, digits, digits.length, isRaw = true, score = 1L))

        val sorted = out.values.sortedByDescending { it.score }.take(maxCandidates)
        return DecodeResult(
            composingDisplay = if (bestDisplayPy.isNotEmpty()) bestDisplayPy else digits,
            candidates = sorted,
            t9SyllableFilters = filterChips
        )
    }
}
