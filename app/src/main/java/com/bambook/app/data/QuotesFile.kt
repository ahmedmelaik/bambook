package com.bambook.app.data

/** Writes highlights and notes as a file to keep. Pure Kotlin, so it can be tested without Android. */
object QuotesFile {
    class Part(val title: String, val author: String, val marks: List<Highlight>)

    private fun ordered(p: Part) = p.marks.sortedWith(compareBy({ it.chapter }, { it.start }))

    /** Signs that Markdown would read as formatting. */
    private fun plain(s: String) = s.replace(Regex("([\\\\`*_\\[\\]<>#])"), "\\\\$1")
    private fun oneLine(s: String) = s.replace(Regex("\\s+"), " ").trim()

    fun markdown(heading: String, parts: List<Part>): String = buildString {
        append("# ").append(plain(oneLine(heading))).append("\n")
        for (p in parts) {
            // One book: its title is already the heading.
            if (parts.size > 1) append("\n## ").append(plain(oneLine(p.title))).append("\n")
            if (p.author.isNotBlank()) append("\n*").append(plain(oneLine(p.author))).append("*\n")
            var place: String? = null
            for (h in ordered(p)) {
                val at = oneLine(h.label)
                if (at.isNotEmpty() && at != place) { append(if (parts.size > 1) "\n### " else "\n## ").append(plain(at)).append("\n"); place = at }
                if (h.quote.isNotBlank()) append("\n").append(h.quote.trim().lines().joinToString("\n") { ("> " + plain(it.trim())).trimEnd() }).append("\n")
                if (h.note.isNotBlank()) append("\n").append(plain(h.note.trim())).append("\n")
            }
        }
    }

    fun text(heading: String, parts: List<Part>): String = buildString {
        append(oneLine(heading)).append("\n")
        for (p in parts) {
            if (parts.size > 1) append("\n\n").append(oneLine(p.title)).append("\n")
            if (p.author.isNotBlank()) append(oneLine(p.author)).append("\n")
            var place: String? = null
            for (h in ordered(p)) {
                val at = oneLine(h.label)
                if (at.isNotEmpty() && at != place) { append("\n— ").append(at).append("\n"); place = at }
                if (h.quote.isNotBlank()) append("\n«").append(h.quote.trim()).append("»\n")
                if (h.note.isNotBlank()) append(if (h.quote.isBlank()) "\n" else "").append(h.note.trim()).append("\n")
            }
        }
    }

    /** A name every file system takes. */
    fun fileName(title: String, extension: String): String =
        oneLine(title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ")).trim('.', ' ').take(80).trim().ifEmpty { "Pickbook" } + "." + extension
}
