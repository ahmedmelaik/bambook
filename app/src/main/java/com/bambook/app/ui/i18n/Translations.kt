package com.bambook.app.ui.i18n

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/**
 * One language: English sentences and what they are in it. Sentences with something put into them are kept as
 * "Page {0} of {1}" and recognised by their shape. Pure Kotlin, so it can be tested without Android.
 */
class Phrases(private val pairs: Map<String, String>) {
    private class Shape(val parts: List<String>, val holes: List<Int>, val to: String) {
        val fixed = parts.sumOf { it.length }

        /** What stands in the holes, or null when [s] has another shape. */
        fun fit(s: String): List<String>? {
            if (s.length < fixed || !s.startsWith(parts.first()) || !s.endsWith(parts.last())) return null
            val end = s.length - parts.last().length
            val got = ArrayList<String>(holes.size)
            var at = parts.first().length
            for (i in 1 until parts.lastIndex) {
                val k = s.indexOf(parts[i], at)
                if (k < 0 || k + parts[i].length > end) return null
                got += s.substring(at, k)
                at = k + parts[i].length
            }
            if (at > end) return null
            got += s.substring(at, end)
            return got
        }
    }

    private val shapes = pairs.filter { HOLE.containsMatchIn(it.key) }.map { (en, to) ->
        Shape(HOLE.split(en), HOLE.findAll(en).map { it.groupValues[1].toInt() }.toList(), to)
    }.sortedByDescending { it.fixed }

    /** Answers already found; sentences with numbers in them come again and again. */
    private val known = ConcurrentHashMap<String, String>()

    fun say(en: String): String {
        pairs[en]?.let { if (!HOLE.containsMatchIn(en)) return it }
        known[en]?.let { return it }
        var out = en
        for (s in shapes) {
            val got = s.fit(en) ?: continue
            out = HOLE.replace(s.to) { m -> got.getOrElse(s.holes.indexOf(m.groupValues[1].toInt())) { "" } }
            break
        }
        if (known.size > 2000) known.clear()
        known[en] = out
        return out
    }

    companion object {
        private val HOLE = Regex("\\{(\\d)\\}")

        /** Reads a file of lines "English, tab, translation"; "\n" inside a sentence is written as two letters. */
        fun read(text: String) = Phrases(
            text.lineSequence().mapNotNull { l -> l.indexOf('\t').takeIf { it > 0 }?.let { l.substring(0, it).replace("\\n", "\n") to l.substring(it + 1).replace("\\n", "\n") } }.toMap(),
        )
    }
}

/** The languages other than Arabic and English, read from assets/i18n when they are first needed. */
object Translations {
    private var app: Context? = null
    private val loaded = ConcurrentHashMap<AppLang, Phrases>()
    private val none = Phrases(emptyMap())

    fun init(c: Context) { app = c.applicationContext }

    fun of(lang: AppLang): Phrases = loaded[lang] ?: run {
        val c = app ?: return none
        val made = runCatching { Phrases.read(c.assets.open("i18n/${lang.code}.txt").bufferedReader().use { it.readText() }) }.getOrDefault(none)
        loaded[lang] = made
        made
    }
}
