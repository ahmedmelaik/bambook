package com.bambook.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.bambook.app.formats.BookFormat
import com.bambook.app.formats.BookPreparer
import com.bambook.app.formats.PreparedBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

class BookRepository(private val context: Context, private val dao: BookDao, private val marks: BookmarkDao, private val notes: MarkDao) {
    /** Called after new books came in, so a restored backup can fill them. */
    var onAdded: suspend () -> Unit = {}

    internal companion object {
        /**
         * Writes [input] into [dir] as [name]. The same file again gives the copy we have; another file with that name
         * gets a number, so it never takes the place of an earlier book.
         */
        fun keepCopy(input: InputStream, dir: File, name: String): File {
            dir.mkdirs()
            val fresh = File.createTempFile("new", ".part", dir)
            try {
                fresh.outputStream().use { input.copyTo(it) }
                val clean = name.replace('/', '_')
                val stem = clean.substringBeforeLast('.')
                val ext = clean.substring(stem.length)
                var n = 1
                var f = File(dir, clean)
                while (f.exists() && !sameBytes(f, fresh)) f = File(dir, "$stem (${++n})$ext")
                if (!f.exists()) check(fresh.renameTo(f))
                return f
            } finally {
                fresh.delete()
            }
        }

        private fun sameBytes(a: File, b: File): Boolean {
            if (a.length() != b.length()) return false
            a.inputStream().buffered().use { x ->
                b.inputStream().buffered().use { y ->
                    while (true) {
                        val c = x.read()
                        if (c != y.read()) return false
                        if (c < 0) return true
                    }
                }
            }
        }

        const val GUEST_MS = 30 * 24 * 3_600_000L
        val NUMBER = Regex("\\d+(\\.\\d+)?")
        /** Arabic-Indic digits → ASCII so "٦٣" sorts as 63. */
        fun ascii(s: String) = buildString {
            s.forEach { c ->
                append(
                    when (c) {
                        in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
                        in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
                        else -> c
                    },
                )
            }
        }
    }
    val preparer = BookPreparer(context)

    private val _importing = MutableStateFlow<String?>(null)
    /** Name of the file currently being imported (null when idle). */
    val importing: StateFlow<String?> = _importing

    fun observeAll(): Flow<List<Book>> = dao.observeAll()
    fun observe(id: Long): Flow<Book?> = dao.observe(id)
    suspend fun get(id: Long) = dao.get(id)

    suspend fun importUris(uris: List<Uri>): List<Long> = withContext(Dispatchers.IO) {
        uris.mapNotNull { bring(it, guest = false) }.also { _importing.value = null; onAdded() }
    }

    /** A file another app handed over, to be read without adding it to the library. A book that is already there opens as it is. */
    suspend fun openGuest(uri: Uri): Long? = withContext(Dispatchers.IO) {
        val (name, size) = queryNameSize(uri)
        val twin = if (size <= 0) null else dao.twins(name, size).firstOrNull { b ->
            runCatching { context.contentResolver.openInputStream(Uri.parse(b.uri))!!.close() }.isSuccess
        }
        try { twin?.id ?: bring(uri, guest = true) } finally { _importing.value = null }
    }

    /** "Add to my library" for a file that was only opened. Its place, bookmarks and notes stay. */
    suspend fun keep(id: Long) = withContext(Dispatchers.IO) { dao.keep(id); onAdded() }

    /** Files that were only opened, and not for a month, take no more room. */
    suspend fun dropOldGuests() = withContext(Dispatchers.IO) { dao.guestsBefore(System.currentTimeMillis() - GUEST_MS).forEach { delete(it) } }

