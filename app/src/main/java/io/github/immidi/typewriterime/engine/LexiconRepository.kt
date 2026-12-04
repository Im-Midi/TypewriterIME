package io.github.immidi.typewriterime.engine

import android.content.res.AssetManager
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader

/**
 * Compact in-memory offline lexicon backed by MIT-licensed TSV assets:
 * - zh_chars.tsv
 * - zh_phrases.tsv
 * - en_words.tsv
 */
class LexiconRepository {

    data class WordEntry(val text: String, val freq: Int)
    data class PhraseEntry(val pinyin: String, val text: String, val freq: Int)

    private val charsByPinyin = HashMap<String, MutableList<WordEntry>>(512)
    private val charsByPrefix = HashMap<String, MutableList<WordEntry>>(1024)
    private val phrasesByPinyin = HashMap<String, MutableList<WordEntry>>(40000)
    private val phrasesByJianpin = HashMap<String, MutableList<PhraseEntry>>(16000)
    private val phrasesByT9 = HashMap<String, MutableList<PhraseEntry>>(16000)
    private val englishAll = ArrayList<WordEntry>(10200)
    private val englishByPrefix2 = HashMap<String, MutableList<WordEntry>>(700)
    private val englishExact = HashMap<String, Int>(10200)

    @Volatile
    var isLoaded: Boolean = false
        private set

    fun loadFromAssets(assets: AssetManager) {
        if (isLoaded) return
        synchronized(this) {
            if (isLoaded) return
            loadStreams(
                zhChars = assets.open("zh_chars.tsv"),
                zhPhrases = assets.open("zh_phrases.tsv"),
                enWords = assets.open("en_words.tsv")
            )
        }
    }

    fun loadFromDirectory(assetsDir: File) {
        if (isLoaded) return
        synchronized(this) {
            if (isLoaded) return
            loadStreams(
                zhChars = File(assetsDir, "zh_chars.tsv").inputStream(),
                zhPhrases = File(assetsDir, "zh_phrases.tsv").inputStream(),
                enWords = File(assetsDir, "en_words.tsv").inputStream()
            )
        }
    }

