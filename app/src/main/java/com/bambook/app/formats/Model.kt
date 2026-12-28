package com.bambook.app.formats

import java.io.File

/** Formats Pickbook knows about. */
enum class BookFormat(val label: String, val extensions: List<String>) {
    PDF("PDF", listOf("pdf")),
    EPUB("EPUB", listOf("epub", "kepub")),
    MOBI("MOBI", listOf("mobi", "prc", "pdb")),
    AZW3("AZW3", listOf("azw3", "azw", "kf8")),
    KFX("KFX", listOf("kfx", "kflx", "azw8", "kpf")),
    FB2("FB2", listOf("fb2")),
    TXT("TXT", listOf("txt", "text", "md")),
    HTML("HTML", listOf("html", "htm", "xhtml")),
    CBZ("CBZ", listOf("cbz", "zip")),
    CBR("CBR", listOf("cbr", "rar")),
    CB7("CB7", listOf("cb7", "7z")),
    CBT("CBT", listOf("cbt", "tar")),
    UNKNOWN("?", emptyList());

    val isComic get() = this == CBZ || this == CBR || this == CB7 || this == CBT
    val isReflowable get() = this == EPUB || this == MOBI || this == AZW3 || this == FB2 || this == TXT || this == HTML

    companion object {
        val supportedExtensions: Set<String> = entries.flatMap { it.extensions }.toSet()

        fun fromFileName(name: String): BookFormat {
            val ext = name.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { ext in it.extensions } ?: UNKNOWN
        }

        /**
         * The name to give a file to other apps. Some links hand a book over as "Reportpdf", "Report.bin" or only
         * "Report"; without a known ending the receiving app calls it ".bin", so it gets the one of its [format].
         */
        fun shareName(name: String, format: BookFormat): String {
            val clean = name.replace('/', '_').trim().ifEmpty { "book" }
            if (format == UNKNOWN || fromFileName(clean) != UNKNOWN) return clean
            val ext = format.extensions.first()
            val bare = clean.replace(Regex("(?<=.)\\.bin$", RegexOption.IGNORE_CASE), "")
            if (fromFileName(bare) != UNKNOWN) return bare
            // The ending is there but lost its dot, or "(2)" came after it.
            val lost = Regex("(.*?[^\\s._-])[\\s._-]*$ext[\\s.]*(\\(\\d+\\))?[\\s.]*", RegexOption.IGNORE_CASE).matchEntire(bare)
            val stem = lost?.let { m -> m.groupValues[1] + m.groupValues[2].let { if (it.isEmpty()) "" else " $it" } } ?: bare.trimEnd('.', ' ').ifEmpty { "book" }
            return "$stem.$ext"
        }

        /** Refine using the first bytes of the file (many books have wrong extensions). */
        fun sniff(head: ByteArray, fallback: BookFormat): BookFormat {
            fun startsWith(s: String) = head.size >= s.length && s.indices.all { head[it] == s[it].code.toByte() }
            fun at(off: Int, s: String) = head.size >= off + s.length && s.indices.all { head[off + it] == s[it].code.toByte() }
            return when {
                startsWith("%PDF") -> PDF
                startsWith("Rar!") -> CBR
                head.size > 6 && head[0] == '7'.code.toByte() && head[1] == 'z'.code.toByte() &&
                    head[2] == 0xBC.toByte() && head[3] == 0xAF.toByte() -> CB7
                at(60, "BOOKMOBI") || at(60, "TEXtREAd") -> if (fallback == AZW3) AZW3 else MOBI
                startsWith("\u00eaDRMION") || startsWith("CONT") -> KFX
                startsWith("PK") -> when (fallback) {
                    EPUB, CBZ, KFX -> fallback
                    else -> if (at(30, "mimetypeapplication/epub")) EPUB else CBZ
                }
                else -> fallback
            }
        }
    }
}

data class Chapter(val file: File, val title: String)
data class TocEntry(val title: String, val chapterIndex: Int, val anchor: String?, val depth: Int)

/** A book converted into a set of local HTML files ready for the WebView reader. */
data class ReflowBook(
    val title: String,
    val author: String,
    val chapters: List<Chapter>,
    val toc: List<TocEntry>,
    val cover: File?,
    val rtl: Boolean = false,
    val series: String = "",
    val seriesIndex: Float? = null,
)

class UnsupportedBookException(message: String, val english: String = message) : Exception(message)
