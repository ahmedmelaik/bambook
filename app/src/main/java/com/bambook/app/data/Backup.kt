package com.bambook.app.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** [waiting] books are in the backup but not on this phone yet; they are filled as soon as their files are added. */
data class RestoreReport(val restored: Int, val waiting: Int)

/**
 * One zip file with everything the reader did: details, covers, progress, series, bookmarks, highlights, saved moments,
 * reading time, settings and fonts. The book files themselves are not inside.
 */
class Backup(private val context: Context, private val db: AppDatabase, private val audio: AudioRepository, private val settings: AppSettings) {
    private val books = db.bookDao()
    private val audios = db.audioDao()
    private val bookmarks = db.bookmarkDao()
    private val marks = db.markDao()
    private val dir = File(context.filesDir, "restore")
    private val waitingFile = File(dir, "waiting.json")
    private val lock = Mutex()

    private val _waiting = MutableStateFlow(0)
    /** Books of a restored backup whose files are not here yet. */
    val waiting: StateFlow<Int> = _waiting

    suspend fun loadWaiting() = withContext(Dispatchers.IO) { _waiting.value = readWaiting()?.let { count(it) } ?: 0 }

    // ---------------------------------------------------------------- saving

    /** Returns the number of books in the file. */
    suspend fun save(target: Uri): Int = withContext(Dispatchers.IO) {
        val covers = LinkedHashMap<String, File>()
        fun cover(prefix: String, id: Long, path: String?): String {
            val f = path?.let { File(it) }?.takeIf { it.isFile } ?: return ""
            return "${prefix}_$id.jpg".also { covers[it] = f }
        }
        val allAudio = audios.allBooks()
        val audioKeys = allAudio.associate { it.id to audio.fileKey(it.folderUri) }
        val byBook = bookmarks.all().groupBy { it.bookId }
        val lights = marks.allHighlights().groupBy { it.bookId }
        val moments = marks.allAudio().groupBy { it.bookId }
        val allBooks = books.getAll()

        val root = JSONObject().put("app", "bambook").put("version", VERSION).put("savedAt", System.currentTimeMillis())
        root.put(
            "books",
            JSONArray(
                allBooks.map { b ->
                    JSONObject().put("file", b.fileName).put("size", b.sizeBytes).put("uri", b.uri).put("title", b.title).put("author", b.author)
                        .put("description", b.description).put("genre", b.genre).put("year", b.year).put("series", b.series).put("seriesIndex", b.seriesIndex?.toDouble())
                        .put("favorite", b.favorite).put("progress", b.progress.toDouble()).put("position", b.position).put("addedAt", b.addedAt)
                        .put("usedAt", b.lastOpenedAt).put("finishedAt", b.finishedAt).put("cover", cover("book", b.id, b.coverPath)).put("audio", audioKeys[b.audioId].orEmpty())
                        .put("bookmarks", JSONArray(byBook[b.id].orEmpty().map { JSONObject().put("position", it.position).put("label", it.label).put("progress", it.progress.toDouble()).put("at", it.createdAt) }))
                        .put(
                            "highlights",
                            JSONArray(
                                lights[b.id].orEmpty().map {
                                    JSONObject().put("chapter", it.chapter).put("start", it.start).put("end", it.end).put("quote", it.quote).put("color", it.color)
                                        .put("note", it.note).put("label", it.label).put("progress", it.progress.toDouble()).put("at", it.createdAt)
                                },
                            ),
                        )
                },
            ),
        )
        root.put(
            "audio",
            JSONArray(
                allAudio.map { b ->
                    val tracks = audios.getTracks(b.id)
                    JSONObject().put("key", audioKeys[b.id]).put("tracks", tracks.size).put("length", b.totalDurationMs).put("title", b.title).put("author", b.author)
                        .put("narrator", b.narrator).put("description", b.description).put("genre", b.genre).put("year", b.year).put("series", b.series)
                        .put("seriesIndex", b.seriesIndex?.toDouble()).put("progress", b.progress.toDouble()).put("track", b.currentTrack).put("positionMs", b.positionMs)
                        .put("speed", b.playbackSpeed.toDouble()).put("boost", b.boostDb).put("addedAt", b.addedAt).put("usedAt", b.lastPlayedAt).put("finishedAt", b.finishedAt)
                        .put("cover", cover("audio", b.id, b.coverPath))
                        .put(
                            "marks",
                            JSONArray(
                                moments[b.id].orEmpty().mapNotNull { m ->
                                    audio.placeOf(m, tracks)?.let { (t, ms) -> JSONObject().put("track", t).put("ms", ms).put("label", m.label).put("note", m.note).put("at", m.createdAt) }
                                },
                            ),
                        )
                },
            ),
        )
        root.put("time", JSONArray(db.statsDao().all().map { JSONObject().put("day", it.day).put("kind", it.kind).put("ms", it.ms) }))
        root.put("prefs", JSONObject(PREFS.associateWith { (name, keep) -> dump(prefs(name), keep) }.mapKeys { it.key.first }))

        context.contentResolver.openOutputStream(target, "wt")!!.use { out ->
            ZipOutputStream(out.buffered()).use { zip ->
                fun put(name: String, write: () -> Unit) { zip.putNextEntry(ZipEntry(name)); write(); zip.closeEntry() }
                put("backup.json") { zip.write(root.toString().toByteArray()) }
                covers.forEach { (name, f) -> put("covers/$name") { f.inputStream().use { it.copyTo(zip) } } }
                settings.fontsDir.listFiles().orEmpty().filter { it.isFile }.forEach { f -> put("fonts/${f.name}") { f.inputStream().use { it.copyTo(zip) } } }
            }
        }
        prefs("app").edit().putLong("backupAt", System.currentTimeMillis()).apply()
        allBooks.size + allAudio.size
    }