    private suspend fun bring(uri: Uri, guest: Boolean): Long? {
        val persisted = runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            true
        }.getOrDefault(false) || uri.scheme == "file"
        return if (persisted) importOne(uri, null, null, guest)
        else {
            // Opened from a file manager or shared: access is temporary, so keep our own copy.
            val (name, size) = queryNameSize(uri)
            val local = runCatching {
                context.contentResolver.openInputStream(uri)!!.use { keepCopy(it, File(context.filesDir, "imported"), name) }
            }.getOrNull()
            if (local != null) importOne(Uri.fromFile(local), local.name, local.length(), guest) else importOne(uri, name, size, guest)
        }
    }

    /** Import every supported book inside a folder the user picked. */
    suspend fun importFolder(treeUri: Uri): Int = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val found = mutableListOf<SafEntry>()
        SafTree.walk(context, treeUri) { e ->
            if (e.ext in BookFormat.supportedExtensions && e.ext !in setOf("zip", "rar", "7z", "tar", "pdb", "text", "md", "htm", "html", "xhtml")) found += e
        }
        var n = 0
        for (e in found) if (importOne(e.uri, e.name, e.size) != null) n++
        _importing.value = null
        onAdded()
        n
    }

    private suspend fun importOne(uri: Uri, knownName: String?, knownSize: Long?, guest: Boolean = false): Long? {
        dao.getByUri(uri.toString())?.let { if (it.guest && !guest) dao.keep(it.id); return it.id }
        val (name, size) = if (knownName != null) knownName to (knownSize ?: 0) else queryNameSize(uri)
        _importing.value = name
        val head = runCatching { context.contentResolver.openInputStream(uri)?.use { s -> ByteArray(80).also { s.read(it) } } }.getOrNull()
            ?: return null
        val format = BookFormat.sniff(head, BookFormat.fromFileName(name))
        if (format == BookFormat.UNKNOWN) return null
        val id = dao.insert(
            Book(uri = uri.toString(), fileName = name, title = name.substringBeforeLast('.'), format = format.name, sizeBytes = size, guest = guest),
        )
        if (id <= 0) return null
        refreshMetadata(id)
        if (format == BookFormat.EPUB) ReadAloud.check(context, id, uri)
        return id
    }

    /** Reads title / author / cover from the file. Failures leave the defaults. */
    suspend fun refreshMetadata(id: Long, seriesOnly: Boolean = false) = withContext(Dispatchers.IO) {
        val book = dao.get(id) ?: return@withContext
        val prepared = runCatching { prepare(book) }.getOrNull() ?: return@withContext
        var updated = book
        if (prepared is PreparedBook.Reflow) {
            val b = prepared.book
            if (!seriesOnly) {
                if (b.title.isNotBlank() && b.title != "FB2") updated = updated.copy(title = b.title)
                if (b.author.isNotBlank()) updated = updated.copy(author = b.author)
            }
            if (book.series.isBlank() && b.series.isNotBlank()) updated = updated.copy(series = b.series, seriesIndex = b.seriesIndex)
        }
        if (seriesOnly) { if (updated != book) dao.update(updated); return@withContext }
        val coverFile = File(context.filesDir, "covers/book_$id.jpg")
        if (book.coverPath == null && preparer.renderCover(prepared, coverFile)) {
            updated = updated.copy(coverPath = coverFile.path)
        }
        if (updated != book) dao.update(updated)
        // PDF and comics don't need the work folder until opened.
        if (prepared is PreparedBook.Comic) preparer.clear(id)
    }

    suspend fun prepare(book: Book): PreparedBook = withContext(Dispatchers.IO) {
        preparer.prepare(book.id, Uri.parse(book.uri), BookFormat.valueOf(book.format), book.fileName)
    }

    /** One-time pass that reads series info from books imported before series existed. */
    suspend fun detectSeries() = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("cacheCleaned3", false)) {
            // v0.2 unpacked every EPUB while looking for series; free that space once.
            File(context.cacheDir, "books").deleteRecursively()
            prefs.edit().putBoolean("cacheCleaned3", true).apply()
        }
        if (!prefs.getBoolean("narrationScanned", false)) {
            // v0.21: find EPUB 3 books with their own narration that were added before the badge.
            dao.getAll().filter { it.format == "EPUB" }.forEach { ReadAloud.check(context, it.id, Uri.parse(it.uri)) }
            prefs.edit().putBoolean("narrationScanned", true).apply()
        }
        if (prefs.getBoolean("seriesScanned2", false)) return@withContext
        // Light pass: only reads the small OPF file inside each EPUB (no extraction).
        dao.getAll().filter { it.series.isBlank() && it.format == "EPUB" }.forEach { b ->
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(b.uri))?.use { com.bambook.app.formats.epub.EpubParser.readSeries(it) }
            }.getOrNull()?.let { (name, idx) -> dao.setSeries(b.id, name, idx) }
        }
        prefs.edit().putBoolean("seriesScanned2", true).apply()
    }

    suspend fun setSeries(ids: Collection<Long>, series: String, autoNumber: Boolean) = withContext(Dispatchers.IO) {
        val books = ids.mapNotNull { dao.get(it) }
        if (!autoNumber) { books.forEach { dao.setSeries(it.id, series.trim(), it.seriesIndex) }; return@withContext }
        // Number by the first number in the title / file name, else by natural name order.
        val numbered = books.map { it to (NUMBER.find(ascii(it.title))?.value?.toFloatOrNull() ?: NUMBER.find(ascii(it.fileName))?.value?.toFloatOrNull()) }
        if (numbered.all { it.second != null }) numbered.forEach { (b, n) -> dao.setSeries(b.id, series.trim(), n) }
        else books.sortedWith { a, b -> com.bambook.app.formats.ComicExtractor.naturalCompare(a.fileName, b.fileName) }
            .forEachIndexed { i, b -> dao.setSeries(b.id, series.trim(), (i + 1).toFloat()) }
    }

    suspend fun saveProgress(id: Long, progress: Float, position: String) = dao.saveProgress(id, progress, position)

    /** Place of the voice: [part] of one chapter (or page). */
    suspend fun saveSpoken(id: Long, chapter: Int, chapters: Int, part: Float) {
        val b = dao.get(id) ?: return
        if (b.format == BookFormat.PDF.name) saveProgress(id, if (chapters <= 1) 1f else chapter.toFloat() / (chapters - 1), chapter.toString())
        else saveProgress(id, ((chapter + part) / chapters).coerceIn(0f, 1f), "$chapter:$part")
    }

    // ---- the same book as an audiobook
    fun observeLinked(audioId: Long) = dao.observeLinked(audioId)
    suspend fun setAudio(id: Long, audioId: Long) {
        if (audioId > 0) dao.relink(audioId, 0)
        dao.setAudio(id, audioId)
    }
    suspend fun relink(old: Long, new: Long) = dao.relink(old, new)

    /** Chapters of a book ready to be matched with the chapters of [tracks]. */
    suspend fun linkTo(book: Book, tracks: List<AudioTrack>): BookLink = withContext(Dispatchers.IO) {
        val sound = tracks.map { it.title to it.durationMs }
        when (val p = prepare(book)) {
            is PreparedBook.Reflow -> BookLink(p.book.toc.filter { it.depth == 0 || BookLink.number(it.title) != null }.map { it.title to it.chapterIndex }, p.book.chapters.map { it.file.length() }, sound)
            is PreparedBook.Pdf -> BookLink(emptyList(), List(android.graphics.pdf.PdfRenderer(p.file.open()).use { it.pageCount }) { 1L }, sound)
            is PreparedBook.Comic -> BookLink(emptyList(), p.pages.map { 1L }, sound)
        }
    }

    // ---- highlights and notes
    fun observeHighlights(bookId: Long) = notes.observeHighlights(bookId)
    fun observeAllHighlights() = notes.observeAllHighlights()
    suspend fun saveHighlight(h: Highlight): Long = notes.saveHighlight(h)
    suspend fun deleteHighlight(h: Highlight) = notes.deleteHighlight(h)

    suspend fun update(book: Book) = dao.update(book)

    fun observeBookmarks(bookId: Long) = marks.observe(bookId)
    suspend fun addBookmark(b: Bookmark) = marks.insert(b)
    suspend fun deleteBookmark(b: Bookmark) = marks.delete(b)

    /** Put online details into empty fields only; a series that is already set is never touched. */
    suspend fun fillMeta(id: Long, hit: CoverHit) = withContext(Dispatchers.IO) {
        val b = dao.get(id) ?: return@withContext
        val noSeries = b.series.isBlank() && hit.series.isNotBlank()
        dao.update(
            b.copy(
                author = b.author.ifBlank { hit.author }, description = b.description.ifBlank { hit.description }, genre = b.genre.ifBlank { hit.genre }, year = b.year.ifBlank { hit.year },
                series = if (noSeries) hit.series else b.series, seriesIndex = if (noSeries) hit.seriesIndex else b.seriesIndex,
            ),
        )
    }

    /** Writes the same details into several books; fields that are not in [values] stay as they are. */
    suspend fun setShared(ids: Collection<Long>, values: Map<SharedField, String>) = withContext(Dispatchers.IO) {
        ids.forEach { id ->
            val b = dao.get(id) ?: return@forEach
            dao.update(
                b.copy(author = values[SharedField.AUTHOR] ?: b.author, genre = values[SharedField.GENRE] ?: b.genre, year = values[SharedField.YEAR] ?: b.year),
            )
        }
    }

    suspend fun setCover(book: Book, image: Uri) = withContext(Dispatchers.IO) {
        val f = File(context.filesDir, "covers/book_${book.id}_${System.currentTimeMillis()}.jpg")
        // The old cover goes only once the new one is safe.
        if (!copyPicture(context, image, f)) return@withContext
        book.coverPath?.let { File(it).delete() }
        dao.update(book.copy(coverPath = f.path))
    }

    suspend fun delete(book: Book) = withContext(Dispatchers.IO) {
        Uri.parse(book.uri).takeIf { it.scheme == "file" }?.path?.let { p ->
            if (p.startsWith(context.filesDir.path)) File(p).delete()
        }
        dao.delete(book)
        marks.deleteForBook(book.id)
        notes.deleteHighlightsOf(book.id)
        preparer.clear(book.id)
        book.coverPath?.let { File(it).delete() }
        runCatching {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(book.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun queryNameSize(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "book"
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { name = it }
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        }
        return name to size
    }
}
