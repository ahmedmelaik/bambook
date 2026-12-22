package com.bambook.app.ui.reader

import android.content.Context
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.annotation.RequiresApi
import com.bambook.app.formats.PreparedBook
import com.bambook.app.formats.WordSearch
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.text.Normalizer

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
        if (Build.VERSION.SDK_INT >= 35) read(pdf, page) else box(pdf) { doc -> plain(PageWords(doc, page).lines()) }.orEmpty()

    /** Boxes around the places of [query] on a page, as fractions of the page. */
    fun boxes(pdf: PreparedBook.Pdf, page: Int, query: String): List<RectF> = if (Build.VERSION.SDK_INT >= 35) search(pdf, page, query) else box(pdf) { doc ->
        val words = PageWords(doc, page)
        words.lines()
        WordSearch.find(words.found.map { plain(it.text) }, query).map { words.found[it].box }
    }.orEmpty()

    /** The reader was closed: lets go of the open file. Reading aloud opens it again if it needs to. */
    fun close(pdf: PreparedBook.Pdf) { Thread { synchronized(this) { if (open?.first === pdf) shut() } }.start() }

    /** Many Arabic PDFs store joined letter shapes; this turns them back into plain letters. */
    private fun plain(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC)

    // ---- Android 8 to 14
    private var open: Pair<PreparedBook.Pdf, PDDocument>? = null

    private fun shut() { runCatching { open?.second?.close() }; open = null }

    /** The file stays open between pages: opening a large one takes a while. Null when it cannot be read. */
    private fun <T> box(pdf: PreparedBook.Pdf, use: (PDDocument) -> T): T? = synchronized(this) {
        try {
            val doc = open?.takeIf { it.first === pdf }?.second ?: run {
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

    /** One page's text, and where each of its words stands. */
    private class PageWords(private val doc: PDDocument, private val page: Int) : PDFTextStripper() {
        class Word(val text: String, val box: RectF)

        val found = ArrayList<Word>()

        init {
            sortByPosition = true
            startPage = page + 1
            endPage = page + 1
        }

        fun lines(): String = getText(doc).trim()

        override fun writeString(text: String, positions: List<TextPosition>) {
            super.writeString(text, positions)
            if (text.isBlank() || positions.isEmpty()) return
            val p = doc.getPage(page)
            val turned = p.rotation == 90 || p.rotation == 270
            val w = if (turned) p.cropBox.height else p.cropBox.width
            val h = if (turned) p.cropBox.width else p.cropBox.height
            if (w <= 0 || h <= 0) return
            val left = positions.minOf { it.xDirAdj }
            val right = positions.maxOf { it.xDirAdj + it.widthDirAdj }
            val bottom = positions.maxOf { it.yDirAdj }
            val height = positions.maxOf { it.heightDir }.let { if (it > 0) it else positions[0].fontSizeInPt * 0.7f }
            found += Word(text, RectF(left / w, (bottom - height * 1.25f) / h, right / w, (bottom + height * 0.35f) / h))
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
