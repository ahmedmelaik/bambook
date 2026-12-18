package com.bambook.app.ui.reader

import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.Build
import androidx.annotation.RequiresApi
import com.bambook.app.formats.PreparedBook
import java.text.Normalizer

/** Text of PDF pages. Android can read it from version 15 on; scanned pages have none. */
object PdfText {
    val available get() = Build.VERSION.SDK_INT >= 35

    /** Opens its own copy of the file, so it also works after the reader was closed. */
    fun of(pdf: PreparedBook.Pdf, page: Int): String = if (Build.VERSION.SDK_INT >= 35) read(pdf, page) else ""

    /** Boxes around the places of [query] on a page, as fractions of the page. */
    fun boxes(pdf: PreparedBook.Pdf, page: Int, query: String): List<RectF> = if (Build.VERSION.SDK_INT >= 35) search(pdf, page, query) else emptyList()

    @RequiresApi(35)
    private fun read(pdf: PreparedBook.Pdf, page: Int): String = PdfRenderer(pdf.file.open()).use { r ->
        // Many Arabic PDFs store joined letter shapes; this turns them back into plain letters.
        r.openPage(page).use { p -> Normalizer.normalize(p.textContents.joinToString("\n") { it.text }, Normalizer.Form.NFKC) }
    }

    @RequiresApi(35)
    private fun search(pdf: PreparedBook.Pdf, page: Int, query: String): List<RectF> = PdfRenderer(pdf.file.open()).use { r ->
        r.openPage(page).use { p ->
            p.searchText(query).flatMap { it.bounds }.map { RectF(it.left / p.width, it.top / p.height, it.right / p.width, it.bottom / p.height) }
        }
    }
}
