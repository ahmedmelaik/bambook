package com.bambook.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** A shelf the reader made. Books are kept by file name, so a restored backup finds them again. */
data class UserShelf(val name: String, val books: Set<String> = emptySet())

/** Changes to the list of shelves. Pure Kotlin, so it can be tested without Android. */
object ShelfList {
    const val MAX_NAME = 40

    fun clean(name: String) = name.trim().replace(Regex("\\s+"), " ").take(MAX_NAME).trim()

    /** Same shelf however it was typed: letter case and Arabic letter shapes do not matter. */
    private fun key(name: String) = MetaMatch.normal(clean(name))
    fun find(all: List<UserShelf>, name: String) = all.firstOrNull { key(it.name) == key(name) }

    /** Puts [files] on the shelves in [on] (made when missing) and takes them off the shelves in [off]. */
    fun place(all: List<UserShelf>, files: Collection<String>, on: Collection<String>, off: Collection<String> = emptyList()): List<UserShelf> {
        var out = all
        for (name in on) {
            if (clean(name).isEmpty()) continue
            val old = find(out, name)
            out = if (old == null) out + UserShelf(clean(name), files.toSet()) else out.map { if (it === old) it.copy(books = it.books + files) else it }
        }
        for (name in off) find(out, name)?.let { old -> out = out.map { if (it === old) it.copy(books = it.books - files.toSet()) else it } }
        return out
    }

    /** Null when the new name is empty or belongs to another shelf. */
    fun rename(all: List<UserShelf>, from: String, to: String): List<UserShelf>? {
        val old = find(all, from) ?: return null
        val taken = find(all, to)
        if (clean(to).isEmpty() || taken != null && taken !== old) return null
        return all.map { if (it === old) it.copy(name = clean(to)) else it }
    }

    fun encode(all: List<UserShelf>): String = JSONArray(all.map { JSONObject().put("n", it.name).put("b", JSONArray(it.books.toList())) }).toString()

    fun decode(json: String?): List<UserShelf> = runCatching {
        val a = JSONArray(json ?: "[]")
        List(a.length()) { i -> a.getJSONObject(i).let { o -> UserShelf(o.getString("n"), o.getJSONArray("b").let { b -> List(b.length()) { b.getString(it) }.toSet() }) } }
    }.getOrDefault(emptyList())
}

/** The reader's own shelves, kept in the "reader" settings so a backup carries them. */
object Shelves {
    private val _all = MutableStateFlow<List<UserShelf>>(emptyList())
    val all: StateFlow<List<UserShelf>> = _all
    private fun prefs(c: Context) = c.getSharedPreferences("reader", Context.MODE_PRIVATE)

    fun load(c: Context) { _all.value = ShelfList.decode(prefs(c).getString("shelves", null)) }

    private fun store(c: Context, list: List<UserShelf>) {
        _all.value = list
        prefs(c).edit().putString("shelves", ShelfList.encode(list)).apply()
    }

    fun place(c: Context, files: Collection<String>, on: Collection<String>, off: Collection<String> = emptyList()) = store(c, ShelfList.place(_all.value, files, on, off))
    fun rename(c: Context, from: String, to: String): Boolean = ShelfList.rename(_all.value, from, to)?.let { store(c, it); true } ?: false
    fun delete(c: Context, name: String) = store(c, _all.value.filterNot { it.name == name })
}
