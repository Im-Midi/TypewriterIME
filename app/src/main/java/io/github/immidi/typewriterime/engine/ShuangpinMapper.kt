package io.github.immidi.typewriterime.engine

/**
 * Supports mainstream Chinese Double Pinyin (双拼) layouts:
 * - Xiaohe (小鹤双拼)
 * - Ziranma (自然码双拼)
 * - Microsoft (微软双拼)
 */
enum class ShuangpinScheme(val displayName: String) {
    XIAOHE("小鹤双拼"),
    ZIRANMA("自然码"),
    MICROSOFT("微软双拼")
}

object ShuangpinMapper {

    private data class SchemeTable(
        val initials: Map<Char, String>,
        val finals: Map<Char, List<String>>,
        val zeroInitials: Map<String, String>
    )

    private val xiaohe = SchemeTable(
        initials = mapOf(
            'v' to "zh", 'i' to "ch", 'u' to "sh"
        ),
        finals = mapOf(
            'q' to listOf("iu"),
            'w' to listOf("ei"),
            'e' to listOf("e"),
            'r' to listOf("uan"),
            't' to listOf("ue", "ve"),
            'y' to listOf("un"),
            'u' to listOf("u"),
            'i' to listOf("i"),
            'o' to listOf("uo", "o"),
            'p' to listOf("ie"),
            'a' to listOf("a"),
            's' to listOf("ong", "iong"),
            'd' to listOf("ai"),
            'f' to listOf("en"),
            'g' to listOf("eng"),
            'h' to listOf("ang"),
            'j' to listOf("an"),
            'k' to listOf("ing", "uai"),
            'l' to listOf("iang", "uang"),
            'z' to listOf("ou"),
            'x' to listOf("ia", "ua"),
            'c' to listOf("ao"),
            'v' to listOf("ui", "v"),
            'b' to listOf("in"),
            'n' to listOf("iao"),
            'm' to listOf("ian")
        ),
        zeroInitials = mapOf(
            "aa" to "a", "ai" to "ai", "an" to "an", "ah" to "ang", "ao" to "ao",
            "ee" to "e", "ei" to "ei", "en" to "en", "eg" to "eng", "er" to "er",
            "oo" to "o", "ou" to "ou"
        )
    )

    private val ziranma = SchemeTable(
        initials = mapOf(
            'v' to "zh", 'i' to "ch", 'u' to "sh"
        ),
        finals = mapOf(
            'q' to listOf("iu"),
            'w' to listOf("ia", "ua"),
            'e' to listOf("e"),
            'r' to listOf("uan", "er"),
            't' to listOf("ue", "ve"),
            'y' to listOf("uai", "ing"),
            'u' to listOf("u"),
            'i' to listOf("i"),
            'o' to listOf("uo", "o"),
            'p' to listOf("un"),
            'a' to listOf("a"),
            's' to listOf("ong", "iong"),
            'd' to listOf("iang", "uang"),
            'f' to listOf("en"),
            'g' to listOf("eng"),
            'h' to listOf("ang"),
            'j' to listOf("an"),
            'k' to listOf("ao"),
            'l' to listOf("ai"),
            'z' to listOf("ei"),
            'x' to listOf("ie"),
            'c' to listOf("iao"),
            'v' to listOf("ui", "v"),
            'b' to listOf("ou"),
            'n' to listOf("in"),
            'm' to listOf("ian")
        ),
        zeroInitials = mapOf(
            "aa" to "a", "ai" to "ai", "an" to "an", "ah" to "ang", "ao" to "ao",
            "ee" to "e", "ei" to "ei", "en" to "en", "eg" to "eng", "er" to "er",
            "oo" to "o", "ou" to "ou"
        )
    )

