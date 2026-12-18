package com.bambook.app.data

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import com.bambook.app.formats.AudioChapter
import com.bambook.app.formats.Mp4Chapters
import java.io.FileInputStream
import com.bambook.app.formats.ComicExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

class AudioRepository(private val context: Context, private val dao: AudioDao) {

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning

    fun observeBooks(): Flow<List<AudioBook>> = dao.observeBooks()
    fun observeBook(id: Long): Flow<AudioBook?> = dao.observeBook(id)
    fun observeTracks(id: Long): Flow<List<AudioTrack>> = dao.observeTracks(id)
    fun observeRoots() = dao.observeRoots()
    suspend fun getBook(id: Long) = dao.getBook(id)
    suspend fun getTracks(id: Long) = dao.getTracks(id)

    /** User picked a folder: remember it and scan it for audiobooks. */
    suspend fun addRoot(treeUri: Uri): Int = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        dao.insertRoot(AudioRoot(treeUri.toString()))
        scanRoot(treeUri)
    }

    /** Forget a folder together with its books; the files on the phone are not touched. */
    suspend fun removeRoot(root: AudioRoot) = withContext(Dispatchers.IO) {
        booksOf(root).forEach { delete(it) }
        dao.deleteRoot(root)
        runCatching {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(root.treeUri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun booksOf(root: AudioRoot): List<AudioBook> = dao.allBooks().filter { it.folderUri.startsWith(root.treeUri + "/document/") }

    /** True when Android no longer lets us open the folder these books came from (reinstall, restored backup, moved folder). */
    fun lostAccess(books: List<AudioBook>): Boolean {
        val allowed = runCatching { context.contentResolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri.toString() }.toSet() }
            .getOrDefault(emptySet())
        return books.any { "/tree/" in it.folderUri && it.folderUri.substringBefore("/document/") !in allowed }
    }

    /** One quiet rescan after the update that added chapters, so books already in the library get them too. */
    suspend fun addChaptersOnce() {
        val prefs = context.getSharedPreferences("audio", Context.MODE_PRIVATE)
        if (prefs.getBoolean("chapters", false)) return
        rescanAll()
        prefs.edit().putBoolean("chapters", true).apply()
    }

    suspend fun rescanAll(): Int = withContext(Dispatchers.IO) {
        dao.getRoots().sumOf { scanRoot(Uri.parse(it.treeUri)) }
    }

    private suspend fun scanRoot(treeUri: Uri): Int {
        _scanning.value = true
        try {
            var count = 0
            suspend fun visit(docId: String, folderUri: Uri, folderName: String, depth: Int) {
                val children = SafTree.list(context, treeUri, docId).filterNot { it.name.startsWith(".") }
                val audio = children.filter { !it.isDir && it.ext in AUDIO_EXT }
                    .sortedWith { a, b -> ComicExtractor.naturalCompare(a.name, b.name) }
                val images = children.filter { !it.isDir && it.ext in IMAGE_EXT }
                val m4b = audio.filter { it.ext == "m4b" }
                val rest = audio - m4b.toSet()
                if (m4b.size > 1 || (m4b.isNotEmpty() && rest.isNotEmpty())) {
                    // An M4B file is a whole book, so several of them in one folder are separate books.
                    for (a in m4b) { upsert(a.uri, a.name.substringBeforeLast('.'), listOf(a), emptyList()); count++ }
                    if (rest.isNotEmpty()) { upsert(folderUri, folderName, rest, images); count++ }
                } else if (audio.isNotEmpty()) {
                    upsert(folderUri, folderName, audio, images); count++
                }
                if (depth < 4) children.filter { it.isDir }.forEach { visit(it.docId, it.uri, it.name, depth + 1) }
            }
            val rootId = SafTree.rootDocId(treeUri)
            visit(rootId, SafTree.rootUri(treeUri), SafTree.displayName(context, treeUri), 0)
            return count
        } finally {
            _scanning.value = false
        }
    }

    private suspend fun upsert(folderUri: Uri, name: String, audio: List<SafEntry>, images: List<SafEntry>) {
        val existing = dao.getByFolder(folderUri.toString()) ?: sameFolder(folderUri)?.also {
            // The same folder reached through another picked folder: keep the working entry, or move it to the new permission.
            if (!lostAccess(listOf(it))) return
        }
        val oldTracks = existing?.let { dao.getTracks(it.id) }.orEmpty()
        val chapters = audio.map { readChapters(it) }
        val unchanged = oldTracks.map { it.uri }.distinct() == audio.map { it.uri.toString() }
        if (existing != null && unchanged && (oldTracks.size > audio.size || chapters.all { it.isEmpty() })) return

        val mmr = MediaMetadataRetriever()
        var album: String? = null
        var artist: String? = null
        var art: ByteArray? = null
        val durations = audio.mapIndexed { i, a ->
            runCatching {
                mmr.setDataSource(context, a.uri)
                if (i == 0) {
                    album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }
                        // In an M4B the title tag is the book's name; in other files it is usually just a chapter.
                        ?: if (a.ext == "m4b") mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE) else null
                    artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                        ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    art = mmr.embeddedPicture
                }
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            }.getOrDefault(0L)
        }
        runCatching { mmr.release() }

        val bookId = existing?.id ?: dao.insertBook(
            AudioBook(
                folderUri = folderUri.toString(),
                title = album?.takeIf { audio.size == 1 && it.isNotBlank() } ?: name,
                author = artist.orEmpty(),
            ),
        )
        val book = dao.getBook(bookId) ?: return

        var coverPath = book.coverPath
        if (coverPath == null) {
            val coverFile = File(context.filesDir, "covers/audio_$bookId.jpg")
            coverFile.parentFile?.mkdirs()
            val img = images.firstOrNull { it.name.substringBeforeLast('.').lowercase() in COVER_NAMES } ?: images.firstOrNull()
            val ok = when {
                img != null -> runCatching {
                    context.contentResolver.openInputStream(img.uri)!!.use { i -> coverFile.outputStream().use { i.copyTo(it) } }
                }.isSuccess
                art != null -> runCatching { coverFile.writeBytes(art!!) }.isSuccess
                else -> false
            }
            if (ok) coverPath = coverFile.path
        }

        val tracks = audio.flatMapIndexed { i, a ->
            chapters[i].map { AudioTrack(bookId = bookId, uri = a.uri.toString(), title = it.title, trackIndex = 0, durationMs = it.durationMs, startMs = it.startMs, endMs = it.endMs) }
                .ifEmpty { listOf(AudioTrack(bookId = bookId, uri = a.uri.toString(), title = a.name.substringBeforeLast('.'), trackIndex = 0, durationMs = durations[i])) }
        }.mapIndexed { i, t -> t.copy(trackIndex = i) }

        // Keep the listening position when a file is split into chapters or the folder got new files.
        var track = book.currentTrack.coerceIn(0, tracks.size - 1)
        var pos = book.positionMs
        oldTracks.getOrNull(book.currentTrack)?.let { old ->
            val at = old.startMs + pos
            val name = fileKey(old.uri)
            val k = tracks.indexOfFirst { fileKey(it.uri) == name && at >= it.startMs && (it.endMs == 0L || at < it.endMs) }
            if (k >= 0) { track = k; pos = at - tracks[k].startMs }
        }
        dao.deleteTracks(bookId)
        dao.insertTracks(tracks)
        dao.updateBook(
            book.copy(folderUri = folderUri.toString(), coverPath = coverPath, totalDurationMs = tracks.sumOf { it.durationMs }, currentTrack = track, positionMs = pos),
        )
    }

    /** Document id of a file or folder: stays the same whichever parent folder was picked. */
    private fun fileKey(uri: String): String = runCatching { DocumentsContract.getDocumentId(Uri.parse(uri)) }.getOrDefault(uri)

    private suspend fun sameFolder(uri: Uri): AudioBook? {
        val key = fileKey(uri.toString())
        return dao.allBooks().firstOrNull { Uri.parse(it.folderUri).authority == uri.authority && fileKey(it.folderUri) == key }
    }

    private fun readChapters(a: SafEntry): List<AudioChapter> {
        if (a.ext !in CHAPTER_EXT) return emptyList()
        return runCatching {
            context.contentResolver.openFileDescriptor(a.uri, "r")!!.use { fd -> FileInputStream(fd.fileDescriptor).use { Mp4Chapters.read(it.channel) } }
        }.getOrDefault(emptyList())
    }

    suspend fun updateBook(book: AudioBook) = dao.updateBook(book)

    /** Put audiobooks in a series (blank name removes them). Numbers come from the title, else from the natural title order. */
    suspend fun setSeries(ids: Collection<Long>, series: String, autoNumber: Boolean) = withContext(Dispatchers.IO) {
        val name = series.trim()
        val books = ids.mapNotNull { dao.getBook(it) }
        if (!autoNumber) {
            books.forEach { dao.setSeries(it.id, name, if (name.isEmpty()) null else it.seriesIndex) }
            return@withContext
        }
        val numbered = books.map { it to BookRepository.NUMBER.find(BookRepository.ascii(it.title))?.value?.toFloatOrNull() }
        if (numbered.all { it.second != null } && numbered.map { it.second }.distinct().size == numbered.size) {
            numbered.forEach { (b, n) -> dao.setSeries(b.id, name, n) }
        } else {
            books.sortedWith { a, b -> ComicExtractor.naturalCompare(a.title, b.title) }
                .forEachIndexed { i, b -> dao.setSeries(b.id, name, (i + 1).toFloat()) }
        }
    }

    suspend fun savePosition(id: Long, track: Int, posMs: Long) {
        val tracks = dao.getTracks(id)
        val total = tracks.sumOf { it.durationMs }
        val done = tracks.take(track).sumOf { it.durationMs } + posMs
        dao.savePosition(id, track, posMs, if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f)
    }

    /** Remember the chosen playback speed for this book. */
    suspend fun saveSpeed(id: Long, speed: Float) {
        dao.getBook(id)?.let { dao.updateBook(it.copy(playbackSpeed = speed)) }
    }

    suspend fun setCover(book: AudioBook, image: Uri) = withContext(Dispatchers.IO) {
        val f = File(context.filesDir, "covers/audio_${book.id}_${System.currentTimeMillis()}.jpg")
        f.parentFile?.mkdirs()
        context.contentResolver.openInputStream(image)?.use { input -> f.outputStream().use { input.copyTo(it) } }
        book.coverPath?.let { File(it).delete() }
        dao.updateBook(book.copy(coverPath = f.path))
    }

    suspend fun delete(book: AudioBook) = withContext(Dispatchers.IO) {
        dao.deleteTracks(book.id)
        dao.deleteBook(book)
        book.coverPath?.let { File(it).delete() }
    }

    companion object {
        val AUDIO_EXT = setOf("mp3", "m4a", "m4b", "aac", "ogg", "oga", "opus", "flac", "wav", "mka", "amr", "3gp", "mp4", "webm")
        val CHAPTER_EXT = setOf("m4b", "m4a", "mp4")
        val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp")
        val COVER_NAMES = setOf("cover", "folder", "front", "album", "albumart", "artwork", "poster")
    }
}
