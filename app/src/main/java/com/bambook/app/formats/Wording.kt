package com.bambook.app.formats

/** Finds whole words in a text, with or without Arabic vowel marks. Pure Kotlin, so it can be tested without Android. */
object Wording {
    private val MARKS = '\u064B'..'\u0652'
    private fun bare(c: Char) = c in MARKS || c == '\u0670' || c == '\u0640'
    private val WORD = Regex("[\\p{L}\\p{M}\\p{N}\\u0640'’]+")

    /** A word without vowel marks and in small letters. Letter shapes stay: "على" and "علي" are two words. */
    fun key(word: String): String = WORD.findAll(word).joinToString(" ") { m -> strip(m.value) }
    fun strip(word: String) = buildString { word.forEach { if (!bare(it)) append(it.lowercaseChar()) } }.trim('\'', '’')

    fun count(text: String) = WORD.findAll(text).count { m -> m.value.any { it.isLetter() } }

    /** Replacements by first word; the longest phrase wins. */
    class Index(words: Map<String, String>) {
        private val by = words.map { (w, say) -> key(w).split(' ') to say }.filter { it.first[0].isNotEmpty() && it.second.isNotBlank() }.sortedByDescending { it.first.size }.groupBy { it.first[0] }

        fun apply(text: String): String {
            if (by.isEmpty()) return text
            val tokens = WORD.findAll(text).toList()
            val keys = tokens.map { strip(it.value) }
            val out = StringBuilder(text.length + 16)
            var at = 0
            var i = 0
            while (i < tokens.size) {
                // "وسالم" and "فسالم" are said like "سالم".
                val joined = keys[i].length > 2 && keys[i][0] in "وف"
                val hit = find(keys, i, keys[i])?.let { "" to it } ?: if (joined) find(keys, i, keys[i].drop(1))?.let { "${keys[i][0]}\u064E" to it } else null
                if (hit == null) { i++; continue }
                val (said, n) = hit.second
                out.append(text, at, tokens[i].range.first).append(hit.first).append(said)
                at = tokens[i + n - 1].range.last + 1
                i += n
            }
            return out.append(text, at, text.length).toString()
        }

        private fun find(keys: List<String>, i: Int, first: String): Pair<String, Int>? =
            by[first]?.firstOrNull { (w, _) -> (1 until w.size).all { keys.getOrNull(i + it) == w[it] } }?.let { it.second to it.first.size }
    }
}
