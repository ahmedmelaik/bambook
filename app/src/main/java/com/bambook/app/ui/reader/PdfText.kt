package com.bambook.app.ui.reader

import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.contentstream.operator.markedcontent.EndMarkedContentSequence
import com.tom_roush.pdfbox.contentstream.operator.markedcontent.BeginMarkedContentSequenceWithProperties
import com.tom_roush.pdfbox.contentstream.operator.markedcontent.BeginMarkedContentSequence
import com.bambook.app.formats.PdfWord
import com.bambook.app.formats.PdfLines
import com.bambook.app.formats.Glyph
import android.content.Context
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.annotation.RequiresApi
import com.bambook.app.formats.PreparedBook
import com.bambook.app.formats.WordSearch
import com.bambook.app.formats.PdfPlace
import com.bambook.app.formats.WebLinks
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.text.Normalizer

/** A link on a PDF page. [box] is in shares of the page; it leads to a web [address] or to another [page]. */
class PdfLink(val box: RectF, val address: String? = null, val page: Int = -1)

/** Text of PDF pages; scanned pages have none. Android reads it itself from version 15 on, PdfBox does it on older phones. */
object PdfText {
    private var temp: File? = null

    fun load(context: Context) {
        if (Build.VERSION.SDK_INT >= 35 || temp != null) return
        PDFBoxResourceLoader.init(context.applicationContext)
        temp = File(context.cacheDir, "pdf").apply { deleteRecursively(); mkdirs() }
    }

    /** Opens its own copy of the file, so it also works after the reader was closed. */
    fun of(pdf: PreparedBook.Pdf, page: Int): String =
        if (Build.VERSION.SDK_INT >= 35) read(pdf, page) else box(pdf) { doc -> PdfLines.text(Page(doc, page).lines) }.orEmpty()

    /** Boxes around the places of [query] on a page, as fractions of the page. */
    fun boxes(pdf: PreparedBook.Pdf, page: Int, query: String): List<RectF> = if (Build.VERSION.SDK_INT >= 35) search(pdf, page, query) else box(pdf) { doc ->
        val p = Page(doc, page)
        val words = p.lines.flatten()
        WordSearch.find(words.map { it.text }, query).map { words[it] }.map { w ->
            RectF(w.left / p.width, (w.base - w.size * 0.85f) / p.height, w.right / p.width, (w.base + w.size * 0.3f) / p.height)
        }
    }.orEmpty()

    /** Links of a page on phones before Android 15: those of the file, and addresses that are only written out. */
    fun links(pdf: PreparedBook.Pdf, page: Int): List<PdfLink> = box(pdf, MOST_BYTES) { doc ->
        val p = doc.getPage(page)
        val crop = p.cropBox
        fun place(x0: Float, y0: Float, x1: Float, y1: Float) = PdfPlace.shares(x0, y0, x1, y1, crop.lowerLeftX, crop.lowerLeftY, crop.width, crop.height, p.rotation).let { RectF(it[0], it[1], it[2], it[3]) }
        val marked = p.annotations.filterIsInstance<PDAnnotationLink>().mapNotNull { a ->
            runCatching {
                val r = a.rectangle
                val at = place(r.lowerLeftX, r.lowerLeftY, r.upperRightX, r.upperRightY)
                when (val action = a.action) {
                    is PDActionURI -> PdfLink(at, address = action.uri)
                    else -> {
                        val to = when (val d = (action as? PDActionGoTo)?.destination ?: a.destination) {
                            is PDPageDestination -> d
                            is PDNamedDestination -> doc.documentCatalog.findNamedDestinationPage(d)
                            else -> null
                        }?.retrievePageNumber() ?: -1
                        if (to >= 0) PdfLink(at, page = to) else null
                    }
                }
            }.getOrNull()
        }
        val text = Page(doc, page)
        val written = text.lines.flatten().mapNotNull { w ->
            WebLinks.of(w.text)?.let { PdfLink(RectF(w.left / text.width, (w.base - w.size * 0.85f) / text.height, w.right / text.width, (w.base + w.size * 0.3f) / text.height), address = it) }
        }
        marked + written.filter { w -> marked.none { RectF.intersects(it.box, w.box) } }
    }.orEmpty()

