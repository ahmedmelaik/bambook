package com.bambook.app.formats

/** Chapter headings in plain text books, for books that come with no table of contents. Pure Kotlin. */
object TxtChapters {
    /** A heading line: its paragraph index, and 0 for a part (باب، جزء، Part) or 1 for a chapter. */
    data class Heading(val at: Int, val level: Int)

    private const val AR_NUM = "(?:[0-9٠-٩]+|[ivxlcdmIVXLCDM]+|الأول[ى]?|الثاني[ة]?|الثالث[ة]?|الرابع[ة]?|الخامس[ة]?|السادس[ة]?|السابع[ة]?|الثامن[ة]?|التاسع[ة]?|العاشر[ة]?|الحادي|الحادية|الثاني عشر|[^\\s:.،-]{2,12})"
    private val arPart = Regex("^(?:ال)?(?:باب|جزء|قسم|كتاب)\\s+$AR_NUM.*")
    private val arChapter = Regex("^(?:ال)?(?:فصل|مقالة|حلقة|درس)\\s+$AR_NUM.*")
    private val enPart = Regex("^(?:part|book|volume)\\s+(?:[0-9]+|[ivxlcdm]+|one|two|three|four|five|six|seven|eight|nine|ten|first|second|third)\\b.*", RegexOption.IGNORE_CASE)
    private val enChapter = Regex("^(?:chapter|section|letter)\\s+(?:[0-9]+|[ivxlcdm]+|[a-z]+)\\b.*", RegexOption.IGNORE_CASE)
    private val alone = setOf(
        "مقدمة", "المقدمة", "تمهيد", "التمهيد", "خاتمة", "الخاتمة", "تقديم", "الإهداء", "إهداء", "الفهرس", "ملحق", "الملحق",
        "introduction", "preface", "prologue", "epilogue", "foreword", "afterword", "conclusion", "contents",
    )

    fun level(line: String): Int? {
        val t = line.trim().trim('*', '#', '=', '-', '_', '~', ' ').trim()
        if (t.isEmpty() || t.length > 70) return null
        // A sentence ends with a full stop or comma; a heading rarely does (but "Chapter I." does).
        val words = t.split(Regex("\\s+")).size
        if (words > 10) return null
        val plain = t.trimEnd('.', ':', '：').lowercase()
        return when {
            arPart.matches(t) || enPart.matches(t) -> 0
            arChapter.matches(t) || enChapter.matches(t) -> 1
            plain in alone -> 1
            else -> null
        }
    }

    /** The headings, or none when there are too few to trust (fewer than 2). Levels collapse to 1 when no parts. */
    fun find(paragraphs: List<String>): List<Heading> {
        val found = paragraphs.mapIndexedNotNull { i, p -> level(p)?.let { Heading(i, it) } }
        val chapters = found.count { it.level == 1 && level(paragraphs[it.at])?.let { _ -> paragraphs[it.at].trim().lowercase().trimEnd('.', ':') !in alone } == true }
        val parts = found.count { it.level == 0 }
        if (chapters + parts < 2) return emptyList()
        // Only parts: show them as the chapters.
        return if (chapters == 0) found.map { it.copy(level = 1) } else found
    }
}
