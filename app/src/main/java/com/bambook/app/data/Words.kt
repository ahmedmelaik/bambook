package com.bambook.app.data

import android.content.Context
import com.bambook.app.formats.Wording
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** A word the reader looked up. [box] counts the right answers in a row, [due] is when to ask again. */
data class SavedWord(
    val word: String, val book: String = "", val sentence: String = "", val meaning: String = "", val box: Int = 0, val at: Long = System.currentTimeMillis(), val due: Long = at,
) {
    val known get() = box >= DAYS.size

    /** The same word after an answer: later each time it was right, from the start when it was wrong. */
    fun answered(right: Boolean, now: Long): SavedWord {
        val b = if (right) box + 1 else 0
        return copy(box = b, due = now + if (right) DAYS[(b - 1).coerceAtMost(DAYS.size - 1)] * 86_400_000L else 600_000L)
    }

    companion object { private val DAYS = intArrayOf(1, 3, 7, 16, 35) }
}

/** Looked-up words, kept in the "reader" settings so a backup carries them. */
object Words {
    private val _all = MutableStateFlow<List<SavedWord>>(emptyList())
    val all: StateFlow<List<SavedWord>> = _all
    private fun prefs(c: Context) = c.getSharedPreferences("reader", Context.MODE_PRIVATE)

    fun load(c: Context) {
        _all.value = runCatching {
            val a = JSONArray(prefs(c).getString("words", "[]"))
            List(a.length()) { i ->
                a.getJSONObject(i).let {
                    SavedWord(it.getString("w"), it.optString("b"), it.optString("s"), it.optString("m"), it.optInt("x"), it.optLong("a"), it.optLong("d"))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun store(c: Context, list: List<SavedWord>) {
        _all.value = list
        val a = JSONArray(list.map { JSONObject().put("w", it.word).put("b", it.book).put("s", it.sentence).put("m", it.meaning).put("x", it.box).put("a", it.at).put("d", it.due) })
        prefs(c).edit().putString("words", a.toString()).apply()
    }

    /** True when the word is new. Longer pieces of text are not words. */
    fun add(c: Context, text: String, book: String, sentence: String): Boolean {
        val w = text.trim().trim { !it.isLetterOrDigit() && it !in '\u064B'..'\u0652' }
        if (Wording.count(w) !in 1..3 || _all.value.any { Wording.key(it.word) == Wording.key(w) }) return false
        store(c, listOf(SavedWord(w, book, sentence)) + _all.value)
        return true
    }

    fun update(c: Context, w: SavedWord) = store(c, _all.value.map { if (it.at == w.at && it.word == w.word) w else it })
    fun delete(c: Context, w: SavedWord) = store(c, _all.value.filterNot { it.at == w.at && it.word == w.word })
}
