package io.github.immidi.typewriterime.engine

import android.content.SharedPreferences
import java.util.concurrent.ConcurrentHashMap

/**
 * Strictly offline local user-frequency boost store.
 * Remembers words/phrases the user selects to bubble them up naturally on future inputs.
 */
class UserHistoryStore(private val prefs: SharedPreferences? = null) {

    private val counts = ConcurrentHashMap<String, Int>()

    init {
        prefs?.all?.forEach { (k, v) ->
            if (k.startsWith(PREFIX) && v is Int) {
                counts[k.removePrefix(PREFIX)] = v
            }
        }
    }

    fun recordSelection(word: String) {
        if (word.isBlank() || word.length > 16) return
        val next = (counts[word] ?: 0) + 1
        counts[word] = next
        prefs?.edit()?.putInt(PREFIX + word, next)?.apply()
    }

    fun getBoost(word: String): Long {
        val c = counts[word] ?: return 0L
        return minOf(c.toLong() * 350_000L, 4_000_000L)
    }

    companion object {
        private const val PREFIX = "uh_"
    }
}