    private fun loadStreams(zhChars: InputStream, zhPhrases: InputStream, enWords: InputStream) {
        // 1. Load Chinese single characters
        BufferedReader(InputStreamReader(zhChars, Charsets.UTF_8)).useLines { lines ->
            for (line in lines) {
                val tab1 = line.indexOf('\t')
                if (tab1 <= 0) continue
                val tab2 = line.indexOf('\t', tab1 + 1)
                if (tab2 <= tab1) continue
                val ch = line.substring(0, tab1)
                val pyList = line.substring(tab1 + 1, tab2)
                val freq = line.substring(tab2 + 1).toIntOrNull() ?: 1
                val entry = WordEntry(ch, freq)

                var start = 0
                while (start <= pyList.length) {
                    val comma = pyList.indexOf(',', start)
                    val py = if (comma == -1) pyList.substring(start) else pyList.substring(start, comma)
                    if (py.isNotEmpty()) {
                        charsByPinyin.getOrPut(py) { ArrayList() }.add(entry)
                        // Register prefixes (1..min(3, len)) for incomplete typing
                        val maxP = minOf(3, py.length)
                        for (plen in 1..maxP) {
                            val pref = py.substring(0, plen)
                            val bucket = charsByPrefix.getOrPut(pref) { ArrayList() }
                            if (bucket.size < 45) bucket.add(entry)
                        }
                    }
                    if (comma == -1) break
                    start = comma + 1
                }
            }
        }
        charsByPinyin.values.forEach { list -> list.sortByDescending { it.freq } }
        charsByPrefix.values.forEach { list -> list.sortByDescending { it.freq } }

        // 2. Load Chinese phrases (input TSV is already frequency-descending!)
        BufferedReader(InputStreamReader(zhPhrases, Charsets.UTF_8)).useLines { lines ->
            for (line in lines) {
                val tab1 = line.indexOf('\t')
                if (tab1 <= 0) continue
                val tab2 = line.indexOf('\t', tab1 + 1)
                if (tab2 <= tab1) continue
                val py = line.substring(0, tab1)
                val phrase = line.substring(tab1 + 1, tab2)
                val freq = line.substring(tab2 + 1).toIntOrNull() ?: 1

                val pBucket = phrasesByPinyin.getOrPut(py) { ArrayList(2) }
                if (pBucket.size < 16) {
                    pBucket.add(WordEntry(phrase, freq))
                }

                // Index Jianpin initials (e.g. "ni hao shi jie" -> "nhsj")
                val initials = extractInitials(py)
                if (initials.length in 2..6) {
                    val jBucket = phrasesByJianpin.getOrPut(initials) { ArrayList(4) }
                    if (jBucket.size < 18) {
                        jBucket.add(PhraseEntry(py, phrase, freq))
                    }
                }

                // Index full T9 digit code for top phrases (up to 16 digits)
                val t9 = PinyinTable.toT9Digits(py)
                if (t9.length in 2..16) {
                    val tBucket = phrasesByT9.getOrPut(t9) { ArrayList(3) }
                    if (tBucket.size < 12) {
                        tBucket.add(PhraseEntry(py, phrase, freq))
                    }
                }
            }
        }

        // 3. Load English words
        BufferedReader(InputStreamReader(enWords, Charsets.UTF_8)).useLines { lines ->
            for (line in lines) {
                val tab = line.indexOf('\t')
                if (tab <= 0) continue
                val word = line.substring(0, tab)
                val freq = line.substring(tab + 1).toIntOrNull() ?: 1
                val entry = WordEntry(word, freq)
                englishAll.add(entry)
                englishExact[word] = freq
                val key1 = word.substring(0, 1)
                englishByPrefix2.getOrPut(key1) { ArrayList() }.add(entry)
                if (word.length >= 2) {
                    val key2 = word.substring(0, 2)
                    englishByPrefix2.getOrPut(key2) { ArrayList() }.add(entry)
                }
            }
        }

        isLoaded = true
    }

    fun getCharsExact(pinyin: String): List<WordEntry> = charsByPinyin[pinyin].orEmpty()

    fun getCharsByPrefix(prefix: String): List<WordEntry> {
        val exact = charsByPinyin[prefix]
        if (!exact.isNullOrEmpty()) return exact
        return charsByPrefix[prefix.take(3)].orEmpty()
    }

    fun getPhrasesExact(spacedPinyin: String): List<WordEntry> = phrasesByPinyin[spacedPinyin].orEmpty()

    fun getPhrasesByJianpin(initials: String): List<PhraseEntry> = phrasesByJianpin[initials].orEmpty()

    fun getPhrasesByT9(digits: String): List<PhraseEntry> = phrasesByT9[digits].orEmpty()

    fun getEnglishBucket(prefix: String): List<WordEntry> {
        if (prefix.isEmpty()) return emptyList()
        return if (prefix.length >= 2) {
            englishByPrefix2[prefix.substring(0, 2)].orEmpty()
        } else {
            englishByPrefix2[prefix.substring(0, 1)].orEmpty()
        }
    }

    fun getEnglishExactFreq(wordLower: String): Int? = englishExact[wordLower]

    fun getAllEnglishWords(): List<WordEntry> = englishAll

    private fun extractInitials(spacedPinyin: String): String {
        val sb = StringBuilder(6)
        var takeNext = true
        for (i in spacedPinyin.indices) {
            val ch = spacedPinyin[i]
            if (ch == ' ') {
                takeNext = true
            } else if (takeNext) {
                sb.append(ch)
                takeNext = false
            }
        }
        return sb.toString()
    }

    companion object {
        @Volatile
        private var sharedInstance: LexiconRepository? = null

        fun shared(): LexiconRepository {
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: LexiconRepository().also { sharedInstance = it }
            }
        }
    }
}
