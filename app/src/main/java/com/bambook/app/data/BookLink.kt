package com.bambook.app.data

/**
 * Finds the matching place between a book and its audiobook. Chapters are matched by their numbers; when the titles
 * have none, the share of the whole book decides. Pure Kotlin, so it can be tested without Android.
 */
class BookLink(
    /** Title and first part of every entry in the table of contents. */
    private val toc: List<Pair<String, Int>>,
    /** Length of every part of the book, in any unit. */
    private val parts: List<Long>,
    /** Title and length of every chapter of the audiobook. */
    private val tracks: List<Pair<String, Long>>,
) {
    /** Number of parts (chapters or pages). */
    val size = parts.size

    private val textTotal = parts.sum().coerceAtLeast(1)
    private val soundTotal = tracks.sumOf { it.second }.coerceAtLeast(1)

    /** Table-of-contents entry to audio chapter. */
    private val pairs: Map<Int, Int> = run {
        val a = unique(toc.map { number(it.first) })
        val b = unique(tracks.map { number(it.first) })
        val both = a.keys intersect b.keys
        if (both.size >= 2 && both.size * 2 >= minOf(a.size, b.size)) both.associate { a.getValue(it) to b.getValue(it) } else emptyMap()
    }
    private val back = pairs.entries.associate { it.value to it.key }

    /** Part and share of it -> audio chapter and time in it. */
    fun toAudio(part: Int, share: Float): Pair<Int, Long> {
        val entry = toc.indexOfLast { it.second <= part }
        pairs[entry]?.let { track ->
            val (from, to) = span(entry)
            val here = from + ((part - toc[entry].second).let { k -> (0 until k).sumOf { parts[toc[entry].second + it] } }) + (parts[part] * share).toLong()
            return track to (tracks[track].second * ((here - from).toDouble() / (to - from).coerceAtLeast(1))).toLong().coerceIn(0, tracks[track].second)
        }
        var left = (soundTotal * ((parts.take(part).sum() + parts.getOrElse(part) { 0 } * share).toDouble() / textTotal)).toLong()
        tracks.forEachIndexed { i, t -> if (left < t.second || i == tracks.lastIndex) return i to left.coerceIn(0, t.second) else left -= t.second }
        return 0 to 0L
    }

    /** Audio chapter and time in it -> part and share of it. */
    fun toText(track: Int, ms: Long): Pair<Int, Float> {
        val length = tracks.getOrNull(track)?.second?.coerceAtLeast(1) ?: 1
        val entry = back[track]
        val at = if (entry != null) {
            val (from, to) = span(entry)
            from + ((to - from) * (ms.toDouble() / length)).toLong()
        } else (textTotal * ((tracks.take(track).sumOf { it.second } + ms).toDouble() / soundTotal)).toLong()
        var left = at
        parts.forEachIndexed { i, p -> if (left < p || i == parts.lastIndex) return i to (left.toFloat() / p.coerceAtLeast(1)).coerceIn(0f, 1f) else left -= p }
        return 0 to 0f
    }

    /** Where a contents entry starts and ends, counted over the whole text. */
    private fun span(entry: Int): Pair<Long, Long> {
        val first = toc[entry].second
        val next = toc.drop(entry + 1).firstOrNull { it.second > first }?.second ?: parts.size
        return parts.take(first).sum() to parts.take(next).sum()
    }

    private fun unique(numbers: List<Int?>): Map<Int, Int> =
        numbers.withIndex().filter { it.value != null }.groupBy { it.value!! }.filterValues { it.size == 1 }.mapValues { it.value[0].index }

    companion object {
        private val WORDS: Map<String, Int> = buildMap {
            listOf("الاول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع", "الثامن", "التاسع", "العاشر").forEachIndexed { i, w -> put(w, i + 1) }
            listOf("الاولي", "الثانيه", "الثالثه", "الرابعه", "الخامسه", "السادسه", "السابعه", "الثامنه", "التاسعه", "العاشره").forEachIndexed { i, w -> put(w, i + 1) }
            listOf(
                "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen",
                "seventeen", "eighteen", "nineteen", "twenty",
            ).forEachIndexed { i, w -> put(w, i + 1) }
        }
        private val DIGITS = Regex("\\d{1,3}")
        private val BREAK = Regex("[^\\p{L}\\p{N}]+")

        /** The chapter number in a title: "الفصل ٣", "03 - Storm", "الفصل الثالث عشر", "Chapter Three". */
        fun number(title: String): Int? {
            val t = MetaMatch.normal(title)
            DIGITS.find(t)?.let { return it.value.toInt() }
            val words = t.split(BREAK).filter { it.isNotEmpty() }
            val i = words.indexOfFirst { it in WORDS || it == "الحادي" || it == "الحاديه" || it == "العشرون" || it == "العشرين" }
            if (i < 0) return null
            if (words[i].startsWith("العشر") && words[i] !in WORDS) return 20
            val base = WORDS[words[i]] ?: 1
            return when (words.getOrNull(i + 1)) {
                "عشر", "عشره" -> base + 10
                "والعشرون", "والعشرين" -> base + 20
                "والثلاثون", "والثلاثين" -> base + 30
                else -> base
            }
        }

        /** Audiobooks that could be the same book, the most likely first. */
        /** How alike a book and an audiobook are: shared title words (0..1), plus 0.3 for the same author. */
        fun score(title: String, author: String, b: AudioBook): Float {
            val w = MetaMatch.words(MetaMatch.cleanTitle(title))
            val a = MetaMatch.words(MetaMatch.cleanTitle(b.title))
            val shared = (w intersect a).size * 2f / (w.size + a.size).coerceAtLeast(1)
            return shared + if (author.isNotBlank() && MetaMatch.sameAuthor(author, b.author)) 0.3f else 0f
        }

        fun likely(title: String, author: String, books: List<AudioBook>): List<AudioBook> = books.sortedByDescending { score(title, author, it) }

        /**
         * The audiobook for each book, for linking many at once. Best pairs go first and each audiobook is used once.
         * A book with no good match (or with one already) keeps what it has.
         */
        fun pairs(books: List<Book>, audio: List<AudioBook>, min: Float = 0.6f): Map<Long, Long> {
            val taken = books.map { it.audioId }.filter { it > 0 }.toMutableSet()
            val out = mutableMapOf<Long, Long>()
            books.filter { it.audioId <= 0 }
                .flatMap { b -> audio.map { a -> Triple(b.id, a.id, score(b.title, b.author, a)) } }
                .filter { it.third >= min }.sortedByDescending { it.third }
                .forEach { (b, a) -> if (b !in out && a !in taken) { out[b] = a; taken += a } }
            return out
        }
    }
}
