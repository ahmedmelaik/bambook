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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the user said a folder holds. Folders without a choice are guessed: audio files in one folder are one book. */
enum class FolderKind {
    /** Everything inside, subfolders too (CD1, CD2…), is one novel. */
    ONE,

    /** Every file is a novel, and so is every subfolder. */
    MANY,

    /** Like [MANY], with the novels grouped in a series named after the folder. */
    SERIES,
}

/** [files] and [folders] count what is directly inside the folder. */
data class FolderInfo(val name: String, val kind: FolderKind, val files: Int, val folders: Int)

class AudioRepository(private val context: Context, private val dao: AudioDao, private val marks: MarkDao) {
    /** Called after a folder was scanned, so a restored backup can fill the new books. */
    var onAdded: suspend () -> Unit = {}

    /** An entry was replaced by another one, or removed (0). */
    var onReplaced: suspend (Long, Long) -> Unit = { _, _ -> }


    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning

    fun observeBooks(): Flow<List<AudioBook>> = dao.observeBooks()
    fun observeBook(id: Long): Flow<AudioBook?> = dao.observeBook(id)
    fun observeTracks(id: Long): Flow<List<AudioTrack>> = dao.observeTracks(id)
    fun observeRoots() = dao.observeRoots()
    suspend fun getBook(id: Long) = dao.getBook(id)
    suspend fun getTracks(id: Long) = dao.getTracks(id)

    private val prefs = context.getSharedPreferences("audio", Context.MODE_PRIVATE)
    private val scanLock = Mutex()