    fun lastSaved(): Long = prefs("app").getLong("backupAt", 0)

    // ---------------------------------------------------------------- restoring

    /** Null when the file is not a Pickbook backup. */
    suspend fun restore(source: Uri): RestoreReport? = withContext(Dispatchers.IO) {
        val fresh = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        try {
            var json: JSONObject? = null
            context.contentResolver.openInputStream(source)?.use { input ->
                ZipInputStream(input.buffered()).use { zip ->
                    while (true) {
                        val e = zip.nextEntry ?: break
                        // Only plain file names are used, so a crafted archive cannot write elsewhere.
                        val name = File(e.name).name
                        when {
                            e.isDirectory || name.isBlank() || name == ".." -> Unit
                            e.name == "backup.json" -> json = JSONObject(zip.readBytes().decodeToString())
                            e.name.startsWith("covers/") -> File(fresh, name).outputStream().use { zip.copyTo(it) }
                            e.name.startsWith("fonts/") -> File(settings.fontsDir, name).outputStream().use { zip.copyTo(it) }
                        }
                    }
                }
            }
            val root = json?.takeIf { it.optString("app") == "bambook" } ?: return@withContext null
            lock.withLock {
                dir.deleteRecursively()
                dir.mkdirs()
                fresh.listFiles().orEmpty().forEach { it.copyTo(File(dir, it.name), overwrite = true) }
                waitingFile.writeText(JSONObject().put("books", root.optJSONArray("books") ?: JSONArray()).put("audio", root.optJSONArray("audio") ?: JSONArray()).put("links", JSONArray()).toString())
            }
            root.optJSONArray("time")?.objects()?.forEach { t ->
                val kind = t.optString("kind")
                db.statsDao().open(t.getLong("day"), kind)
                db.statsDao().atLeast(t.getLong("day"), kind, t.getLong("ms"))
            }
            root.optJSONObject("prefs")?.let { all -> PREFS.forEach { (name, _) -> all.optJSONObject(name)?.let { load(prefs(name), it) } } }
            settings.reload()
            val total = readWaiting()?.let { count(it) } ?: 0
            applyWaiting()
            RestoreReport(total - _waiting.value, _waiting.value)
        } catch (_: java.io.IOException) {
            null
        } catch (_: org.json.JSONException) {
            null
        } finally {
            fresh.deleteRecursively()
        }
    }

