package com.bambook.app.speech

/**
 * The text side of libtashkeel (github.com/mush42/libtashkeel): letters to numbers, and the model's answer back to marks.
 * Pure Kotlin, so it can be tested without Android.
 */
class TashkeelText(private val raw: String) {
    private val dropped = HashSet<Char>()
    val letters: LongArray
    val hints: LongArray

    init {
        val chars = ArrayList<Char>()
        val marks = ArrayList<String>()
        var pending = StringBuilder()
        for (c in raw) {
            if (c in MARKS) { if (chars.isNotEmpty()) pending.append(c); continue }
            val k = if (c.isDigit()) '#' else c
            if (k !in IDS) { dropped += c; continue }
            if (chars.isNotEmpty()) marks += pending.toString()
            pending = StringBuilder()
            chars += k
        }
        if (chars.isNotEmpty()) marks += pending.toString()
        letters = LongArray(chars.size) { IDS.getValue(chars[it]).toLong() }
        hints = LongArray(chars.size) { i -> (HINTS.indexOf(order(marks[i])).takeIf { it >= 0 } ?: 1).toLong() }
    }

    /** Puts the predicted marks between the letters. */
    fun withMarks(answer: IntArray): String {
        val out = StringBuilder(raw.length * 2)
        var i = 0
        for (c in raw) {
            if (c in MARKS) continue
            out.append(c)
            if (c !in dropped) { out.append(HINTS.getOrElse(answer.getOrElse(i) { 1 }) { "" }.takeIf { it != "_" }.orEmpty()); i++ }
        }
        return out.toString()
    }

    companion object {
        private const val SHADDA = '\u0651'
        private val MARKS = ('\u064B'..'\u0652').toSet()
        private val IDS: Map<Char, Int> = "_ #!\"()-./:[]«»،؛؟ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي".withIndex().associate { it.value to it.index }

        /** Marks in the model's order; shadda comes before the vowel, as in the model's own tables. */
        private val HINTS = listOf(
            "_", "", "\u064B", "\u064C", "\u064D", "\u064E", "\u064F", "\u0650", "\u0651\u064B", "\u0651\u064C", "\u0651\u064D", "\u0651\u064E", "\u0651\u064F", "\u0651\u0650", "\u0652", "\u0651",
        )

        private fun order(m: String) = if (m.length == 2 && m[1] == SHADDA) "$SHADDA${m[0]}" else m

        /** True for text that already carries its marks (the Quran, children's books, poetry). */
        fun isMarked(s: String): Boolean {
            val letters = s.count { it in '\u0621'..'\u064A' && it != '\u0640' }
            return letters > 0 && s.count { it in MARKS } > letters * 0.45f
        }
    }
}
