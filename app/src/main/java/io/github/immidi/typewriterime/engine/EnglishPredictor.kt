package io.github.immidi.typewriterime.engine

/**
 * Modern English predictive typing & keyboard-adjacency typo tolerance engine.
 * Designed so typing "swi" produces `"swi"` (raw), `swim` (primary pill), `swing` (third slot)
 * cleanly matching the signature 3-slot mechanical candidate bar.
 */
class EnglishPredictor(
    private val lexicon: LexiconRepository,
    private val userHistory: UserHistoryStore
) {

    private val neighbors: Map<Char, String> = mapOf(
        'q' to "wa", 'w' to "qeas", 'e' to "wrds", 'r' to "etdf", 't' to "ryfg",
        'y' to "tugh", 'u' to "yihj", 'i' to "uojk", 'o' to "ipkl", 'p' to "ol",
        'a' to "qwsz", 's' to "awedxz", 'd' to "serfcx", 'f' to "drtgvc", 'g' to "ftyhbv",
        'h' to "gyujnb", 'j' to "huikmn", 'k' to "jiolm", 'l' to "kop",
        'z' to "asx", 'x' to "zsdc", 'c' to "xdfv", 'v' to "cfgb", 'b' to "vghn",
        'n' to "bhjm", 'm' to "njk"
    )

    fun predict(rawInput: String, maxCandidates: Int = 12): DecodeResult {
        if (rawInput.isEmpty()) {
            return DecodeResult("", emptyList())
        }
        val lower = rawInput.lowercase()
        val isAllCaps = rawInput.length >= 2 && rawInput.all { !it.isLetter() || it.isUpperCase() }
        val isTitleCase = !isAllCaps && rawInput.first().isUpperCase()

        fun applyCase(word: String): String = when {
            isAllCaps -> word.uppercase()
            isTitleCase -> word.replaceFirstChar { it.uppercaseChar() }
            else -> word
        }

        val matches = ArrayList<Pair<String, Long>>()
        val seen = HashSet<String>()

        // 1. Fast prefix matches from 1/2-letter bucket
        val bucket = lexicon.getEnglishBucket(lower)
        for (entry in bucket) {
            if (entry.text.startsWith(lower)) {
                val exactBonus = if (entry.text == lower) 60_000L else 0L
                val lengthPenalty = (entry.text.length - lower.length) * 1800L
                val score = entry.freq.toLong() + exactBonus + userHistory.getBoost(entry.text) - lengthPenalty
                if (seen.add(entry.text)) {
                    matches.add(entry.text to score)
                }
            }
        }

        // 2. Keyboard-adjacent 1-char typo tolerance if few prefix hits
        if (matches.size < 4 && lower.length >= 3) {
            for (entry in lexicon.getAllEnglishWords().take(4000)) {
                val w = entry.text
                if (w.length != lower.length || w[0] != lower[0] || !seen.add(w)) continue
                var diffIdx = -1
                var diffs = 0
                for (i in w.indices) {
                    if (w[i] != lower[i]) {
                        diffIdx = i
                        diffs++
                        if (diffs > 1) break
                    }
                }
                if (diffs == 1 && diffIdx >= 0) {
                    val adj = neighbors[lower[diffIdx]].orEmpty()
                    if (adj.contains(w[diffIdx])) {
                        matches.add(w to (entry.freq.toLong() / 3L))
                    }
                }
            }
        }

        matches.sortByDescending { it.second }

        // Build final candidate list:
        // Slot 0 = quoted raw text ("swi"), Slot 1 = top completion (swim), Slot 2 = second (swing) ...
        val result = ArrayList<Candidate>(maxCandidates)
        result.add(
            Candidate(
                text = rawInput,
                displayLabel = "\"$rawInput\"",
                consumedChars = rawInput.length,
                isRaw = true,
                isEnglish = true,
                score = Long.MAX_VALUE
            )
        )

        for ((word, sc) in matches) {
            val cased = applyCase(word)
            if (cased.equals(rawInput, ignoreCase = true) && matches.size >= 2) {
                // Keep exact word as primary pill if user typed a full real word, unless prefix has stronger completions
                result.add(
                    Candidate(
                        text = cased,
                        displayLabel = cased,
                        consumedChars = rawInput.length,
                        isEnglish = true,
                        score = sc
                    )
                )
            } else {
                result.add(
                    Candidate(
                        text = cased,
                        displayLabel = cased,
                        consumedChars = rawInput.length,
                        isEnglish = true,
                        score = sc
                    )
                )
            }
            if (result.size >= maxCandidates) break
        }

        return DecodeResult(
            composingDisplay = rawInput,
            candidates = result
        )
    }

    /**
     * Returns dynamic next-letter probability boosts (0f..1f) for subtle invisible hitbox expansion.
     */
    fun nextLetterBoosts(rawInput: String): Map<Char, Float> {
        val lower = rawInput.lowercase()
        if (lower.isEmpty()) return emptyMap()
        val bucket = lexicon.getEnglishBucket(lower)
        val totals = HashMap<Char, Double>()
        var sum = 0.0
        for (entry in bucket) {
            if (entry.text.length > lower.length && entry.text.startsWith(lower)) {
                val next = entry.text[lower.length]
                val w = entry.freq.toDouble()
                totals[next] = (totals[next] ?: 0.0) + w
                sum += w
            }
        }
        if (sum <= 0.0) return emptyMap()
        return totals.mapValues { (_, v) -> (v / sum).toFloat().coerceIn(0f, 1f) }
    }
}
