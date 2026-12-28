package com.bambook.app.formats

import android.util.Base64
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import java.nio.charset.Charset

/** FictionBook 2 → HTML chapters. */
object Fb2Parser {
    fun parse(bytes: ByteArray, dir: File): ReflowBook {
        dir.mkdirs()
        val doc = Xml.parse(bytes.inputStream()).documentElement
        val info = doc.first("title-info")
        val title = info?.first("book-title")?.textContent?.trim().orEmpty()
        val author = info?.descendants("author")?.joinToString(", ") { a ->
            listOfNotNull(a.first("first-name")?.textContent, a.first("middle-name")?.textContent, a.first("last-name")?.textContent)
                .joinToString(" ").trim()
        }.orEmpty()
        val lang = info?.first("lang")?.textContent?.trim().orEmpty()
        val seq = info?.first("sequence")

        // Binaries (images)
        val images = HashMap<String, String>()
        File(dir, "images").mkdirs()
        doc.childElements("binary").forEach { b ->
            val id = b.attr("id") ?: return@forEach
            val ext = when (b.attr("content-type")) { "image/png" -> "png"; "image/gif" -> "gif"; else -> "jpg" }
            runCatching {
                val f = File(dir, "images/$id.$ext".replace("/", "/"))
                f.writeBytes(Base64.decode(b.textContent, Base64.DEFAULT))
                images[id] = "images/${f.name}"
            }
        }
        val coverId = info?.first("coverpage")?.first("image")?.attr("href")?.removePrefix("#")
        val cover = coverId?.let { images[it] }?.let { File(dir, it) }

        val bodies = doc.childElements("body")
        val sections = mutableListOf<Element>()
        for (b in bodies) {
            if (b.attr("name") == NOTES) continue
            val secs = b.childElements("section")
            if (secs.isEmpty()) sections += b else sections += secs
        }
        // Links name a part of the book by its id: this says which file it went to. Notes get a file that is not a chapter.
        val places = HashMap<String, String>()
        val notes = bodies.filter { it.attr("name") == NOTES }
        fun note(e: Element, file: String) { e.attr("id")?.let { places[it] = file }; e.childElements().forEach { note(it, file) } }
        notes.forEach { note(it, NOTE_FILE) }
        val noteIds = places.keys.toSet()
        sections.forEachIndexed { i, sec -> note(sec, "chapter_$i.html") }
        val links = Links(places, noteIds)
        if (notes.isNotEmpty()) {
            val sb = StringBuilder()
            notes.forEach { render(it, sb, images, 1, links, inNotes = true) }
            File(dir, NOTE_FILE).writeText(HtmlUtil.wrap(sb.toString(), title), Charsets.UTF_8)
        }
        val chapters = sections.mapIndexed { i, sec ->
            val sb = StringBuilder()
            sec.attr("id")?.let { sb.append("<a id=\"${HtmlUtil.attribute(it)}\"></a>") }
            render(sec, sb, images, 1, links)
            val f = File(dir, "chapter_$i.html")
            val t = sec.childElements("title").firstOrNull()?.textContent?.replace(Regex("\\s+"), " ")?.trim()
            f.writeText(HtmlUtil.wrap(sb.toString(), t ?: title), Charsets.UTF_8)
            Chapter(f, t?.takeIf { it.isNotBlank() } ?: "")
        }.ifEmpty { throw UnsupportedBookException("ملف FB2 فارغ", "Empty FB2 file") }
        val rtl = lang.startsWith("ar") || HtmlUtil.looksRtl(doc.textContent.take(3000))
        return ReflowBook(
            title.ifBlank { "FB2" }, author, chapters, chapters.mapIndexed { i, c -> TocEntry(c.title, i, null, 0) }, cover, rtl,
            seq?.attr("name")?.trim().orEmpty(), seq?.attr("number")?.toFloatOrNull(),
        )
    }

    private const val NOTES = "notes"
    private const val NOTE_FILE = "notes.html"

