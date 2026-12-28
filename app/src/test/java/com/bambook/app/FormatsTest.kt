package com.bambook.app

import com.bambook.app.formats.BookFormat
import com.bambook.app.formats.ChapterText
import com.bambook.app.formats.ComicExtractor
import com.bambook.app.formats.Glyph
import com.bambook.app.formats.Opds
import com.bambook.app.formats.OpdsLink
import com.bambook.app.formats.Fb2Parser
import com.bambook.app.formats.HtmlUtil
import com.bambook.app.formats.PdfLines
import com.bambook.app.formats.PdfPlace
import com.bambook.app.formats.WebLinks
import com.bambook.app.formats.mobi.MobiParser
import com.bambook.app.formats.TextParser
import com.bambook.app.formats.TxtChapters
import com.bambook.app.formats.UnsupportedBookException
import com.bambook.app.formats.WordSearch
import com.bambook.app.formats.epub.EpubParser
import com.bambook.app.formats.epub.MediaOverlay
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class FormatsTest {
    private val dir: File = Files.createTempDirectory("bam").toFile()

    @After fun clean() { dir.deleteRecursively() }

    @Test fun `a shared book always has its ending`() {
        fun pdf(name: String) = BookFormat.shareName(name, BookFormat.PDF)
        assertEquals("Report.pdf", pdf("Reportpdf"))
        assertEquals("تقرير السنة.pdf", pdf("تقرير السنةpdf"))
        assertEquals("Report.pdf", pdf("Report_pdf"))
        assertEquals("Report.pdf", pdf("Report"))
        assertEquals("Report.pdf", pdf("Report.bin"))
        assertEquals("Report.pdf", pdf("Report.pdf.bin"))
        assertEquals("Report.pdf", pdf("Reportpdf.bin"))
        assertEquals("Report (2).pdf", pdf("Reportpdf (2)"))
        assertEquals("Report (1).pdf", pdf("Report.pdf (1)"))
        assertEquals("v1.5 notes.pdf", pdf("v1.5 notes"))
        assertEquals("pdf.pdf", pdf("pdf"))
        assertEquals("book.pdf", pdf(" "))
        assertEquals("a_b.pdf", pdf("a/b.pdf"))
        assertEquals("Novel.epub", BookFormat.shareName("Novelepub", BookFormat.EPUB))
        // Names that are right already stay letter for letter.
        for (n in listOf("Report.pdf", "Report.PDF", "my.old.book.pdf")) assertEquals(n, pdf(n))
        assertEquals("comic.zip", BookFormat.shareName("comic.zip", BookFormat.CBZ))
        assertEquals("Book.azw", BookFormat.shareName("Book.azw", BookFormat.KFX))
    }

    private fun zip(vararg files: Pair<String, String>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z -> files.forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } }
    }.toByteArray()

    private fun page(body: String) = """<html xmlns="http://www.w3.org/1999/xhtml"><head><title>x</title></head><body>$body</body></html>"""

    private val container = """<container xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OPS/book.opf"/></rootfiles></container>"""

    private fun epub() = zip(
        "mimetype" to "application/epub+zip",
        "META-INF/container.xml" to container,
        "../outside.txt" to "no",
        "OPS/book.opf" to """<package xmlns="http://www.idpf.org/2007/opf" xmlns:dc="http://purl.org/dc/elements/1.1/"><metadata>
            <dc:title>كتاب التجربة</dc:title><dc:creator>مؤلف</dc:creator><dc:language>ar</dc:language>
            <meta property="belongs-to-collection" id="c">السلسلة</meta><meta refines="#c" property="group-position">2</meta></metadata>
            <manifest><item id="nav" href="nav.xhtml" properties="nav" media-type="application/xhtml+xml"/>
            <item id="a" href="one%20a.xhtml" media-type="application/xhtml+xml" media-overlay="s"/><item id="b" href="two.xhtml" media-type="application/xhtml+xml"/>
            <item id="s" href="one.smil" media-type="application/smil+xml"/><item id="m" href="one.mp3" media-type="audio/mpeg"/></manifest>
            <spine><itemref idref="a"/><itemref idref="b"/><itemref idref="nav" linear="no"/></spine></package>""",
        "OPS/nav.xhtml" to """<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><body><nav epub:type="toc"><ol>
            <li><a href="one%20a.xhtml">الباب الأول</a><ol><li><a href="one%20a.xhtml#s2">فصل</a></li></ol></li><li><a href="two.xhtml">الباب الثاني</a></li></ol></nav></body></html>""",
        "OPS/one a.xhtml" to page("<p id=\"p1\">نص أول</p><p id=\"s2\">نص ثان</p>"),
        "OPS/two.xhtml" to page("<p>نص ثالث</p>"),
        "OPS/one.mp3" to "sound",
        "OPS/one.smil" to """<smil xmlns="http://www.w3.org/ns/SMIL"><body><par><text src="one%20a.xhtml#p1"/><audio src="one.mp3" clipBegin="0:00:01.5" clipEnd="2.5s"/></par>
            <par><text src="one%20a.xhtml#s2"/><audio src="gone.mp3" clipBegin="0s" clipEnd="1s"/></par></body></smil>""",
    )

    @Test fun epubIsReadWithItsContentsAndSeries() {
        val root = File(dir, "e")
        EpubParser.unzip(epub().inputStream(), root)
        val b = EpubParser.parse(root)
        assertEquals("كتاب التجربة", b.title)
        assertEquals("مؤلف", b.author)
        assertTrue(b.rtl)
        assertEquals(2, b.chapters.size)
        assertEquals("السلسلة", b.series)
        assertEquals(2f, b.seriesIndex)
        assertEquals(listOf("الباب الأول", "فصل", "الباب الثاني"), b.toc.map { it.title })
        assertEquals(listOf(0, 1, 0), b.toc.map { it.depth })
        assertEquals("s2", b.toc[1].anchor)
        assertEquals("السلسلة" to 2f, EpubParser.readSeries(epub().inputStream()))
        assertFalse("a zip must not write outside its folder", File(dir, "outside.txt").exists())
    }

    /** The place of [name]'s own header in a zip, and of its content after it. */
    private fun ByteArray.entry(name: String): Pair<Int, Int> {
        val n = name.toByteArray()
        val at = (0..size - n.size).first { i -> n.indices.all { this[i + it] == n[it] } }
        return at - 30 to at + n.size
    }

    /** Adds an empty entry marked as compressed with no bytes at all, the way some book makers do. */
    private fun withHollow(book: ByteArray, name: String): ByteArray {
        val n = name.toByteArray()
        fun le(v: Int, bytes: Int) = ByteArray(bytes) { (v shr (8 * it)).toByte() }
        fun int(at: Int) = (0..3).sumOf { (book[at + it].toInt() and 0xff) shl (8 * it) }
        val end = book.size - 22
        val list = int(end + 16)
        val count = (book[end + 10].toInt() and 0xff) + 1
        val sizes = le(0, 4) + le(0, 4) + le(0, 4) + le(n.size, 2) + le(0, 2)
        val local = le(0x04034b50, 4) + le(20, 2) + le(0, 2) + le(8, 2) + le(0, 4) + sizes + n
        val listed = le(0x02014b50, 4) + le(20, 2) + le(20, 2) + le(0, 2) + le(8, 2) + le(0, 4) + sizes + le(0, 2) + le(0, 2) + le(0, 2) + le(0, 4)
        // The new entry goes first, so every other one moves by its length.
        val old = book.copyOfRange(list, end)
        var at = 0
        while (at < old.size) {
            fun short(i: Int) = (old[i].toInt() and 0xff) or ((old[i + 1].toInt() and 0xff) shl 8)
            le(int(list + at + 42) + local.size, 4).copyInto(old, at + 42)
            at += 46 + short(at + 28) + short(at + 30) + short(at + 32)
        }
        val entries = listed + le(0, 4) + n + old
        return local + book.copyOfRange(0, list) + entries +
            le(0x06054b50, 4) + le(0, 4) + le(count, 2) + le(count, 2) + le(entries.size, 4) + le(local.size + list, 4) + le(0, 2)
    }

    private fun read(book: ByteArray) = File(dir, "z${book.contentHashCode()}").let { EpubParser.parse(it, EpubParser.unzip(book.inputStream(), it)) }

    @Test fun emptyEntriesMarkedAsCompressedDoNotStopTheBook() {
        for (name in listOf("OPS/", "OPS/empty.css")) {
            val book = withHollow(epub(), name)
            val old = runCatching { ZipInputStream(book.inputStream()).use { z -> while (z.nextEntry != null) z.readBytes() } }
            assertEquals("invalid stored block lengths", old.exceptionOrNull()?.message)
            assertEquals(2, read(book).chapters.size)
        }
        val comic = withHollow(zip("p/2.jpg" to "b", "p/10.jpg" to "c", "p/1.jpg" to "a"), "p/")
        val pages = ComicExtractor.extract(BookFormat.CBZ, { comic.inputStream() }, { error("not needed") }, File(dir, "c"))
        assertEquals(listOf("a", "b", "c"), pages.map { it.readText() })
    }

    @Test fun damagedPartsLeaveTheRestOfTheBook() {
        fun spoiled(name: String) = epub().also { b -> b.entry(name).second.let { b.fill(0, it, it + 8) } }
        val chapter = read(spoiled("OPS/two.xhtml"))
        assertEquals(2, chapter.chapters.size)
        assertTrue(chapter.chapters[0].file.readText().contains("نص أول"))
        assertTrue(chapter.chapters[1].file.readText().contains("هذا الجزء تالف"))
        assertTrue(read(spoiled("OPS/one.mp3")).chapters[1].file.readText().contains("نص ثالث"))
    }

    @Test fun unfinishedDownloadsSaySo() {
        val book = epub()
        for (size in listOf(book.size / 4, book.size / 2)) {
            val e = runCatching { read(book.copyOf(size)) }.exceptionOrNull()
            assertTrue("$e", e is UnsupportedBookException && e.message!!.contains("تالف"))
        }
    }

    @Test fun narrationKeepsOnlyClipsWithSound() {
        val root = File(dir, "n")
        EpubParser.unzip(epub().inputStream(), root)
        val clips = MediaOverlay.read(root, EpubParser.parse(root).chapters.map { it.file })
        assertEquals(1, clips.size)
        assertEquals(listOf<Any>(0, "p1", 1500L, 2500L), clips[0].let { listOf(it.chapter, it.id, it.begin, it.end) })
    }

    @Test fun clocks() {
        assertEquals(3_723_500L, MediaOverlay.clock("1:02:03.5"))
        assertEquals(500L, MediaOverlay.clock("500ms"))
        assertEquals(90_000L, MediaOverlay.clock("1.5min"))
        assertNull(MediaOverlay.clock("soon"))
    }

    @Test fun textFilesGetChaptersFromTheirHeadings() {
        val text = "كلام قبل الكتاب\n\nالباب الأول\n\nالفصل الأول\n\nفقرة أولى.\n\nالفصل الثاني: الرحلة\n\nفقرة ثانية."
        val b = TextParser.parseTxt(text.toByteArray(), "كتاب", File(dir, "t"))
        assertEquals(listOf("الباب الأول", "الفصل الأول", "الفصل الثاني: الرحلة"), b.toc.map { it.title }.filter { it.isNotEmpty() })
        assertTrue(b.rtl)
        assertTrue(b.chapters.last().file.readText().contains("فقرة ثانية."))
    }

    @Test fun oldArabicTextFiles() {
        assertEquals(Charset.forName("windows-1256"), TextParser.detectCharset("مرحبا بكم في المكتبة".toByteArray(Charset.forName("windows-1256"))))
        assertEquals(Charsets.UTF_8, TextParser.detectCharset("مرحبا".toByteArray()))
    }

    @Test fun headings() {
        assertEquals(0, TxtChapters.level("Part II"))
        assertEquals(1, TxtChapters.level("Chapter One"))
        assertEquals(1, TxtChapters.level("*** الخاتمة ***"))
        assertNull(TxtChapters.level("في الباب الأول من البيت وقف الرجل ينتظر صديقه الذي تأخر"))
        assertEquals(emptyList<Any>(), TxtChapters.find(listOf("Chapter One", "text")))
    }

    @Test fun searchFindsWordsWithoutMarks() {
        val hits = ChapterText.find("قال أَحْمَدُ لأخته: المدرسةُ بعيدة. ورأى أحمد البحر.", "احمد", 3)
        assertEquals(2, hits.size)
        assertEquals(3, hits[0].chapter)
        assertEquals(1, hits[1].nth)
    }

    @Test fun addressesInPlainText() {
        assertEquals("https://example.com/a_(b)", WebLinks.of("(https://example.com/a_(b)),"))
        assertEquals("https://www.site.org", WebLinks.of("www.site.org."))
        assertEquals("mailto:me@mail.example.com", WebLinks.of("me@mail.example.com،"))
        for (w in listOf("www.", "https://", "a@b", "3.5", "كتاب")) assertNull(w, WebLinks.of(w))
    }

    @Test fun pdfBoxesOnTurnedPages() {
        // A box at the top left of a page 100 wide and 200 high, whose crop box starts at 10, 20.
        fun at(turn: Int) = PdfPlace.shares(10f, 200f, 60f, 220f, 10f, 20f, 100f, 200f, turn).map { Math.round(it * 100) }
        assertEquals(listOf(0, 0, 50, 10), at(0))
        assertEquals(listOf(90, 0, 100, 50), at(90))
        assertEquals(listOf(50, 90, 100, 100), at(180))
        assertEquals(listOf(0, 50, 10, 100), at(-90))
    }

    @Test fun linksInKindleBooks() {
        // Made by Calibre from one page: the first chapter links to a heading and to a note further on.
        for (name in listOf("links.mobi", "links.azw3")) {
            val b = MobiParser(javaClass.getResourceAsStream("/$name")!!.readBytes()).extractTo(File(dir, name))
            val first = b.chapters[0].file.readText()
            assertTrue(name, "href=\"https://example.com/a\"" in first)
            for ((label, target) in listOf("Go to two" to "Chapter Two TARGET", "1" to "NOTE one words")) {
                val (file, id) = Regex("""href="([^"#]*)#([^"]+)"[^>]*>$label</a>""").find(first)!!.destructured
                val text = File(b.chapters[0].file.parentFile, file.ifEmpty { b.chapters[0].file.name }).readText()
                val after = HtmlUtil.stripTags(text.substringAfter("<a id=\"$id\"></a>", ""))
                assertTrue("$name $label: ${after.take(40)}", after.startsWith(target))
            }
        }
    }

    @Test fun linksInFb2() {
        val book = """<?xml version="1.0" encoding="utf-8"?><FictionBook xmlns:l="http://www.w3.org/1999/xlink"><description><title-info><book-title>T</book-title></title-info></description>
            <body><section id="one"><title><p>One</p></title><p>See <a l:href="#n1" type="note">[1]</a>, <a l:href="#two">two</a>, <a l:href="https://example.com/?a=1&amp;b=2">web</a> and <a l:href="#lost">lost</a></p></section>
            <section id="two"><title><p>Two</p></title><p>End</p></section></body>
            <body name="notes"><section id="n1"><title><p>1</p></title><p>The note.</p></section></body></FictionBook>"""
        val b = Fb2Parser.parse(book.toByteArray(), File(dir, "fb2"))
        assertEquals(2, b.chapters.size)
        val first = b.chapters[0].file.readText()
        assertTrue(first, """<a href="notes.html#n1" role="doc-noteref">[1]</a>, <a href="chapter_1.html#two">two</a>, <a href="https://example.com/?a=1&amp;b=2">web</a> and lost""" in first)
        assertTrue("""<a id="two"></a>""" in b.chapters[1].file.readText())
        assertTrue("""<section id="n1"><p>The note.</p></section>""" in File(dir, "fb2/notes.html").readText())
    }

    @Test fun phraseInPdfWords() {
        val words = listOf("في", "المدرسةِ", "الكبيرة", "درس", "أحمد", "في", "المدرسه")
        assertEquals(listOf(1, 2), WordSearch.find(words, "المدرسة الكبيرة"))
        assertEquals(listOf(1, 6), WordSearch.find(words, "المدرسة"))
        assertEquals(listOf(4), WordSearch.find(words, "حمد"))
        assertEquals(emptyList<Int>(), WordSearch.find(words, "  "))
    }

    /** Signs of width 10 as a PDF draws them: [seen] from left to right. */
    private fun drawn(seen: String, y: Float, x: Float = 0f) = seen.mapIndexedNotNull { i, c -> if (c == ' ') null else Glyph(c.toString(), x + i * 10f, y, 10f, 12f) }
    private fun lines(g: List<Glyph>) = PdfLines.text(PdfLines.of(g)).lines()

    @Test fun arabicPdfLinesAreReadFromTheRight() {
        assertEquals(listOf("قال أحمد: نعم"), lines(drawn("معن :دمحأ لاق", 20f)))
        assertEquals(listOf("عام 1925 مع Sir Tom (هنا)"), lines(drawn("(انه) Sir Tom عم 1925 ماع", 20f)))
        assertEquals("as typed, not as drawn", listOf("(هنا) ص 45-50"), lines(drawn("50-45 ص )انه(", 20f)))
        assertEquals(listOf("في 12.5 و 7"), lines(drawn("7 و 12.5 يف", 20f)))
    }

    @Test fun aMostlyLatinLineOnAnArabicPage() {
        assertEquals(listOf("هذا سطر عربي طويل للغاية", "Thomas Hill ثم"), lines(drawn("ةياغلل ليوط يبرع رطس اذه", 20f) + drawn("مث Thomas Hill", 40f)))
    }

    @Test fun marksJoinTheirLetter() {
        val g = drawn("ملع", 20f) + Glyph("\u064F", 14f, 18f, 0f, 12f)
        assertEquals(listOf("عل\u064Fم"), lines(g))
    }

    @Test fun columnsStayApart() {
        val g = drawn("left one", 20f) + drawn("left two", 40f) + drawn("right one", 20f, 200f) + drawn("right two", 40f, 200f)
        assertEquals(listOf("left one", "left two", "right one", "right two"), lines(g))
    }

    @Test fun sentencesKeepTheirPlaces() {
        val text = "الجملة الأولى. الجملة الثانية؟ نعم!"
        val all = ChapterText.sentences(text)
        assertEquals(3, all.size)
        all.forEach { assertEquals(it.text, text.substring(it.start, it.end)) }
    }

    @Test fun filesAreKnownByTheirFirstBytes() {
        assertEquals(BookFormat.PDF, BookFormat.sniff("%PDF-1.7".toByteArray(), BookFormat.EPUB))
        assertEquals(BookFormat.CBR, BookFormat.sniff("Rar!....".toByteArray(), BookFormat.CBZ))
        assertEquals(BookFormat.EPUB, BookFormat.sniff(epub().copyOf(80), BookFormat.UNKNOWN).let { if (it == BookFormat.CBZ) BookFormat.EPUB else it })
        assertEquals(BookFormat.EPUB, BookFormat.fromFileName("a.b.EPUB"))
    }

    @Test fun pagesInNaturalOrder() {
        assertEquals(listOf("p1", "p2", "p10"), listOf("p10", "p2", "p1").sortedWith { a, b -> ComicExtractor.naturalCompare(a, b) })
    }

    @Test fun catalog() {
        val xml = """<feed xmlns="http://www.w3.org/2005/Atom"><title>C</title><link rel="next" href="?page=2"/><link rel="search" href="/s?q={searchTerms}"/>
            <entry><title>Shelf</title><link rel="subsection" type="application/atom+xml;profile=opds-catalog" href="/shelf"/></entry>
            <entry><title>Book</title><author><name>A</name></author><link rel="http://opds-spec.org/acquisition" type="application/pdf" href="b.pdf"/>
            <link rel="http://opds-spec.org/acquisition/open-access" type="application/epub+zip" href="b.epub"/></entry>
            <entry><title>Shop</title><link rel="http://opds-spec.org/acquisition/buy" type="application/epub+zip" href="buy"/></entry></feed>"""
        val f = Opds.parse(xml.byteInputStream(), "https://x.org/opds/list")
        assertEquals(listOf("Shelf", "Book"), f.entries.map { it.title })
        assertEquals("https://x.org/shelf", f.entries[0].shelf)
        assertEquals("https://x.org/opds/list?page=2", f.next)
        assertTrue(f.searchIsTemplate)
        assertEquals("https://x.org/opds/b.epub", Opds.best(f.entries[1].downloads)?.href)
        assertNull(Opds.best(listOf(OpdsLink("x", "", "text/html", ""))))
    }
}
