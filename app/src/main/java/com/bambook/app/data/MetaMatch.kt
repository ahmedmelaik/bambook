package com.bambook.app.data

/** Decides whether something found online is really the same book. Pure Kotlin, so it can be tested without Android. */
object MetaMatch {
    const val STRONG = 0.75f
    const val MAYBE = 0.45f

    private val NUMBER = Regex("\\d+")
    private val NOISE = setOf("روايه", "كتاب", "سلسله", "قصه", "the", "an", "of", "novel", "book", "pdf", "epub", "mobi", "mp3", "m4b")
    private val SERIES = listOf(
        Regex("\\(([^()]+?)[\\s,،:]*(?:#|book|vol\\.?|volume|part|العدد|الجزء|رقم|الكتاب)\\s*(\\d+(?:\\.\\d+)?)\\)", RegexOption.IGNORE_CASE),
        Regex(":\\s*([^:()]+?)[\\s,،]+(?:book|volume|vol\\.?|الكتاب|الجزء)\\s*(\\d+(?:\\.\\d+)?)\\s*$", RegexOption.IGNORE_CASE),
    )

    /** Arabic digits to 0-9, letters that people write in several ways made equal, marks dropped. */
    fun normal(s: String): String = buildString {
        for (c in s.lowercase()) when (c) {
            in '\u0660'..'\u0669' -> append('0' + (c - '\u0660'))
            in '\u06F0'..'\u06F9' -> append('0' + (c - '\u06F0'))
            in '\u064B'..'\u0652', '\u0640' -> Unit
            'أ', 'إ', 'آ' -> append('ا')
            'ة' -> append('ه')
            'ى' -> append('ي')
            else -> append(c)
        }
    }

    fun words(s: String): Set<String> = normal(s).split(Regex("[^\\p{L}\\p{N}]+"))
        .filter { it.length > 1 && it.any { c -> c.isLetter() } && it !in NOISE }
        .map { if (it.length > 4 && it.startsWith("ال")) it.drop(2) else it }.toSet()

    private fun numbers(s: String) = NUMBER.findAll(normal(s)).map { it.value.trimStart('0') }.filter { it.length < 4 }.toSet()

    /** File names make poor search words: drop site names, formats and bracketed notes. */
    fun cleanTitle(title: String): String = title
        .replace(Regex("[_+]+"), " ").replace(Regex("\\[[^\\]]*\\]"), " ").replace(Regex("(?i)\\S*(www\\.|\\.com|\\.net|\\.org|t\\.me)\\S*"), " ")
        .replace(Regex("(?i)\\b(pdf|epub|mobi|azw3|mp3|m4b)\\b"), " ").replace(Regex("\\s-\\s"), " ").replace(Regex("\\s+"), " ").trim()
        .ifEmpty { title }

    /**
     * Searches to try in order, best first. Shops match Arabic letter by letter, so a title typed with a final "ه" is also
     * tried with "ة", and "Author - Title" file names are tried by their parts.
     */
    fun queries(title: String, author: String): List<String> {
        val clean = cleanTitle(title)
        val parts = title.split(Regex("\\s+[-–—]\\s+")).map { cleanTitle(it) }.filter { words(it).isNotEmpty() }
        val taa = { s: String -> s.replace(Regex("(?<=[\\u0621-\\u064A]{3})ه(?![\\u0621-\\u064A])"), "ة") }
        val hamza = { s: String -> s.replace(Regex("(?<![\\u0621-\\u064A])اسطورة"), "أسطورة").replace(Regex("(?<![\\u0621-\\u064A])احمد"), "أحمد") }
        val base = listOf("$clean $author".trim(), clean) + if (parts.size > 1) parts.sortedByDescending { words(it).size } else emptyList()
        return (base.take(1) + base.drop(1).map { hamza(taa(it)) } + base.take(1).map { hamza(taa(it)) }).map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(4)
    }

    /** 0..1: how likely [hitTitle] by [hitAuthor] is the book called [title] by [author] (which may be unknown). */
    fun score(title: String, author: String, hitTitle: String, hitAuthor: String): Float {
        val by = words(hitAuthor)
        val clean = cleanTitle(title)
        // File names often carry the author too; that is not part of the title.
        val mine = (words(clean) - by).ifEmpty { words(clean) }
        // Titles that are only a number ("1984") have no words to compare.
        if (mine.isEmpty()) return if (normal(clean).trim() == normal(hitTitle).trim()) { if (words(author).any { it in by }) 0.95f else 0.6f } else 0f
        val main = hitTitle.substringBefore('(').substringBefore(':')
        var best = listOf(hitTitle, main).maxOf { t ->
            val theirs = (words(t) - by).ifEmpty { words(t) }
            val same = mine.count { it in theirs }.toFloat()
            if (same == 0f || theirs.isEmpty()) 0f else 2 * same / (mine.size + theirs.size)
        }
        if (best == 0f) return 0f
        val known = words(author).ifEmpty { words(clean).intersect(by) }
        if (known.isNotEmpty() && by.isNotEmpty()) {
            // Names in another alphabet cannot be compared, so they say nothing.
            val sameScript = arabic(known) == arabic(by)
            if (known.any { it in by }) best += 0.15f else if (sameScript) best -= 0.3f
        }
        // Many books share a one-word title, so without the author it is only a guess.
        if (known.isEmpty() && mine.size == 1) best = minOf(best, 0.7f)
        // "Part 7" must not get the cover of part 8.
        val want = numbers(clean)
        val got = numbers(hitTitle)
        if (want.isNotEmpty() && want.none { it in got }) best = minOf(best, 0.6f) else if (want.isEmpty() && got.isNotEmpty()) best -= 0.15f
        return best.coerceIn(0f, 1f)
    }

    fun sameAuthor(a: String, b: String) = words(a).intersect(words(b)).isNotEmpty()

    /** True when [author], or the title itself, tells who wrote the book called [title]. */
    fun knowsAuthor(title: String, author: String, hitAuthor: String) = words(author).isNotEmpty() || words(cleanTitle(title)).any { it in words(hitAuthor) }

    private fun arabic(w: Set<String>) = w.any { it.any { c -> c in '\u0600'..'\u06FF' } }

    /** "Title (Series, #3)" or "Title: Series, Book 3" → series name and number. */
    fun seriesIn(title: String): Pair<String, Float?>? = SERIES.firstNotNullOfOrNull { it.find(title) }
        ?.let { m -> m.groupValues[1].trim().takeIf { it.length > 1 }?.let { it to m.groupValues[2].toFloatOrNull() } }
}
