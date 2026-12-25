package com.bambook.app.formats.epub

import com.bambook.app.formats.BookZip
import com.bambook.app.formats.Chapter
import com.bambook.app.formats.HtmlUtil
import com.bambook.app.formats.ReflowBook
import com.bambook.app.formats.TocEntry
import com.bambook.app.formats.UnsupportedBookException
import com.bambook.app.formats.Xml
import com.bambook.app.formats.attr
import com.bambook.app.formats.childElements
import com.bambook.app.formats.descendants
import com.bambook.app.formats.first
import org.w3c.dom.Element
import java.io.File
import java.io.InputStream
import java.net.URLDecoder
import java.util.zip.ZipInputStream

object EpubParser {
    private const val DAMAGED_PAGE = """<html xmlns="http://www.w3.org/1999/xhtml"><head><title></title></head><body>
<p dir="rtl">هذا الجزء تالف في ملف الكتاب ولا يمكن عرضه.</p>
<p dir="ltr">This part is damaged in the book file and cannot be shown.</p></body></html>"""

    /** Unzip [input] into [dir] (guarding against zip-slip). Returns the files that are damaged, for [parse]. */
    fun unzip(input: InputStream, dir: File): Set<File> {
        val root = dir.canonicalPath + File.separator
        return BookZip.extract(input, dir) { name -> File(dir, name).canonicalFile.takeIf { it.path.startsWith(root) } }
    }

