package com.bambook.app.speech

import android.content.Context
import com.bambook.app.formats.Sentence
import org.json.JSONObject

/** The voice of one character. [tone] is -1 for deeper, 1 for higher. */
data class Role(val label: String, val who: Who, val voice: Voice?, val tone: Int)

/**
 * What the reader decided about the characters of one book: voices by name, and speakers corrected by hand.
 * Kept in the "reader" settings under the book's file name, so a backup carries it to another phone.
 */
data class Cast(val roles: Map<String, Role> = emptyMap(), val fixes: Map<String, String> = emptyMap()) {
    val known: Map<String, Who> get() = roles.mapValues { it.value.who }

    /** Puts the corrections of the reader into the parts of chapter [chapter]. */
    fun fix(chapter: Int, lines: List<Sentence>, parts: List<List<Part>>): List<List<Part>> = if (fixes.isEmpty()) parts else parts.mapIndexed { i, ps ->
        val f = fixes[place(chapter, lines[i])] ?: return@mapIndexed ps
        if (f == NARRATOR) return@mapIndexed listOf(Part(lines[i].text, Who.NARRATOR))
        val (who, name) = when (f) {
            MAN -> Who.MAN to null
            WOMAN -> Who.WOMAN to null
            else -> (roles[f]?.who ?: Who.SOMEONE) to f
        }
        // Without marked speech in it, the whole sentence is what the character says.
        if (ps.all { it.who == Who.NARRATOR }) listOf(Part(lines[i].text, who, name)) else ps.map { if (it.who == Who.NARRATOR) it else it.copy(who = who, name = name) }
    }

    companion object {
        const val NARRATOR = "#n"
        const val MAN = "#m"
        const val WOMAN = "#w"
        fun place(chapter: Int, s: Sentence) = "$chapter:${s.start}"

        private fun prefs(c: Context) = c.getSharedPreferences("reader", Context.MODE_PRIVATE)

        fun load(c: Context, book: String): Cast = runCatching {
            val j = JSONObject(prefs(c).getString("cast:$book", null) ?: return Cast())
            val r = j.getJSONObject("roles")
            val f = j.getJSONObject("fixes")
            Cast(
                r.keys().asSequence().associateWith { k ->
                    r.getJSONObject(k).let { o -> Role(o.getString("label"), Who.valueOf(o.getString("who")), Voice.entries.firstOrNull { it.id == o.optString("voice") }, o.optInt("tone")) }
                },
                f.keys().asSequence().associateWith { f.getString(it) },
            )
        }.getOrDefault(Cast())

        fun save(c: Context, book: String, cast: Cast) {
            val r = JSONObject()
            cast.roles.forEach { (k, v) -> r.put(k, JSONObject().put("label", v.label).put("who", v.who.name).put("voice", v.voice?.id.orEmpty()).put("tone", v.tone)) }
            prefs(c).edit().putString("cast:$book", JSONObject().put("roles", r).put("fixes", JSONObject(cast.fixes)).toString()).apply()
            Speech.recast(c)
        }
    }
}
