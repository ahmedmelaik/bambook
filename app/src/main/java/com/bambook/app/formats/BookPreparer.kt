package com.bambook.app.formats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.bambook.app.formats.epub.EpubParser
import com.bambook.app.formats.mobi.MobiParser
import java.io.File
import java.io.FileOutputStream

sealed interface PreparedBook {
    data class Pdf(val file: ParcelFileDescriptorSource) : PreparedBook
    data class Reflow(val book: ReflowBook, val dir: File) : PreparedBook
    data class Comic(val pages: List<File>, val dir: File) : PreparedBook
}

/** Opens a fresh file descriptor each time (PdfRenderer closes the one it is given). */
fun interface ParcelFileDescriptorSource {
    fun open(): ParcelFileDescriptor
}

/**
 * Turns a book file (content URI) into something the readers can display.
 * Reflowable formats are converted once into HTML inside the cache folder.
 */
class BookPreparer(private val context: Context) {

    fun workDir(bookId: Long) = File(context.cacheDir, "books/$bookId")

    fun clear(bookId: Long) { workDir(bookId).deleteRecursively() }

    fun prepare(bookId: Long, uri: Uri, format: BookFormat, fileName: String): PreparedBook {
        val dir = workDir(bookId)
        val ready = File(dir, ".ready")
        return when {
            format == BookFormat.KFX -> throw UnsupportedBookException(KFX_MESSAGE, KFX_MESSAGE_EN)
            format == BookFormat.PDF -> PreparedBook.Pdf(pdfSource(bookId, uri))
            format.isComic -> {
                val pagesDir = File(dir, "pages")
                // Android may clear pages out of the cache on its own: then unpack the file again.
                val kept = if (ready.exists()) ComicExtractor.list(pagesDir) else emptyList()
                val count = if (kept.isEmpty()) null else ready.readText().toIntOrNull() ?: kept.size
                val pages = if (kept.size == count) kept else {
                    dir.deleteRecursively()
                    ComicExtractor.extract(format, { open(uri) }, { localCopy(bookId, uri) }, pagesDir).also {
                        File(dir, "local.bin").delete(); ready.writeText("${it.size}")
                    }
                }
                PreparedBook.Comic(pages, dir)
            }
            else -> {
                val index = File(dir, "book.idx")
                // v0.23: plain text books now find their chapter headings; prepare old ones again.
                val version = File(dir, "v2")
                if (format == BookFormat.TXT && !version.exists()) ready.delete()
                // v0.30: links inside Kindle and FB2 books lead somewhere; prepare old ones again.
                val linked = File(dir, "v3")
                if (format in setOf(BookFormat.MOBI, BookFormat.AZW3, BookFormat.FB2) && !linked.exists()) ready.delete()
                if (ready.exists() && index.exists()) {
                    runCatching { return PreparedBook.Reflow(BookIndex.read(index), dir) }
                }
                dir.deleteRecursively(); dir.mkdirs()
                val book = when (format) {
                    BookFormat.EPUB -> File(dir, "epub").let { EpubParser.parse(it, EpubParser.unzip(open(uri), it)) }
                    BookFormat.MOBI, BookFormat.AZW3 -> {
                        val bytes = open(uri).use { it.readBytes() }
                        if (!MobiParser.isMobi(bytes)) {
                            if (bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte())
                                throw UnsupportedBookException(KFX_MESSAGE, KFX_MESSAGE_EN)
                            throw UnsupportedBookException("الملف ليس بصيغة Kindle معروفة", "Unknown Kindle format")
                        }
                        MobiParser(bytes).extractTo(File(dir, "mobi"))
                    }
                    BookFormat.FB2 -> Fb2Parser.parse(open(uri).use { it.readBytes() }, File(dir, "fb2"))
                    BookFormat.HTML -> TextParser.parseHtml(open(uri).use { it.readBytes() }, fileName.substringBeforeLast('.'), File(dir, "html"))
                    BookFormat.TXT -> TextParser.parseTxt(open(uri).use { it.readBytes() }, fileName.substringBeforeLast('.'), File(dir, "txt"))
                    else -> throw UnsupportedBookException("صيغة غير مدعومة", "Unsupported format")
                }
                BookIndex.write(book, index)
                ready.createNewFile()
                version.createNewFile()
                linked.createNewFile()
                PreparedBook.Reflow(book, dir)
            }
        }
    }

    /** Renders a cover thumbnail into [out]. Returns true on success. */
    fun renderCover(prepared: PreparedBook, out: File): Boolean = runCatching {
        val bmp: Bitmap? = when (prepared) {
            is PreparedBook.Pdf -> prepared.file.open().use { pfd ->
                PdfRenderer(pfd).use { r ->
                    r.openPage(0).use { p ->
                        val w = 480; val h = (w * p.height.toFloat() / p.width).toInt().coerceAtLeast(1)
                        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                            it.eraseColor(Color.WHITE)
                            p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                }
            }
            is PreparedBook.Reflow -> prepared.book.cover?.let { decodeScaled(it) }
            is PreparedBook.Comic -> prepared.pages.firstOrNull()?.let { decodeScaled(it) }
        }
        if (bmp == null) return false
        out.parentFile?.mkdirs()
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        true
    }.getOrDefault(false)

    private fun decodeScaled(f: File): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1
        while (o.outWidth / (s * 2) >= 480) s *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    }