    /** Older phones copy the whole file before they can look for links; larger books are left alone. */
    private const val MOST_BYTES = 150_000_000L

    /** The reader was closed: lets go of the open file. Reading aloud opens it again if it needs to. */
    fun close(pdf: PreparedBook.Pdf) { Thread { synchronized(this) { if (open?.first === pdf) shut() } }.start() }

    /** Many Arabic PDFs store joined letter shapes; this turns them back into plain letters. */
    private fun plain(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC)

    // ---- Android 8 to 14
    private var open: Pair<PreparedBook.Pdf, PDDocument>? = null

    private fun shut() { runCatching { open?.second?.close() }; open = null }

    /** The file stays open between pages: opening a large one takes a while. Null when it cannot be read. */
    private fun <T> box(pdf: PreparedBook.Pdf, most: Long = Long.MAX_VALUE, use: (PDDocument) -> T): T? = synchronized(this) {
        try {
            val doc = open?.takeIf { it.first === pdf }?.second ?: run {
                if (most < Long.MAX_VALUE && pdf.file.open().use { it.statSize } > most) return@synchronized null
                shut()
                // In a temporary file, not in memory: books of hundreds of megabytes are common.
                val memory = MemoryUsageSetting.setupTempFileOnly().setTempDir(temp)
                PDDocument.load(ParcelFileDescriptor.AutoCloseInputStream(pdf.file.open()), memory).also { open = pdf to it }
            }
            use(doc)
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            shut()
            null
        }
    }

    /** Collects the signs drawn on one page. */
    private class Page(doc: PDDocument, page: Int) : PDFTextStripper() {
        private val glyphs = ArrayList<Glyph>()

        /** The words that the file itself gives for the signs being drawn (Chrome and Google Docs do this for Arabic). */
        private var said: String? = null
        private var depth = 0
        private val under = ArrayList<Glyph>()

        val width: Float
        val height: Float
        val lines: List<List<PdfWord>>

        init {
            addOperator(BeginMarkedContentSequenceWithProperties())
            addOperator(BeginMarkedContentSequence())
            addOperator(EndMarkedContentSequence())
            startPage = page + 1
            endPage = page + 1
            val p = doc.getPage(page)
            val turned = p.rotation == 90 || p.rotation == 270
            width = (if (turned) p.cropBox.height else p.cropBox.width).coerceAtLeast(1f)
            height = (if (turned) p.cropBox.width else p.cropBox.height).coerceAtLeast(1f)
            getText(doc)
            lines = PdfLines.of(glyphs)
        }

        override fun processTextPosition(t: TextPosition) {
            val g = Glyph(t.unicode.orEmpty(), t.xDirAdj, t.yDirAdj, t.widthDirAdj, t.fontSizeInPt.takeIf { it > 0 } ?: 10f)
            if (said != null) under += g else glyphs += g
        }

        override fun beginMarkedContentSequence(tag: COSName?, properties: COSDictionary?) {
            super.beginMarkedContentSequence(tag, properties)
            if (said != null) { depth++; return }
            said = properties?.getString(COSName.ACTUAL_TEXT)
        }

        override fun endMarkedContentSequence() {
            super.endMarkedContentSequence()
            val words = said ?: return
            if (depth > 0) { depth--; return }
            said = null
            if (under.isNotEmpty()) {
                val left = under.minOf { it.x }
                val size = under.maxOf { it.size }
                // The base line is that of the widest sign; dots drawn on their own have others.
                glyphs += Glyph(words, left, under.maxBy { it.w }.y, under.maxOf { it.x + it.w } - left, size)
            }
            under.clear()
        }
    }

    // ---- Android 15 and later
    @RequiresApi(35)
    private fun read(pdf: PreparedBook.Pdf, page: Int): String = PdfRenderer(pdf.file.open()).use { r ->
        r.openPage(page).use { p -> plain(p.textContents.joinToString("\n") { it.text }) }
    }

    @RequiresApi(35)
    private fun search(pdf: PreparedBook.Pdf, page: Int, query: String): List<RectF> = PdfRenderer(pdf.file.open()).use { r ->
        r.openPage(page).use { p ->
            p.searchText(query).flatMap { it.bounds }.map { RectF(it.left / p.width, it.top / p.height, it.right / p.width, it.bottom / p.height) }
        }
    }
}
