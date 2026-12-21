package com.bambook.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A book the reader wants but does not have yet. [cover] is the link it was found with; the picture itself is kept in [Wishes.picture]. */
data class Wish(val title: String, val author: String = "", val cover: String = "", val note: String = "", val at: Long = System.currentTimeMillis())

/** The "want to read" shelf, kept in the "reader" settings so a backup carries it. Pictures come back from their links. */
object Wishes {
    private val _all = MutableStateFlow<List<Wish>>(emptyList())
    val all: StateFlow<List<Wish>> = _all
    private fun prefs(c: Context) = c.getSharedPreferences("reader", Context.MODE_PRIVATE)

    fun load(c: Context) {
        _all.value = runCatching {
            val a = JSONArray(prefs(c).getString("wishes", "[]"))
            List(a.length()) { i -> a.getJSONObject(i).let { Wish(it.getString("t"), it.optString("a"), it.optString("c"), it.optString("n"), it.optLong("at")) } }
        }.getOrDefault(emptyList())
    }

    private fun store(c: Context, list: List<Wish>) {
        _all.value = list
        prefs(c).edit().putString("wishes", JSONArray(list.map { JSONObject().put("t", it.title).put("a", it.author).put("c", it.cover).put("n", it.note).put("at", it.at) }).toString()).apply()
    }

    fun add(c: Context, w: Wish) = store(c, listOf(w) + _all.value.filterNot { it.at == w.at })
    fun update(c: Context, w: Wish) = store(c, _all.value.map { if (it.at == w.at) w else it })
    fun delete(c: Context, w: Wish) { picture(c, w).delete(); store(c, _all.value.filterNot { it.at == w.at }) }

    fun picture(c: Context, w: Wish) = File(c.filesDir, "wishes").resolve("${w.at}.jpg")

    /** Downloads the cover once; null when there is none. */
    suspend fun cover(c: Context, w: Wish): String? {
        val f = picture(c, w)
        if (f.isFile) return f.path
        if (w.cover.isBlank()) return null
        val got = CoverSearch.fetch(c, w.cover)?.path?.let { File(it) } ?: return null
        return withContext(Dispatchers.IO) { runCatching { f.parentFile?.mkdirs(); got.copyTo(f, true); got.delete(); f.path }.getOrNull() }
    }

    /** Whether a library title is this wish. */
    fun same(w: Wish, title: String, author: String) =
        MetaMatch.score(w.title, w.author, title, author) >= MetaMatch.STRONG ||
            // Without an author a one-word title scores low, but the very same title is enough here.
            (w.author.isBlank() && MetaMatch.normal(MetaMatch.cleanTitle(w.title)).trim() == MetaMatch.normal(MetaMatch.cleanTitle(title)).trim())
}
