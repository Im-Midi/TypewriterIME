package io.github.immidi.typewriterime.clipboard

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class ClipItem(
    val id: Long,
    val text: String,
    val pinned: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Strictly offline perforated sticky-note clipboard store (max 30 items, pinned stay at top).
 */
class ClipboardRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("typewriter_clipboard", Context.MODE_PRIVATE)
    private val items = ArrayList<ClipItem>()

    init {
        load()
        if (items.isEmpty()) {
            // Seed two helpful sample snippets on first install so clipboard UX is immediately intuitive
            items.add(ClipItem(1L, "打字机输入法 · TypewriterIME (100% 离线开源)", pinned = true))
            items.add(ClipItem(2L, "长按空格键左右滑动，试试底部金属卡扣联动移动光标！", pinned = false))
            save()
        }
    }

    fun getAll(): List<ClipItem> {
        return items.sortedWith(
            compareByDescending<ClipItem> { it.pinned }
                .thenByDescending { it.timestamp }
        )
    }

    fun pushClip(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > 1000) return
        val existingIdx = items.indexOfFirst { it.text == trimmed }
        if (existingIdx >= 0) {
            val prev = items.removeAt(existingIdx)
            items.add(0, prev.copy(timestamp = System.currentTimeMillis()))
        } else {
            items.add(0, ClipItem(System.nanoTime(), trimmed, pinned = false))
            trimToCapacity()
        }
        save()
    }

    fun togglePin(id: Long) {
        val idx = items.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val item = items[idx]
            items[idx] = item.copy(pinned = !item.pinned)
            save()
        }
    }

    fun delete(id: Long) {
        items.removeAll { it.id == id }
        save()
    }

    fun clearUnpinned() {
        items.removeAll { !it.pinned }
        save()
    }

    private fun trimToCapacity() {
        val unpinned = items.filter { !it.pinned }
        if (items.size > MAX_ITEMS && unpinned.isNotEmpty()) {
            val oldest = unpinned.minByOrNull { it.timestamp }
            if (oldest != null) items.remove(oldest)
        }
    }

    private fun load() {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                items.add(
                    ClipItem(
                        id = obj.optLong("id", i.toLong()),
                        text = obj.optString("text", ""),
                        pinned = obj.optBoolean("pinned", false),
                        timestamp = obj.optLong("ts", 0L)
                    )
                )
            }
        }
    }

    private fun save() {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("text", item.text)
                    put("pinned", item.pinned)
                    put("ts", item.timestamp)
                }
            )
        }
        prefs.edit().putString(KEY_ITEMS, arr.toString()).apply()
    }

    companion object {
        private const val KEY_ITEMS = "clip_items_v1"
        private const val MAX_ITEMS = 30
    }
}
