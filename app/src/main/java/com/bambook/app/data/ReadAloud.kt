package com.bambook.app.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.InputStream
import java.util.zip.ZipInputStream

/** EPUB 3 books that carry their own narration (Media Overlays), shown with a small badge. */
object ReadAloud {
    private val _ids = MutableStateFlow<Set<Long>>(emptySet())
    val ids: StateFlow<Set<Long>> = _ids
    private fun prefs(c: Context) = c.getSharedPreferences("reader", Context.MODE_PRIVATE)

    fun load(c: Context) {
        _ids.value = prefs(c).getStringSet("readAloud", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    }

    fun mark(c: Context, id: Long, on: Boolean) {
        if (_ids.value.isEmpty()) load(c)
        if ((id in _ids.value) == on) return
        _ids.value = if (on) _ids.value + id else _ids.value - id
        prefs(c).edit().putStringSet("readAloud", _ids.value.map { it.toString() }.toSet()).apply()
    }

    /** True when the zip holds a SMIL file. Reads only entry names and stops at the first one. */
    fun hasNarration(input: InputStream): Boolean = ZipInputStream(input.buffered()).use { z ->
        while (true) {
            val e = z.nextEntry ?: return false
            if (e.name.endsWith(".smil", ignoreCase = true)) return true
        }
        @Suppress("UNREACHABLE_CODE") false
    }

    fun check(c: Context, id: Long, uri: Uri) {
        val on = runCatching { c.contentResolver.openInputStream(uri)?.use { hasNarration(it) } }.getOrNull() ?: return
        mark(c, id, on)
    }
}