    private fun open(uri: Uri) = context.contentResolver.openInputStream(uri)
        ?: throw UnsupportedBookException("تعذر فتح الملف. ربما نُقل أو حُذف.", "Could not open the file. It may have been moved or deleted.")

    private fun localCopy(bookId: Long, uri: Uri): File {
        val f = File(workDir(bookId), "local.bin")
        f.parentFile?.mkdirs()
        open(uri).use { input -> f.outputStream().use { input.copyTo(it) } }
        return f
    }

    private fun pdfSource(bookId: Long, uri: Uri): ParcelFileDescriptorSource {
        // Test that the provider gives a seekable descriptor; otherwise copy locally.
        if (readable { context.contentResolver.openFileDescriptor(uri, "r")!! }) return ParcelFileDescriptorSource { context.contentResolver.openFileDescriptor(uri, "r")!! }
        val local = File(workDir(bookId), "book.pdf")
        val source = ParcelFileDescriptorSource { ParcelFileDescriptor.open(local, ParcelFileDescriptor.MODE_READ_ONLY) }
        if (local.exists() && readable(source)) return source
        local.parentFile?.mkdirs()
        open(uri).use { input -> local.outputStream().use { input.copyTo(it) } }
        if (readable(source)) return source
        local.delete()
        throw UnsupportedBookException("ملف PDF تالف أو غير مكتمل", "This PDF file is damaged or incomplete")
    }

    /** True when Android can show this PDF; one with a password is told apart, since a copy would not help. */
    private fun readable(source: ParcelFileDescriptorSource): Boolean = try {
        source.open().use { fd -> PdfRenderer(fd).use { it.pageCount > 0 } }
    } catch (e: SecurityException) {
        // Also thrown when access to the file itself was lost: then opening it says so.
        if (runCatching { source.open().close() }.isSuccess) throw UnsupportedBookException("ملف PDF محمي بكلمة مرور", "This PDF file is password protected")
        false
    } catch (e: Exception) {
        false
    }

    companion object {
        const val KFX_MESSAGE = "صيغة KFX/KFLX صيغة مغلقة خاصة بأمازون ولا توجد مكتبة مفتوحة تستطيع قراءتها على الهاتف. " +
            "حوّل الكتاب إلى EPUB أو AZW3 باستخدام برنامج Calibre مع إضافة KFX Input ثم افتحه هنا."
        const val KFX_MESSAGE_EN = "KFX/KFLX is Amazon's closed format and no open library can read it on a phone. " +
            "Convert the book to EPUB or AZW3 with Calibre and the KFX Input plugin, then open it here."
    }
}

/** Tiny line based serialisation of [ReflowBook] so we don't re-convert every time. */
internal object BookIndex {
    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")
    private fun unesc(s: String): String {
        val sb = StringBuilder(); var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) { 't' -> sb.append('\t'); 'n' -> sb.append('\n'); else -> sb.append(s[i + 1]) }
                i += 2
            } else { sb.append(c); i++ }
        }
        return sb.toString()
    }

    fun write(b: ReflowBook, f: File) {
        f.parentFile?.mkdirs()
        f.bufferedWriter().use { w ->
            w.write("V\t2\n")
            w.write("M\t${esc(b.title)}\t${esc(b.author)}\t${b.rtl}\t${esc(b.cover?.path ?: "")}\n")
            w.write("S\t${esc(b.series)}\t${b.seriesIndex ?: ""}\n")
            b.chapters.forEach { w.write("C\t${esc(it.file.path)}\t${esc(it.title)}\n") }
            b.toc.forEach { w.write("T\t${it.depth}\t${it.chapterIndex}\t${esc(it.anchor ?: "")}\t${esc(it.title)}\n") }
        }
    }

    fun read(f: File): ReflowBook {
        var title = ""; var author = ""; var rtl = false; var cover: File? = null
        var version = 0; var series = ""; var seriesIndex: Float? = null
        val chapters = mutableListOf<Chapter>(); val toc = mutableListOf<TocEntry>()
        f.forEachLine { line ->
            val p = line.split('\t').map { unesc(it) }
            when (p[0]) {
                "V" -> version = p[1].toIntOrNull() ?: 0
                "S" -> { series = p[1]; seriesIndex = p.getOrNull(2)?.toFloatOrNull() }
                "M" -> { title = p[1]; author = p[2]; rtl = p[3].toBoolean(); cover = p[4].takeIf { it.isNotEmpty() }?.let(::File) }
                "C" -> chapters += Chapter(File(p[1]), p[2])
                "T" -> toc += TocEntry(p[4], p[2].toInt(), p[3].ifEmpty { null }, p[1].toInt())
            }
        }
        require(version == 2 && chapters.isNotEmpty() && chapters.all { it.file.exists() })
        return ReflowBook(title, author, chapters, toc, cover, rtl, series, seriesIndex)
    }
}