    private class Links(val places: Map<String, String>, val notes: Set<String>) {
        /** The opening tag for a link to [href]; null when it leads nowhere. */
        fun open(href: String): String? {
            if (!href.startsWith("#")) return "<a href=\"${HtmlUtil.attribute(href)}\">"
            val id = href.drop(1)
            val file = places[id] ?: return null
            return "<a href=\"$file#${HtmlUtil.attribute(id)}\"${if (id in notes) " role=\"doc-noteref\"" else ""}>"
        }
    }

    private fun render(e: Element, sb: StringBuilder, images: Map<String, String>, depth: Int, links: Links, inNotes: Boolean = false) {
        fun render(e: Element, sb: StringBuilder, images: Map<String, String>, depth: Int) = render(e, sb, images, depth, links, inNotes)
        for (i in 0 until e.childNodes.length) {
            val n = e.childNodes.item(i)
            if (n.nodeType == Node.TEXT_NODE) { sb.append(HtmlUtil.escape(n.nodeValue)); continue }
            if (n !is Element) continue
            val id = n.attr("id")?.let { " id=\"${HtmlUtil.attribute(it)}\"" }.orEmpty()
            when (n.localName2()) {
                "title" -> if (!inNotes) { // The number of a note is already in the text it belongs to.
                    sb.append("<h${depth.coerceAtMost(4)}>"); render(n, sb, images, depth); sb.append("</h${depth.coerceAtMost(4)}>")
                }
                "section" -> { sb.append("<section$id>"); render(n, sb, images, depth + 1); sb.append("</section>") }
                "p" -> { sb.append("<p$id>"); render(n, sb, images, depth); sb.append("</p>") }
                "empty-line" -> sb.append("<br/>")
                "emphasis" -> { sb.append("<em>"); render(n, sb, images, depth); sb.append("</em>") }
                "strong" -> { sb.append("<strong>"); render(n, sb, images, depth); sb.append("</strong>") }
                "epigraph", "cite" -> { sb.append("<blockquote>"); render(n, sb, images, depth); sb.append("</blockquote>") }
                "poem", "stanza" -> { sb.append("<div class=\"poem\">"); render(n, sb, images, depth); sb.append("</div>") }
                "v" -> { sb.append("<p class=\"v\">"); render(n, sb, images, depth); sb.append("</p>") }
                "subtitle" -> { sb.append("<h5>"); render(n, sb, images, depth); sb.append("</h5>") }
                "image" -> n.attr("href")?.removePrefix("#")?.let { images[it] }?.let { sb.append("<img src=\"$it\"/>") }
                "a" -> {
                    val open = n.attr("href")?.let { links.open(it) }
                    if (open != null) sb.append(open)
                    render(n, sb, images, depth)
                    if (open != null) sb.append("</a>")
                }
                else -> render(n, sb, images, depth)
            }
        }
    }
}

/** Plain text and HTML files. */
object TextParser {
    fun detectCharset(bytes: ByteArray): Charset {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) return Charsets.UTF_8
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return Charsets.UTF_16LE
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return Charsets.UTF_16BE
        val dec = Charsets.UTF_8.newDecoder()
        return try {
            dec.decode(java.nio.ByteBuffer.wrap(bytes, 0, minOf(bytes.size, 200_000)))
            Charsets.UTF_8
        } catch (e: Exception) {
            // Most non-UTF8 Arabic text files are Windows-1256.
            Charset.forName("windows-1256")
        }
    }

    fun parseTxt(bytes: ByteArray, name: String, dir: File): ReflowBook {
        dir.mkdirs()
        val text = String(bytes, detectCharset(bytes)).removePrefix("\uFEFF")
        val rtl = HtmlUtil.looksRtl(text)
        val paragraphs = text.split(Regex("\\r?\\n\\s*\\r?\\n|\\r?\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        val heads = TxtChapters.find(paragraphs).associateBy { it.at }
        // One file per heading (long ones split, the table points at the first piece); no headings: pieces of ~60k.
        class Piece(val title: String, val level: Int, val sb: StringBuilder = StringBuilder(), val first: Boolean = true)
        val pieces = mutableListOf(Piece("", 1, first = heads.isEmpty() || 0 !in heads))
        paragraphs.forEachIndexed { i, p ->
            val h = heads[i]
            if (h != null) {
                if (pieces.last().sb.isEmpty() && pieces.size == 1) pieces.clear()
                pieces += Piece(p.trim('*', '#', '=', '-', '_', '~', ' '), h.level)
                val tag = if (h.level == 0) "h1" else "h2"
                pieces.last().sb.append("<$tag>").append(HtmlUtil.escape(pieces.last().title)).append("</$tag>\n")
            } else {
                if (pieces.last().sb.length > 60_000) pieces += Piece(pieces.last().title, pieces.last().level, first = false)
                pieces.last().sb.append("<p>").append(HtmlUtil.escape(p)).append("</p>\n")
            }
        }
        val chapters = pieces.mapIndexed { i, pc ->
            val f = File(dir, "chapter_$i.html")
            f.writeText(HtmlUtil.wrap(pc.sb.toString(), name, if (rtl) "rtl" else null), Charsets.UTF_8)
            Chapter(f, pc.title)
        }
        val toc = if (heads.isEmpty()) chapters.mapIndexed { i, c -> TocEntry(c.title, i, null, 0) }
        else pieces.mapIndexedNotNull { i, pc -> if (pc.first) TocEntry(pc.title, i, null, pc.level) else null }
        return ReflowBook(name, "", chapters, toc, null, rtl)
    }

    fun parseHtml(bytes: ByteArray, name: String, dir: File): ReflowBook {
        dir.mkdirs()
        val html = String(bytes, detectCharset(bytes))
        val f = File(dir, "chapter_0.html")
        f.writeText(if (html.contains("<html", true)) html else HtmlUtil.wrap(html, name), Charsets.UTF_8)
        val title = HtmlUtil.guessTitle(html) ?: name
        val rtl = HtmlUtil.looksRtl(HtmlUtil.stripTags(html))
        return ReflowBook(title, "", listOf(Chapter(f, title)), listOf(TocEntry(title, 0, null, 0)), null, rtl)
    }
}