    /** Fills every book of the waiting backup whose file is in the library now. */
    suspend fun applyWaiting() = withContext(Dispatchers.IO) {
        lock.withLock {
            val w = readWaiting() ?: return@withLock
            val links = w.getJSONArray("links").objects().toMutableList()

            val mine = books.getAll().toMutableList()
            val leftBooks = w.getJSONArray("books").objects().filter { j ->
                val file = j.optString("file")
                val named = mine.filter { it.fileName == file }
                val b = mine.firstOrNull { it.uri == j.optString("uri") } ?: named.firstOrNull { it.sizeBytes == j.optLong("size") } ?: named.singleOrNull() ?: return@filter true
                mine.remove(b)
                fill(b, j)
                if (j.optString("audio").isNotEmpty()) links += JSONObject().put("book", b.id).put("audio", j.optString("audio"))
                false
            }

            val here = audios.allBooks().toMutableList()
            val keys = here.associate { it.id to audio.fileKey(it.folderUri) }
            val found = HashMap<String, Long>()
            val leftAudio = w.getJSONArray("audio").objects().filter { j ->
                val key = j.optString("key")
                fun last(k: String) = k.substringAfterLast('/').substringAfterLast(':')
                val b = here.firstOrNull { keys[it.id] == key }
                    ?: here.filter { last(keys.getValue(it.id)) == last(key) && audios.getTracks(it.id).size == j.optInt("tracks") }.singleOrNull() ?: return@filter true
                here.remove(b)
                fill(b, j)
                found[key] = b.id
                false
            }
            val known = audios.allBooks().associate { audio.fileKey(it.folderUri) to it.id } + found
            val leftLinks = links.filter { l ->
                val id = known[l.optString("audio")] ?: return@filter true
                books.get(l.getLong("book"))?.let { books.update(it.copy(audioId = id)) }
                false
            }

            _waiting.value = leftBooks.size + leftAudio.size
            if (leftBooks.isEmpty() && leftAudio.isEmpty() && leftLinks.isEmpty()) dir.deleteRecursively()
            else waitingFile.writeText(JSONObject().put("books", JSONArray(leftBooks)).put("audio", JSONArray(leftAudio)).put("links", JSONArray(leftLinks)).toString())
        }
    }

    /** Stop waiting for the missing books. */
    suspend fun forgetWaiting() = withContext(Dispatchers.IO) { lock.withLock { dir.deleteRecursively(); _waiting.value = 0 } }

    private suspend fun fill(b: Book, j: JSONObject) {
        val newer = j.optLong("usedAt") > b.lastOpenedAt
        books.update(
            b.copy(
                title = j.optString("title").ifBlank { b.title }, author = j.optString("author"), description = j.optString("description"), genre = j.optString("genre"), year = j.optString("year"),
                series = j.optString("series"), seriesIndex = j.number("seriesIndex"), favorite = j.optBoolean("favorite"),
                progress = if (newer) j.number("progress") ?: 0f else b.progress, position = if (newer) j.optString("position") else b.position,
                lastOpenedAt = maxOf(b.lastOpenedAt, j.optLong("usedAt")), addedAt = minOf(b.addedAt, j.optLong("addedAt", b.addedAt)),
                finishedAt = j.optLong("finishedAt").takeIf { it > 0 } ?: b.finishedAt, coverPath = takeCover(j, "book", b.id, b.coverPath),
            ),
        )
        val have = bookmarks.all().filter { it.bookId == b.id }.map { it.createdAt }.toSet()
        j.optJSONArray("bookmarks")?.objects()?.filter { it.getLong("at") !in have }?.forEach {
            bookmarks.insert(Bookmark(bookId = b.id, position = it.getString("position"), label = it.optString("label"), progress = it.number("progress") ?: 0f, createdAt = it.getLong("at")))
        }
        val lit = marks.allHighlights().filter { it.bookId == b.id }.map { it.createdAt }.toSet()
        j.optJSONArray("highlights")?.objects()?.filter { it.getLong("at") !in lit }?.forEach {
            marks.saveHighlight(
                Highlight(
                    bookId = b.id, chapter = it.getInt("chapter"), start = it.getInt("start"), end = it.getInt("end"), quote = it.optString("quote"), color = it.optInt("color"),
                    note = it.optString("note"), label = it.optString("label"), progress = it.number("progress") ?: 0f, createdAt = it.getLong("at"),
                ),
            )
        }
    }

