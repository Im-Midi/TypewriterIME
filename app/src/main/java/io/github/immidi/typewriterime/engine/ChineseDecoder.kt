package io.github.immidi.typewriterime.engine

import kotlin.math.ln

data class Candidate(
    val text: String,
    val displayLabel: String = text,
    val consumedChars: Int = 0,
    val isRaw: Boolean = false,
    val isEnglish: Boolean = false,
    val score: Long = 0L
)

data class DecodeResult(
    val composingDisplay: String,
    val candidates: List<Candidate>,
    val t9SyllableFilters: List<String> = emptyList()
)

/**
 * Full-featured offline Chinese Pinyin & Shuangpin decoder:
 * - Exact phrase & single-character lookup
 * - Jianpin (initial-letter abbreviation, e.g. "nhsj" -> "你好世界", "dzj" -> "打字机")
 * - Viterbi/DP multi-word sentence stitching (e.g. "jintiantianqizhenhao" -> "今天天气真好")
 * - Partial phrase selection (selecting "今天" leaves "tianqizhenhao")
 * - Mixed Chinese/English candidate surfacing
 */
class ChineseDecoder(
    private val lexicon: LexiconRepository,
    private val userHistory: UserHistoryStore
) {

    fun decode(rawInput: String, shuangpin: ShuangpinScheme? = null, maxCandidates: Int = 48): DecodeResult {
        val clean = rawInput.lowercase().filter { it in 'a'..'z' || it == '\'' }
        if (clean.isEmpty()) {
            return DecodeResult("", emptyList())
        }

        val paths: List<PinyinSegmenter.SegmentedPath> = if (shuangpin != null) {
            val (syls, ends) = ShuangpinMapper.decodeToSyllables(clean, shuangpin)
            if (syls.isEmpty()) emptyList()
            else listOf(
                PinyinSegmenter.SegmentedPath(
                    syllables = syls,
                    endOffsets = ends,
                    completeCount = syls.count { PinyinTable.isSyllable(it) },
                    score = 100
                )
            )
        } else {
            PinyinSegmenter.segment(clean, maxPaths = 4)
        }

        if (paths.isEmpty()) {
            return DecodeResult(
                composingDisplay = clean,
                candidates = listOf(Candidate(clean, clean, clean.length, isRaw = true, isEnglish = true))
            )
        }

        val primaryPath = paths.first()
        val displayPinyin = primaryPath.displayWithSeparator
        val out = LinkedHashMap<String, Candidate>()

        fun addCandidate(c: Candidate) {
            val prev = out[c.text]
            if (prev == null || c.score > prev.score) {
                out[c.text] = c
            }
        }

        // 1. Exact full-path phrase matches across top segmentation paths
        for ((pathIdx, path) in paths.withIndex()) {
            val pathPenalty = pathIdx * 250_000L
            val joined = path.syllables.joinToString(" ")
            val exactPhrases = lexicon.getPhrasesExact(joined)
            for (entry in exactPhrases) {
                val sc = 50_000_000L + entry.freq.toLong() + userHistory.getBoost(entry.text) - pathPenalty
                addCandidate(Candidate(entry.text, entry.text, clean.length, score = sc))
            }

            // 2. Viterbi/DP multi-phrase sentence stitching on primary clean segmentation path only
            if (pathIdx == 0 && path.syllables.size >= 2 && exactPhrases.isEmpty()) {
                val stitched = stitchSentence(path.syllables)
                if (stitched != null && stitched.length >= 2) {
                    val sc = 42_000_000L + userHistory.getBoost(stitched)
                    addCandidate(Candidate(stitched, stitched, clean.length, score = sc))
                }
            }

            // 3. Jianpin / prefix-syllable phrase matching (e.g., "nh", "nhsj", "dzj", "nihaosh")
            if (path.syllables.size in 2..6) {
                val initials = buildString(path.syllables.size) {
                    for (s in path.syllables) if (s.isNotEmpty()) append(s[0])
                }
                val jMatches = lexicon.getPhrasesByJianpin(initials)
                for (entry in jMatches) {
                    if (phraseMatchesSyllables(entry.pinyin, path.syllables)) {
                        val allExact = entry.pinyin == joined
                        val base = if (allExact) 50_000_000L else 36_000_000L
                        val sc = base + entry.freq.toLong() + userHistory.getBoost(entry.text) - pathPenalty
                        addCandidate(Candidate(entry.text, entry.text, clean.length, score = sc))
                    }
                }
            }
        }

        // 4. Partial prefix phrases from primary path (for step-by-step phrase selection!)
        val syls = primaryPath.syllables
        val ends = primaryPath.endOffsets
        if (syls.size >= 2) {
            for (k in (syls.size - 1) downTo 2) {
                val subJoined = syls.subList(0, k).joinToString(" ")
                val consumed = ends[k - 1]
                val partialMatches = lexicon.getPhrasesExact(subJoined)
                for (entry in partialMatches.take(6)) {
                    val sc = 20_000_000L + k * 2_000_000L + entry.freq.toLong() + userHistory.getBoost(entry.text)
                    addCandidate(Candidate(entry.text, entry.text, consumed, score = sc))
                }
            }
        }

        // 5. Single characters for first syllable (supports exact or prefix match)
        val firstSyl = syls.first()
        val firstConsumed = ends.first()
        val firstChars = lexicon.getCharsByPrefix(firstSyl)
        val singleBonus = if (syls.size == 1) 30_000_000L else 5_000_000L
        for (entry in firstChars.take(40)) {
            val sc = singleBonus + entry.freq.toLong() + userHistory.getBoost(entry.text)
            addCandidate(Candidate(entry.text, entry.text, firstConsumed, score = sc))
        }

        // 6. Mixed CN/EN: surface exact English word if typed (e.g., "ok", "wifi", "app", "android")
        val enRaw = clean.replace("'", "")
        val enFreq = lexicon.getEnglishExactFreq(enRaw)
        if (enRaw.length >= 2 && enFreq != null) {
            val sc = 18_000_000L + enFreq.toLong()
            addCandidate(Candidate(enRaw, enRaw, clean.length, isEnglish = true, score = sc))
        }

        // Always allow committing raw letters at the end for mixed input convenience
        if (enRaw.isNotEmpty()) {
            addCandidate(Candidate(enRaw, enRaw, clean.length, isRaw = true, isEnglish = true, score = 1L))
        }

        val sorted = out.values
            .sortedByDescending { it.score }
            .take(maxCandidates)

        return DecodeResult(
            composingDisplay = displayPinyin,
            candidates = sorted
        )
    }

    /**
     * Dynamic programming sentence stitcher: partitions syllables into highest-probability
     * sequence of multi-char phrases + single characters.
     */
    private fun stitchSentence(syllables: List<String>): String? {
        val n = syllables.size
        if (n < 2) return null

        val bestScore = DoubleArray(n + 1) { Double.NEGATIVE_INFINITY }
        val bestWord = arrayOfNulls<String>(n + 1)
        val bestPrev = IntArray(n + 1) { -1 }
        bestScore[0] = 0.0

        for (i in 0 until n) {
            if (bestScore[i] == Double.NEGATIVE_INFINITY) continue

            // Try multi-character phrases of length 2..min(6, n - i)
            val maxSpan = minOf(6, n - i)
            for (span in maxSpan downTo 2) {
                val subPy = syllables.subList(i, i + span).joinToString(" ")
                val topPhrase = lexicon.getPhrasesExact(subPy).firstOrNull() ?: continue
                // Multi-char phrases get strong cohesion bonus over single characters
                val step = ln(topPhrase.freq.toDouble() + 10.0) + span * 6.5
                val candScore = bestScore[i] + step
                if (candScore > bestScore[i + span]) {
                    bestScore[i + span] = candScore
                    bestWord[i + span] = topPhrase.text
                    bestPrev[i + span] = i
                }
            }

            // Single character fallback step
            val topChar = lexicon.getCharsByPrefix(syllables[i]).firstOrNull()
            if (topChar != null) {
                val step = ln(topChar.freq.toDouble() + 2.0)
                val candScore = bestScore[i] + step
                if (candScore > bestScore[i + 1]) {
                    bestScore[i + 1] = candScore
                    bestWord[i + 1] = topChar.text
                    bestPrev[i + 1] = i
                }
            }
        }

        if (bestPrev[n] == -1) return null
        val segments = ArrayList<String>()
        var cur = n
        while (cur > 0) {
            val w = bestWord[cur] ?: return null
            segments.add(w)
            cur = bestPrev[cur]
        }
        segments.reverse()
        return segments.joinToString("")
    }

    private fun phraseMatchesSyllables(phrasePinyin: String, querySyllables: List<String>): Boolean {
        val parts = phrasePinyin.split(' ')
        if (parts.size != querySyllables.size) return false
        for (i in parts.indices) {
            val q = querySyllables[i]
            val p = parts[i]
            if (PinyinTable.isSyllable(q)) {
                // Full syllable must match exactly OR as prefix when it's a single letter like 'a'/'e'/'o'
                if (q.length == 1) {
                    if (!p.startsWith(q)) return false
                } else if (p != q && !p.startsWith(q)) {
                    return false
                }
            } else {
                if (!p.startsWith(q)) return false
            }
        }
        return true
    }

    /**
     * Computes likely next letters for subtle dynamic touch hitbox compensation.
     */
    fun nextLetterBoosts(rawInput: String): Map<Char, Float> {
        val clean = rawInput.lowercase().filter { it in 'a'..'z' }
        if (clean.isEmpty()) return emptyMap()
        val lastPath = PinyinSegmenter.segment(clean, 1).firstOrNull() ?: return emptyMap()
        val tail = lastPath.syllables.lastOrNull() ?: return emptyMap()
        val boosts = HashMap<Char, Float>()
        for (syl in PinyinTable.VALID_SYLLABLES) {
            if (syl.length > tail.length && syl.startsWith(tail)) {
                val next = syl[tail.length]
                boosts[next] = (boosts[next] ?: 0f) + 0.12f
            }
        }
        for ((k, v) in boosts) {
            boosts[k] = v.coerceAtMost(1.0f)
        }
        return boosts
    }
}
