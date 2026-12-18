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

class BookRepository(private val context: Context, private val dao: BookDao) {
    val preparer = BookPreparer(context)

    private val _importing = MutableStateFlow<String?>(null)
    /** Name of the file currently being imported (null when idle). */
    val importing: StateFlow<String?> = _importing

    fun observeAll(): Flow<List<Book>> = dao.observeAll()
    fun observe(id: Long): Flow<Book?> = dao.observe(id)
    suspend fun get(id: Long) = dao.get(id)

    suspend fun importUris(uris: List<Uri>): List<Long> = withContext(Dispatchers.IO) {
        uris.mapNotNull { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            importOne(uri, null, null)
        }.also { _importing.value = null }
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
        n
    }

    private suspend fun importOne(uri: Uri, knownName: String?, knownSize: Long?): Long? {
        dao.getByUri(uri.toString())?.let { return it.id }
        val (name, size) = if (knownName != null) knownName to (knownSize ?: 0) else queryNameSize(uri)
        _importing.value = name
        val head = runCatching { context.contentResolver.openInputStream(uri)?.use { s -> ByteArray(80).also { s.read(it) } } }.getOrNull()
            ?: return null
        val format = BookFormat.sniff(head, BookFormat.fromFileName(name))
        if (format == BookFormat.UNKNOWN) return null
        val id = dao.insert(
            Book(uri = uri.toString(), fileName = name, title = name.substringBeforeLast('.'), format = format.name, sizeBytes = size),
        )
        if (id <= 0) return null
        refreshMetadata(id)
        return id
    }

    /** Reads title / author / cover from the file. Failures leave the defaults. */
    suspend fun refreshMetadata(id: Long) = withContext(Dispatchers.IO) {
        val book = dao.get(id) ?: return@withContext
        val prepared = runCatching { prepare(book) }.getOrNull() ?: return@withContext
        var updated = book
        if (prepared is PreparedBook.Reflow) {
            val b = prepared.book
            if (b.title.isNotBlank() && b.title != "FB2") updated = updated.copy(title = b.title)
            if (b.author.isNotBlank()) updated = updated.copy(author = b.author)
        }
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

    suspend fun saveProgress(id: Long, progress: Float, position: String) = dao.saveProgress(id, progress, position)

    suspend fun update(book: Book) = dao.update(book)

    suspend fun setCover(book: Book, image: Uri) = withContext(Dispatchers.IO) {
        val f = File(context.filesDir, "covers/book_${book.id}_${System.currentTimeMillis()}.jpg")
        f.parentFile?.mkdirs()
        context.contentResolver.openInputStream(image)?.use { input -> f.outputStream().use { input.copyTo(it) } }
        book.coverPath?.let { File(it).delete() }
        dao.update(book.copy(coverPath = f.path))
    }

    suspend fun delete(book: Book) = withContext(Dispatchers.IO) {
        dao.delete(book)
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