    private suspend fun fill(b: AudioBook, j: JSONObject) {
        val tracks = audios.getTracks(b.id)
        val newer = j.optLong("usedAt") > b.lastPlayedAt && j.optInt("track") < tracks.size
        audios.updateBook(
            b.copy(
                title = j.optString("title").ifBlank { b.title }, author = j.optString("author"), narrator = j.optString("narrator"), description = j.optString("description"),
                genre = j.optString("genre"), year = j.optString("year"), series = j.optString("series"), seriesIndex = j.number("seriesIndex"),
                progress = if (newer) j.number("progress") ?: 0f else b.progress, currentTrack = if (newer) j.optInt("track") else b.currentTrack,
                positionMs = if (newer) j.optLong("positionMs") else b.positionMs, playbackSpeed = j.number("speed") ?: b.playbackSpeed, boostDb = j.optInt("boost"),
                lastPlayedAt = maxOf(b.lastPlayedAt, j.optLong("usedAt")), addedAt = minOf(b.addedAt, j.optLong("addedAt", b.addedAt)),
                finishedAt = j.optLong("finishedAt").takeIf { it > 0 } ?: b.finishedAt, coverPath = takeCover(j, "audio", b.id, b.coverPath),
            ),
        )
        val have = marks.allAudio().filter { it.bookId == b.id }.map { it.createdAt }.toSet()
        j.optJSONArray("marks")?.objects()?.filter { it.getLong("at") !in have }?.forEach {
            val t = tracks.getOrNull(it.getInt("track")) ?: return@forEach
            marks.saveAudio(AudioMark(bookId = b.id, uri = t.uri, atMs = t.startMs + it.getLong("ms"), label = it.optString("label"), note = it.optString("note"), createdAt = it.getLong("at")))
        }
    }

    private fun takeCover(j: JSONObject, prefix: String, id: Long, current: String?): String? {
        val f = j.optString("cover").takeIf { it.isNotEmpty() }?.let { File(dir, File(it).name) }?.takeIf { it.isFile } ?: return current
        val out = File(context.filesDir, "covers/${prefix}_${id}_${System.currentTimeMillis()}.jpg")
        out.parentFile?.mkdirs()
        f.copyTo(out, overwrite = true)
        f.delete()
        current?.let { File(it).delete() }
        return out.path
    }

    // ---------------------------------------------------------------- small helpers

    private fun readWaiting() = waitingFile.takeIf { it.isFile }?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }
    private fun count(w: JSONObject) = w.getJSONArray("books").length() + w.getJSONArray("audio").length()
    private fun prefs(name: String): SharedPreferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    private fun JSONObject.number(key: String): Float? = if (isNull(key)) null else optDouble(key).takeIf { !it.isNaN() }?.toFloat()

    private fun dump(p: SharedPreferences, keep: (String) -> Boolean) = JSONObject().also { out ->
        p.all.filterKeys(keep).forEach { (k, v) ->
            when (v) {
                is Boolean -> out.put(k, "b$v")
                is Int -> out.put(k, "i$v")
                is Long -> out.put(k, "l$v")
                is Float -> out.put(k, "f$v")
                is String -> out.put(k, "s$v")
            }
        }
    }

    private fun load(p: SharedPreferences, from: JSONObject) {
        val keep = PREFS.first { prefs(it.first) === p }.second
        val e = p.edit()
        from.keys().asSequence().filter(keep).forEach { k ->
            val raw = from.optString(k)
            val v = raw.drop(1)
            when (raw.firstOrNull()) {
                'b' -> e.putBoolean(k, v == "true")
                'i' -> v.toIntOrNull()?.let { e.putInt(k, it) }
                'l' -> v.toLongOrNull()?.let { e.putLong(k, it) }
                'f' -> v.toFloatOrNull()?.let { e.putFloat(k, it) }
                's' -> e.putString(k, v)
            }
        }
        e.commit()
    }

    private companion object {
        const val VERSION = 1

        /** Settings files and the keys worth keeping. */
        val PREFS: List<Pair<String, (String) -> Boolean>> = listOf(
            "app" to { k: String -> k in setOf("lang", "userName", "themeMode", "paper", "style", "goalMin", "openDirect", "turn", "shelves", "remindAt") },
            "reader" to { _: String -> true },
            "audio" to { k: String -> k.startsWith("kind:") || k == "skipSilence" },
        )
    }
}
