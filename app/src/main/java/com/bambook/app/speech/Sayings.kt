package com.bambook.app.speech

import android.content.Context
import com.bambook.app.formats.Wording
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/** The reader's own corrections of how words are said, for all books. Kept in the "reader" settings, so a backup carries them. */
object Sayings {
    private val _all = MutableStateFlow<Map<String, String>>(emptyMap())

    /** Word as written, and how to say it. */
    val all: StateFlow<Map<String, String>> = _all
    @Volatile private var index = Wording.Index(emptyMap())

    private fun prefs(c: Context) = c.getSharedPreferences("reader", Context.MODE_PRIVATE)

    fun load(c: Context) {
        val j = runCatching { JSONObject(prefs(c).getString("sayings", "{}")!!) }.getOrDefault(JSONObject())
        publish(j.keys().asSequence().associateWith { j.getString(it) })
    }

    private fun publish(m: Map<String, String>) { index = Wording.Index(m); _all.value = m }

    fun save(c: Context, word: String, say: String) = store(c, without(word) + (word.trim() to say.trim()))
    fun delete(c: Context, word: String) = store(c, without(word))

    fun of(word: String): String? = _all.value.entries.firstOrNull { Wording.key(it.key) == Wording.key(word) }?.value
    private fun without(word: String) = _all.value.filterKeys { Wording.key(it) != Wording.key(word) }

    private fun store(c: Context, m: Map<String, String>) {
        prefs(c).edit().putString("sayings", JSONObject(m).toString()).apply()
        publish(m)
        Speech.refresh(c)
    }

    fun apply(text: String): String = index.apply(text)
}