    /** Reads only the OPF inside the zip to get the series, without extracting the book. */
    fun readSeries(input: InputStream): Pair<String, Float?>? {
        ZipInputStream(input.buffered()).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                if (e.isDirectory || !e.name.endsWith(".opf", true)) continue
                val opf = runCatching { Xml.parse(zis.readBytes().inputStream()).documentElement }.getOrNull() ?: return null
                val metas = opf.first("metadata")?.descendants("meta").orEmpty()
                var series = metas.firstOrNull { it.attr("name") == "calibre:series" }?.attr("content")?.trim().orEmpty()
                var index = metas.firstOrNull { it.attr("name") == "calibre:series_index" }?.attr("content")?.trim()?.toFloatOrNull()
                if (series.isEmpty()) {
                    metas.firstOrNull { it.attr("property") == "belongs-to-collection" }?.let { c ->
                        series = c.textContent.trim()
                        val id = c.attr("id")
                        if (id != null) index = metas.firstOrNull { it.attr("refines") == "#$id" && it.attr("property") == "group-position" }
                            ?.textContent?.trim()?.toFloatOrNull()
                    }
                }
                return if (series.isNotEmpty()) series to index else null
            }
        }
        return null
    }

    /** A chapter that is in [damaged] keeps its place in the book, with a page that says so. */
    fun parse(dir: File, damaged: Set<File> = emptySet()): ReflowBook {
        if (File(dir, "META-INF/encryption.xml").exists() && isDrm(File(dir, "META-INF/encryption.xml"))) {
            throw UnsupportedBookException("هذا الكتاب محمي بـ DRM ولا يمكن فتحه", "This book is DRM protected and cannot be opened")
        }
        val container = File(dir, "META-INF/container.xml")
        val opfPath = if (container.exists()) {
            Xml.parse(container).documentElement.first("rootfile")?.attr("full-path")
        } else null
        val opfFile = opfPath?.let { File(dir, decode(it)) }?.takeIf { it.exists() }
            ?: dir.walkTopDown().firstOrNull { it.extension.equals("opf", true) }
            ?: throw UnsupportedBookException("ملف EPUB تالف (لا يوجد OPF)", "Damaged EPUB file (no OPF)")
        val opfDir = opfFile.parentFile!!
        val opf = Xml.parse(opfFile).documentElement

        val metadata = opf.first("metadata")
        val title = metadata?.first("title")?.textContent?.trim().orEmpty()
        val author = metadata?.descendants("creator")?.joinToString(", ") { it.textContent.trim() }.orEmpty()
        val language = metadata?.first("language")?.textContent?.trim().orEmpty()
        val metas = metadata?.descendants("meta").orEmpty()
        var series = metas.firstOrNull { it.attr("name") == "calibre:series" }?.attr("content")?.trim().orEmpty()
        var seriesIndex = metas.firstOrNull { it.attr("name") == "calibre:series_index" }?.attr("content")?.trim()?.toFloatOrNull()
        if (series.isEmpty()) {
            metas.firstOrNull { it.attr("property") == "belongs-to-collection" }?.let { c ->
                series = c.textContent.trim()
                val id = c.attr("id")
                if (id != null) seriesIndex = metas.firstOrNull { it.attr("refines") == "#$id" && it.attr("property") == "group-position" }
                    ?.textContent?.trim()?.toFloatOrNull()
            }
        }

        data class Item(val id: String, val href: String, val type: String, val props: String)
        val manifest = opf.first("manifest")?.childElements("item")?.map {
            Item(it.attr("id").orEmpty(), decode(it.attr("href").orEmpty()), it.attr("media-type").orEmpty(), it.attr("properties").orEmpty())
        }.orEmpty()
        val byId = manifest.associateBy { it.id }

        val spineEl = opf.first("spine")
        val rtl = spineEl?.attr("page-progression-direction") == "rtl" ||
            language.startsWith("ar") || language.startsWith("fa") || language.startsWith("he") || language.startsWith("ur")

        val chapters = spineEl?.childElements("itemref").orEmpty()
            .filter { it.attr("linear") != "no" }
            .mapNotNull { byId[it.attr("idref")] }
            .map { File(opfDir, it.href) }
            .onEach { if (it.canonicalFile in damaged) it.writeText(DAMAGED_PAGE) }
            .filter { it.exists() }
            .map { Chapter(it, "") }
            .ifEmpty { throw UnsupportedBookException("لا يحتوي الكتاب على صفحات", "The book has no pages") }

        val chapterIndex = chapters.mapIndexed { i, c -> c.file.canonicalPath to i }.toMap()

        // Cover
        val coverItem = manifest.firstOrNull { "cover-image" in it.props.split(' ') }
            ?: metadata?.descendants("meta")?.firstOrNull { it.attr("name") == "cover" }?.attr("content")?.let { byId[it] }
            ?: manifest.firstOrNull { it.type.startsWith("image/") && (it.id.contains("cover", true) || it.href.contains("cover", true)) }
        val cover = coverItem?.let { File(opfDir, it.href) }?.takeIf { it.exists() && it.extension.lowercase() != "svg" }

        // TOC: EPUB3 nav first, then NCX.
        val toc = mutableListOf<TocEntry>()
        fun resolve(base: File, href: String): Pair<Int, String?>? {
            val path = decode(href.substringBefore('#'))
            val anchor = href.substringAfter('#', "").ifEmpty { null }
            val f = if (path.isEmpty()) base else File(base.parentFile, path)
            val idx = chapterIndex[f.canonicalPath] ?: return null
            return idx to anchor
        }
        manifest.firstOrNull { "nav" in it.props.split(' ') }?.let { nav ->
            runCatching {
                val navFile = File(opfDir, nav.href)
                val doc = Xml.parse(navFile).documentElement
                val tocNav = doc.descendants("nav").firstOrNull { it.attr("type")?.contains("toc") == true }
                    ?: doc.descendants("nav").firstOrNull()
                fun walk(ol: Element, depth: Int) {
                    for (li in ol.childElements("li")) {
                        val a = li.childElements().firstOrNull { it.nodeName.endsWith("a") || it.nodeName.endsWith("span") }
                        val href = a?.attr("href")
                        val label = a?.textContent?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
                        if (href != null && label.isNotEmpty()) resolve(navFile, href)?.let { (i, anc) -> toc += TocEntry(label, i, anc, depth) }
                        li.childElements("ol").forEach { walk(it, depth + 1) }
                    }
                }
                tocNav?.childElements("ol")?.forEach { walk(it, 0) }
            }
        }
        if (toc.isEmpty()) {
            val ncxId = spineEl?.attr("toc")
            val ncx = (ncxId?.let { byId[it] } ?: manifest.firstOrNull { it.type == "application/x-dtbncx+xml" })
            ncx?.let { item ->
                runCatching {
                    val ncxFile = File(opfDir, item.href)
                    val doc = Xml.parse(ncxFile).documentElement
                    fun walk(parent: Element, depth: Int) {
                        for (np in parent.childElements("navpoint")) {
                            val label = np.first("text")?.textContent?.trim().orEmpty()
                            val src = np.childElements("content").firstOrNull()?.attr("src")
                            if (src != null && label.isNotEmpty()) resolve(ncxFile, src)?.let { (i, anc) -> toc += TocEntry(label, i, anc, depth) }
                            walk(np, depth + 1)
                        }
                    }
                    doc.first("navmap")?.let { walk(it, 0) }
                }
            }
        }
        val named = chapters.mapIndexed { i, c ->
            c.copy(title = toc.firstOrNull { it.chapterIndex == i }?.title ?: "")
        }
        val finalToc = toc.ifEmpty { named.mapIndexed { i, c -> TocEntry(c.title, i, null, 0) } }
        val rtlGuess = rtl || runCatching { HtmlUtil.looksRtl(HtmlUtil.stripTags(named[minOf(1, named.size - 1)].file.readText())) }.getOrDefault(false)
        return ReflowBook(title.ifBlank { opfFile.nameWithoutExtension }, author, named, finalToc, cover, rtlGuess, series, seriesIndex)
    }

    private fun isDrm(f: File): Boolean = runCatching {
        val t = f.readText()
        // Font obfuscation is fine; anything else means real DRM.
        val algos = Regex("Algorithm=\"([^\"]+)\"").findAll(t).map { it.groupValues[1] }.toList()
        algos.any { !it.contains("obfuscation") && !it.contains("fonts") && !it.contains("idpf.org/2008/embedding") && !it.contains("ns.adobe.com/pdf/enc#RC") }
    }.getOrDefault(false)

    private fun decode(s: String) = runCatching { URLDecoder.decode(s.replace("+", "%2B"), "UTF-8") }.getOrDefault(s)
}
