package com.bambook.app.data

import android.content.Context

/** How fast each book is read and the name of the chapter it is open at, for "2 hours left" on Home. */
object Pace {
    private fun prefs(c: Context) = c.getSharedPreferences("pace", Context.MODE_PRIVATE)

    /** Steps bigger than this are jumps through the book, not reading. */
    private const val STEP = 0.03f

    fun addTime(c: Context, id: Long, ms: Long) {
        val p = prefs(c)
        p.edit().putLong("t$id", p.getLong("t$id", 0) + ms).apply()
    }

    fun moved(c: Context, id: Long, from: Float, to: Float) {
        val step = to - from
        if (step <= 0f || step > STEP) return
        val p = prefs(c)
        p.edit().putFloat("g$id", p.getFloat("g$id", 0f) + step).apply()
    }

    fun setChapter(c: Context, id: Long, name: String) = prefs(c).edit().putString("c$id", name).apply()
    fun chapter(c: Context, id: Long): String = prefs(c).getString("c$id", "").orEmpty()

    fun left(c: Context, id: Long, progress: Float): Long? = prefs(c).let { left(it.getLong("t$id", 0), it.getFloat("g$id", 0f), progress) }

    /** Time to the end of the book, from the time already spent on [read] of it. Null until there is enough to judge by. */
    fun left(ms: Long, read: Float, progress: Float): Long? {
        if (ms < 5 * 60_000 || read < 0.01f || progress >= 0.98f) return null
        val rest = (ms / read * (1 - progress)).toLong()
        // Nobody needs the exact minute of a guess.
        val round = if (rest > 3_600_000) 10 * 60_000L else 60_000L
        return ((rest + round / 2) / round * round).coerceAtLeast(60_000)
    }
}
