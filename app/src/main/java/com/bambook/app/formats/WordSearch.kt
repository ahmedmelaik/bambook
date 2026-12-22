package com.bambook.app.formats

/** Finds a phrase in a row of words, the way ChapterText compares letters. Pure Kotlin. */
object WordSearch {
    /** The places in [words] that [query] touches. */
    fun find(words: List<String>, query: String): List<Int> {
        val want = ChapterText.fold(query.trim()).first.trim()
        if (want.isEmpty()) return emptyList()
        val all = StringBuilder()
        // The word that every letter came from.
        val from = ArrayList<Int>()
        words.forEachIndexed { i, w ->
            val f = ChapterText.fold(w).first.trim()
            if (f.isEmpty()) return@forEachIndexed
            if (all.isNotEmpty()) { all.append(' '); from += i }
            f.forEach { all.append(it); from += i }
        }
        val out = LinkedHashSet<Int>()
        var k = all.indexOf(want)
        while (k >= 0) {
            for (j in k until k + want.length) if (all[j] != ' ') out += from[j]
            k = all.indexOf(want, k + want.length)
        }
        return out.toList()
    }
}