    /** User picked a folder: remember it and scan it for audiobooks. */
    suspend fun addRoot(treeUri: Uri, kind: FolderKind? = null): List<Long> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        dao.insertRoot(AudioRoot(treeUri.toString()))
        if (kind != null) setFolderKind(SafTree.rootUri(treeUri), kind) else { scan { scanRoot(treeUri) }; emptyList() }
    }

    private fun kindKey(folderUri: Uri) = "kind:" + fileKey(folderUri.toString())
    fun kindOf(folderUri: Uri): FolderKind? = prefs.getString(kindKey(folderUri), null)?.let { k -> FolderKind.entries.firstOrNull { it.name == k } }

    /** Name, counts and the current (or most likely) kind of a folder, for the "what is in it?" dialog. */
    suspend fun folderInfo(folderUri: Uri): FolderInfo = withContext(Dispatchers.IO) {
        val id = DocumentsContract.getDocumentId(folderUri)
        val inside = SafTree.list(context, folderUri, id).filterNot { it.name.startsWith(".") }
        val files = inside.filter { !it.isDir && it.ext in AUDIO_EXT }
        val folders = inside.count { it.isDir }
        val guess = if (files.isNotEmpty() && folders == 0 && files.none { it.ext == "m4b" }) FolderKind.ONE else FolderKind.MANY
        FolderInfo(SafTree.nameOf(context, folderUri), kindOf(folderUri) ?: guess, files.size, folders)
    }

    /** The folder a book came from: the book's own folder, or the one around it when the book is a single file. */
    suspend fun folderOf(book: AudioBook): Uri? = withContext(Dispatchers.IO) {
        val uri = Uri.parse(book.folderUri)
        if (dao.getTracks(book.id).none { it.uri == book.folderUri }) return@withContext uri
        runCatching {
            val parent = DocumentsContract.getDocumentId(uri).substringBeforeLast('/', "")
            parent.takeIf { it.isNotEmpty() }?.let { DocumentsContract.buildDocumentUriUsingTree(uri, it) }
                ?: SafTree.rootUri(uri)
        }.getOrNull()
    }

    /**
     * Change what a folder holds and rebuild its books. Positions move to the matching book. Returns the ids of the
     * entries that no longer exist, so the player can let go of them.
     */
    suspend fun setFolderKind(folderUri: Uri, kind: FolderKind): List<Long> = withContext(Dispatchers.IO) {
        var gone = emptyList<Long>()
        scan {
            val before = dao.allBooks()
            prefs.edit().putString(kindKey(folderUri), kind.name).apply()
            val id = DocumentsContract.getDocumentId(folderUri)
            val name = SafTree.nameOf(context, folderUri)
            val pass = ScanPass(folderUri, forced = id)
            val found = visit(pass, id, folderUri, name, 0)
            // Nothing readable (folder moved, access lost): leave the library as it is.
            if (found.isEmpty()) return@scan

            if (kind == FolderKind.MANY) {
                found.mapNotNull { dao.getBook(it.id) }.filter { it.series == name }.forEach { dao.setSeries(it.id, "", null) }
            }
            val kept = found.map { it.id }.toSet()
            val old = before.filter { it.id !in kept && Uri.parse(it.folderUri).authority == folderUri.authority && fileKey(it.folderUri) in pass.visited }
            val fresh = found.filter { it.isNew }.map { it.id }
            val author = old.firstOrNull { it.author.isNotBlank() }?.author.orEmpty()
            val narrator = old.firstOrNull { it.narrator.isNotBlank() }?.narrator.orEmpty()
            fresh.mapNotNull { dao.getBook(it) }.forEach { dao.updateBook(it.copy(author = it.author.ifBlank { author }, narrator = it.narrator.ifBlank { narrator })) }
            val freshTracks = fresh.associateWith { dao.getTracks(it) }
            val oldIds = old.map { it.id }.toSet()
            for (m in marks.allAudio()) if (m.bookId in oldIds) {
                freshTracks.entries.firstOrNull { it.value.indexOfTime(m.uri, m.atMs) >= 0 }?.let { marks.saveAudio(m.copy(bookId = it.key)) }
            }
            for (b in old.sortedBy { it.lastPlayedAt }) {
                fresh.firstOrNull()?.let { onReplaced(b.id, it) }
                val t = dao.getTracks(b.id).getOrNull(b.currentTrack)
                if (t != null && b.progress > 0f) {
                    val at = t.startMs + b.positionMs
                    for ((newId, tracks) in freshTracks) {
                        val k = tracks.indexOfTime(t.uri, at)
                        if (k >= 0) savePosition(newId, k, at - tracks[k].startMs)
                    }
                }
                delete(b)
            }
            gone = old.map { it.id }
        }
        gone
    }

    private suspend fun scan(block: suspend () -> Unit) = scanLock.withLock {
        _scanning.value = true
        try { block(); onAdded() } finally { _scanning.value = false }
    }

    /** Forget a folder together with its books; the files on the phone are not touched. */
    suspend fun removeRoot(root: AudioRoot) = withContext(Dispatchers.IO) {
        booksOf(root).forEach { delete(it) }
        prefs.edit().remove(kindKey(SafTree.rootUri(Uri.parse(root.treeUri)))).apply()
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
        if (prefs.getBoolean("chapters", false)) return
        rescanAll()
        prefs.edit().putBoolean("chapters", true).apply()
    }

    suspend fun rescanAll() = withContext(Dispatchers.IO) {
        scan { dao.getRoots().forEach { scanRoot(Uri.parse(it.treeUri)) } }
    }

    private suspend fun scanRoot(treeUri: Uri) {
        visit(ScanPass(treeUri), SafTree.rootDocId(treeUri), SafTree.rootUri(treeUri), SafTree.displayName(context, treeUri), 0)
    }

    private class Found(val id: Long, val isNew: Boolean)

    /** One walk over a folder. [forced] is the folder whose kind was just chosen; [visited] holds every document id seen. */
    private class ScanPass(val treeUri: Uri, val forced: String? = null) { val visited = HashSet<String>() }

    private fun listAudio(pass: ScanPass, docId: String): List<SafEntry> {
        pass.visited += docId
        return SafTree.list(context, pass.treeUri, docId).filterNot { it.name.startsWith(".") }
            .sortedWith { a, b -> ComicExtractor.naturalCompare(a.name, b.name) }.onEach { pass.visited += it.docId }
    }

    private suspend fun visit(pass: ScanPass, docId: String, folderUri: Uri, name: String, depth: Int): List<Found> {
        val kind = kindOf(folderUri)
        if (kind == FolderKind.ONE) {
            val all = ArrayList<SafEntry>()
            fun collect(id: String, level: Int) {
                val inside = listAudio(pass, id)
                all += inside.filter { !it.isDir }
                if (level < 4) inside.filter { it.isDir }.forEach { collect(it.docId, level + 1) }
            }
            collect(docId, depth)
            val audio = all.filter { it.ext in AUDIO_EXT }
            return if (audio.isEmpty()) emptyList() else listOfNotNull(upsert(folderUri, name, audio, all.filter { it.ext in IMAGE_EXT }))
        }

        val inside = listAudio(pass, docId)
        val audio = inside.filter { !it.isDir && it.ext in AUDIO_EXT }
        val images = inside.filter { !it.isDir && it.ext in IMAGE_EXT }
        if (kind == null) {
            val m4b = audio.filter { it.ext == "m4b" }
            val rest = audio - m4b.toSet()
            val out = ArrayList<Found?>()
            if (m4b.size > 1 || (m4b.isNotEmpty() && rest.isNotEmpty())) {
                // An M4B file is a whole book, so several of them in one folder are separate books.
                for (a in m4b) out += upsert(a.uri, a.name.substringBeforeLast('.'), listOf(a), emptyList())
                if (rest.isNotEmpty()) out += upsert(folderUri, name, rest, images)
            } else if (audio.isNotEmpty()) {
                out += upsert(folderUri, name, audio, images)
            }
            if (depth < 4) inside.filter { it.isDir }.forEach { out += visit(pass, it.docId, it.uri, it.name, depth + 1) }
            return out.filterNotNull()
        }

        // MANY or SERIES: each file and each subfolder stands for a novel of its own.
        val entries = inside.filter { it.isDir || it.ext in AUDIO_EXT }.map { e ->
            val base = e.name.substringBeforeLast('.')
            e.name to when {
                !e.isDir -> listOfNotNull(upsert(e.uri, base, listOf(e), images.filter { it.name.substringBeforeLast('.') == base }, split = true, spare = images))
                depth < 4 -> visit(pass, e.docId, e.uri, e.name, depth + 1)
                else -> emptyList()
            }
        }.filter { it.second.isNotEmpty() }
        val found = entries.flatMap { it.second }
        if (kind == FolderKind.SERIES) {
            // Numbers come from the file names when every name has its own, else from the order of the names.
            val named = entries.map { BookRepository.NUMBER.find(BookRepository.ascii(it.first))?.value?.toFloatOrNull() }
            val useNames = found.size == entries.size && named.all { it != null } && named.distinct().size == named.size
            found.forEachIndexed { i, f ->
                // Later rescans only place new books, so numbers edited by hand stay.
                if (f.isNew || pass.forced == docId) dao.setSeries(f.id, name, if (useNames) named[i] else (i + 1).toFloat())
            }
        }
        return found
    }

    /** Add or refresh one book. [split] books are single files named after the file; [spare] images are used when nothing better exists. */
    private suspend fun upsert(
        folderUri: Uri, name: String, audio: List<SafEntry>, images: List<SafEntry>, split: Boolean = false, spare: List<SafEntry> = emptyList(),
    ): Found? {
        val existing = dao.getByFolder(folderUri.toString()) ?: sameFolder(folderUri)?.also {
            // The same folder reached through another picked folder: keep the working entry, or move it to the new permission.
            if (!lostAccess(listOf(it))) return Found(it.id, false)
        }
        val oldTracks = existing?.let { dao.getTracks(it.id) }.orEmpty()
        val chapters = audio.map { readChapters(it) }
        val unchanged = oldTracks.map { it.uri }.distinct() == audio.map { it.uri.toString() }
        if (existing != null && unchanged && (oldTracks.size > audio.size || chapters.all { it.isEmpty() })) return Found(existing.id, false)

        val mmr = MediaMetadataRetriever()
        var album: String? = null
        var tagTitle: String? = null
        var artist: String? = null
        var art: ByteArray? = null
        val durations = audio.mapIndexed { i, a ->
            runCatching {
                mmr.setDataSource(context, a.uri)
                if (i == 0) {
                    album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }
                    tagTitle = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
                    artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                        ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    art = mmr.embeddedPicture
                }
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            }.getOrDefault(0L)
        }
        runCatching { mmr.release() }

        // In an M4B the title tag is the book's name; in other files it is usually just a chapter.
        val m4bTitle = tagTitle?.takeIf { audio[0].ext == "m4b" }
        val bookId = existing?.id ?: dao.insertBook(
            AudioBook(
                folderUri = folderUri.toString(),
                title = (if (audio.size > 1) null else if (split) m4bTitle else album ?: m4bTitle) ?: name,
                author = artist.orEmpty(),
            ),
        )
        val book = dao.getBook(bookId) ?: return null

        var coverPath = book.coverPath
        if (coverPath == null) {
            val coverFile = File(context.filesDir, "covers/audio_$bookId.jpg")
            coverFile.parentFile?.mkdirs()
            fun best(list: List<SafEntry>) = list.firstOrNull { it.name.substringBeforeLast('.').lowercase() in COVER_NAMES } ?: list.firstOrNull()
            fun copy(img: SafEntry) = runCatching {
                context.contentResolver.openInputStream(img.uri)!!.use { i -> coverFile.outputStream().use { i.copyTo(it) } }
            }.isSuccess
            val ok = best(images)?.let { copy(it) } ?: art?.let { runCatching { coverFile.writeBytes(it) }.isSuccess } ?: best(spare)?.let { copy(it) } ?: false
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
            val k = tracks.indexOfTime(old.uri, at)
            if (k >= 0) { track = k; pos = at - tracks[k].startMs }
        }
        dao.deleteTracks(bookId)
        dao.insertTracks(tracks)
        dao.updateBook(
            book.copy(folderUri = folderUri.toString(), coverPath = coverPath, totalDurationMs = tracks.sumOf { it.durationMs }, currentTrack = track, positionMs = pos),
        )
        return Found(bookId, existing == null)
    }

    /** Index of the chapter that covers the moment [at] of the file [uri], or -1. */
    fun List<AudioTrack>.indexOfTime(uri: String, at: Long): Int {
        val key = fileKey(uri)
        return indexOfFirst { fileKey(it.uri) == key && at >= it.startMs && (it.endMs == 0L || at < it.endMs) }
    }

    /** Document id of a file or folder: stays the same whichever parent folder was picked. */
    fun fileKey(uri: String): String = runCatching { DocumentsContract.getDocumentId(Uri.parse(uri)) }.getOrDefault(uri)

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

    // ---- saved moments
    fun observeMarks(bookId: Long) = marks.observeAudio(bookId)
    suspend fun addMark(bookId: Long, track: Int, posMs: Long, note: String) {
        val t = dao.getTracks(bookId).getOrNull(track) ?: return
        marks.saveAudio(AudioMark(bookId = bookId, uri = t.uri, atMs = t.startMs + posMs, label = t.title, note = note.trim()))
    }
    suspend fun updateMark(m: AudioMark) = marks.saveAudio(m)
    suspend fun deleteMark(m: AudioMark) = marks.deleteAudio(m)

    /** Chapter and time inside it for a saved moment, or null when its file is gone. */
    fun placeOf(m: AudioMark, tracks: List<AudioTrack>): Pair<Int, Long>? {
        val k = tracks.indexOfTime(m.uri, m.atMs)
        return if (k < 0) null else k to m.atMs - tracks[k].startMs
    }

    suspend fun saveBoost(id: Long, db: Int) {
        dao.getBook(id)?.let { dao.updateBook(it.copy(boostDb = db)) }
    }

    /** Remember the chosen playback speed for this book. */
    suspend fun saveSpeed(id: Long, speed: Float) {
        dao.getBook(id)?.let { dao.updateBook(it.copy(playbackSpeed = speed)) }
    }

    /** Put online details into empty fields only; a series that is already set is never touched. */
    suspend fun fillMeta(id: Long, hit: CoverHit) = withContext(Dispatchers.IO) {
        val b = dao.getBook(id) ?: return@withContext
        val noSeries = b.series.isBlank() && hit.series.isNotBlank()
        dao.updateBook(
            b.copy(
                author = b.author.ifBlank { hit.author }, description = b.description.ifBlank { hit.description }, genre = b.genre.ifBlank { hit.genre }, year = b.year.ifBlank { hit.year },
                series = if (noSeries) hit.series else b.series, seriesIndex = if (noSeries) hit.seriesIndex else b.seriesIndex,
            ),
        )
    }

    /** Writes the same details into several books; fields that are not in [values] stay as they are. */
    suspend fun setShared(ids: Collection<Long>, values: Map<SharedField, String>) = withContext(Dispatchers.IO) {
        ids.forEach { id ->
            val b = dao.getBook(id) ?: return@forEach
            dao.updateBook(
                b.copy(
                    author = values[SharedField.AUTHOR] ?: b.author, narrator = values[SharedField.NARRATOR] ?: b.narrator,
                    genre = values[SharedField.GENRE] ?: b.genre, year = values[SharedField.YEAR] ?: b.year,
                ),
            )
        }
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
        marks.deleteAudioOf(book.id)
        onReplaced(book.id, 0)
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