    private val microsoft = SchemeTable(
        initials = mapOf(
            'v' to "zh", 'i' to "ch", 'u' to "sh"
        ),
        finals = mapOf(
            'q' to listOf("iu"),
            'w' to listOf("ia", "ua"),
            'e' to listOf("e"),
            'r' to listOf("uan", "er"),
            't' to listOf("ue", "ve"),
            'y' to listOf("uai", "v"),
            'u' to listOf("u"),
            'i' to listOf("i"),
            'o' to listOf("uo", "o"),
            'p' to listOf("un"),
            'a' to listOf("a"),
            's' to listOf("ong", "iong"),
            'd' to listOf("iang", "uang"),
            'f' to listOf("en"),
            'g' to listOf("eng"),
            'h' to listOf("ang"),
            'j' to listOf("an"),
            'k' to listOf("ao"),
            'l' to listOf("ai"),
            'z' to listOf("ei"),
            'x' to listOf("ie"),
            'c' to listOf("iao"),
            'v' to listOf("ui", "ve"),
            'b' to listOf("ou"),
            'n' to listOf("in"),
            'm' to listOf("ian")
        ),
        zeroInitials = mapOf(
            "oa" to "a", "ol" to "ai", "oj" to "an", "oh" to "ang", "ok" to "ao",
            "oe" to "e", "oz" to "ei", "of" to "en", "og" to "eng", "or" to "er",
            "oo" to "o", "ob" to "ou"
        )
    )

    private fun tableFor(scheme: ShuangpinScheme): SchemeTable = when (scheme) {
        ShuangpinScheme.XIAOHE -> xiaohe
        ShuangpinScheme.ZIRANMA -> ziranma
        ShuangpinScheme.MICROSOFT -> microsoft
    }

    /**
     * Converts a raw Double Pinyin keystroke sequence into segmented full Pinyin syllables.
     * Example (Xiaohe): "nihc" -> ["ni", "hao"], "dzji" -> ["da", "zi", "ji"] (wait: "daziji" -> ["da", "zi", "ji"]).
     */
    fun decodeToSyllables(raw: String, scheme: ShuangpinScheme): Pair<List<String>, List<Int>> {
        val clean = raw.lowercase().filter { it in 'a'..'z' }
        val table = tableFor(scheme)
        val syllables = ArrayList<String>()
        val endOffsets = ArrayList<Int>()

        var idx = 0
        while (idx < clean.length) {
            if (idx + 1 >= clean.length) {
                // Single trailing initial keystroke
                val ch = clean[idx]
                val initial = table.initials[ch] ?: ch.toString()
                syllables.add(initial)
                endOffsets.add(idx + 1)
                break
            }

            val pair = clean.substring(idx, idx + 2)
            val zero = table.zeroInitials[pair]
            if (zero != null) {
                syllables.add(zero)
                endOffsets.add(idx + 2)
                idx += 2
                continue
            }

            val c1 = clean[idx]
            val c2 = clean[idx + 1]
            val initial = table.initials[c1] ?: c1.toString()
            val candidateFinals = table.finals[c2].orEmpty()
            var resolved: String? = null
            for (fin in candidateFinals) {
                val combined = normalizeCombination(initial, fin)
                if (PinyinTable.isSyllable(combined)) {
                    resolved = combined
                    break
                }
            }
            if (resolved != null) {
                syllables.add(resolved)
                endOffsets.add(idx + 2)
                idx += 2
            } else if (PinyinTable.isSyllable(pair)) {
                syllables.add(pair)
                endOffsets.add(idx + 2)
                idx += 2
            } else {
                // Keep initial as Jianpin prefix if pair doesn't form a valid syllable yet
                syllables.add(initial)
                endOffsets.add(idx + 1)
                idx += 1
            }
        }
        return syllables to endOffsets
    }

    private fun normalizeCombination(initial: String, fin: String): String {
        if ((initial == "j" || initial == "q" || initial == "x" || initial == "y") && fin == "v") {
            return initial + "u"
        }
        if ((initial == "j" || initial == "q" || initial == "x" || initial == "y") && fin == "ve") {
            return initial + "ue"
        }
        if ((initial == "n" || initial == "l") && fin == "ue") {
            return initial + "ve"
        }
        return initial + fin
    }
}
