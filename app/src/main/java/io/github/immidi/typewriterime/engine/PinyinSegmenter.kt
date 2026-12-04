package io.github.immidi.typewriterime.engine

/**
 * Beam-search Pinyin segmenter that splits continuous strings (e.g. "nihaoshijie",
 * "jintiantianqizhenhao", "nhsj", "xi'an") into ranked syllable paths.
 */
object PinyinSegmenter {

    data class SegmentedPath(
        val syllables: List<String>,
        val endOffsets: List<Int>,
        val completeCount: Int,
        val score: Int
    ) {
        val displayWithSeparator: String
            get() = syllables.joinToString("'")
    }

    fun segment(rawInput: String, maxPaths: Int = 6): List<SegmentedPath> {
        val clean = rawInput.lowercase().filter { it in 'a'..'z' || it == '\'' }
        if (clean.isEmpty()) return emptyList()

        val n = clean.length
        // dp[i] holds top partial segmentations ending at index i
        val dp = Array<MutableList<SegmentedPath>>(n + 1) { ArrayList() }
        dp[0].add(SegmentedPath(emptyList(), emptyList(), 0, 0))

        for (i in 0 until n) {
            val states = dp[i]
            if (states.isEmpty()) continue

            if (clean[i] == '\'') {
                for (st in states) {
                    dp[i + 1].add(st.copy(score = st.score + 200))
                }
                prune(dp[i + 1], maxPaths)
                continue
            }

            val maxLen = minOf(6, n - i)
            var matchedFull = false
            for (len in maxLen downTo 1) {
                val sub = clean.substring(i, i + len)
                if (sub.contains('\'')) continue

                val isFull = PinyinTable.isSyllable(sub)
                val isAtEnd = (i + len == n)
                val isEndPrefix = isAtEnd && !isFull && PinyinTable.isPrefix(sub)
                val isJianpinInitial = !isFull && (
                    (len == 2 && (sub == "zh" || sub == "ch" || sub == "sh")) ||
                        (len == 1 && sub[0] in 'a'..'z' && sub[0] != 'i' && sub[0] != 'u' && sub[0] != 'v')
                    )

                if (!isFull && !isEndPrefix && !isJianpinInitial) continue

                // Super-linear length reward minus per-syllable split penalty so longer valid syllables
                // (e.g. "hao", "tian", "jie") strictly beat fragmented splits ("ha+o", "ti+an", "ji+e").
                val stepScore = when {
                    isFull -> {
                        matchedFull = true
                        len * len * 12 - 30
                    }
                    isEndPrefix -> len * len * 6 - 32
                    else -> {
                        if (len == 2) -22 else -40
                    }
                }

                for (st in states) {
                    val nextSyls = st.syllables + sub
                    val nextEnds = st.endOffsets + (i + len)
                    val nextComplete = st.completeCount + if (isFull) 1 else 0
                    dp[i + len].add(
                        SegmentedPath(
                            syllables = nextSyls,
                            endOffsets = nextEnds,
                            completeCount = nextComplete,
                            score = st.score + stepScore
                        )
                    )
                }
                prune(dp[i + len], maxPaths * 2)
            }

            // Always allow consuming a single non-matching char at very low score so typing never deadlocks
            if (!matchedFull && dp[i + 1].isEmpty()) {
                val ch = clean.substring(i, i + 1)
                for (st in states) {
                    dp[i + 1].add(
                        SegmentedPath(
                            syllables = st.syllables + ch,
                            endOffsets = st.endOffsets + (i + 1),
                            completeCount = st.completeCount,
                            score = st.score - 20
                        )
                    )
                }
            }
        }

        val results = dp[n]
            .distinctBy { it.syllables }
            .sortedWith(
                compareByDescending<SegmentedPath> { it.score }
                    .thenBy { it.syllables.size }
                    .thenByDescending { it.completeCount }
            )
            .take(maxPaths)
        return results
    }

    private fun prune(list: MutableList<SegmentedPath>, limit: Int) {
        if (list.size <= limit) return
        list.sortWith(
            compareByDescending<SegmentedPath> { it.score }
                .thenBy { it.syllables.size }
        )
        val seen = HashSet<List<String>>(limit)
        val kept = ArrayList<SegmentedPath>(limit)
        for (item in list) {
            if (seen.add(item.syllables)) {
                kept.add(item)
                if (kept.size >= limit) break
            }
        }
        list.clear()
        list.addAll(kept)
    }
}
