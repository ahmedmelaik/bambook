package com.bambook.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** One cover found online: [thumb] for the grid, [full] to keep. */
data class CoverHit(val title: String, val author: String, val thumb: String, val full: String)

/**
 * Looks for book covers on Google Books, Apple Books and Open Library. None of them needs a key.
 * Only the words typed in the search box leave the phone, and only when the user searches.
 */
object CoverSearch {
    private const val AGENT = "Mozilla/5.0 (Linux; Android 14) Bambook/1.0 (+https://github.com/ahmedmelaik/bambook)"
    private const val MAX_BYTES = 12_000_000

    /** [shorter] (the title alone) is tried too when the full query finds little. Throws [IOException] only when no source could be reached at all. */
    suspend fun search(query: String, audio: Boolean, shorter: String? = null): List<CoverHit> {
        val hits = search(query, audio)
        if (hits.size >= 4 || shorter == null) return hits
        return (hits + runCatching { search(shorter, audio) }.getOrDefault(emptyList())).distinctBy { it.full }
    }

    private suspend fun search(query: String, audio: Boolean): List<CoverHit> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val sources: List<() -> List<CoverHit>> = buildList {
            if (audio) add { apple(q, "audiobook") }
            add { google(q) }
            add { apple(q, "ebook") }
            add { openLibrary(q) }
        }
        val results = coroutineScope {
            sources.map { s ->
                async { try { Result.success(s()) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) } }
            }.awaitAll()
        }
        if (results.all { it.isFailure }) throw IOException("no source reachable", results[0].exceptionOrNull())
        // Take turns between the sources, then put titles that share the most words with the query first.
        val lists = results.map { it.getOrDefault(emptyList()) }
        val mixed = (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
        val words = words(query)
        mixed.distinctBy { it.full }.sortedByDescending { hit -> words.count { it in words(hit.title + " " + hit.author) } }
    }

    /** Download (or decode a data: link), check it is a real picture, and store it as a JPEG in the cache. Null if it is not usable. */
    suspend fun fetch(context: Context, hit: CoverHit): Uri? = fetch(context, hit.full) ?: hit.thumb.takeIf { it != hit.full }?.let { fetch(context, it) }

    suspend fun fetch(context: Context, link: String): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = if (link.startsWith("data:")) Base64.decode(link.substringAfter(','), Base64.DEFAULT) else download(link)
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
            if (size.outWidth < 60 || size.outHeight < 60) return@runCatching null
            var sample = 1
            while (maxOf(size.outWidth, size.outHeight) / sample > 2400) sample *= 2
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@runCatching null
            val dir = File(context.cacheDir, "covers").apply { deleteRecursively(); mkdirs() }
            val file = File(dir, "pick_${System.currentTimeMillis()}.jpg")
            file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            Uri.fromFile(file)
        }.getOrNull()
    }

    private fun download(link: String): ByteArray {
        val c = URL(secure(link)).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("User-Agent", AGENT)
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16_384)
            c.inputStream.use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_BYTES) throw IOException("too large")
                }
            }
            return out.toByteArray()
        } finally {
            c.disconnect()
        }
    }

    private fun json(link: String) = JSONObject(String(download(link), Charsets.UTF_8))

    /** Android refuses plain http; all the cover hosts also answer on https. */
    private fun secure(link: String) = if (link.startsWith("http://")) "https://" + link.removePrefix("http://") else link

    private fun JSONArray?.objects(): List<JSONObject> = this?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
    private fun JSONArray?.joined(): String = this?.let { a -> (0 until a.length()).joinToString(", ") { a.optString(it) } }.orEmpty()

    private fun google(q: String) = json("https://www.googleapis.com/books/v1/volumes?q=$q&maxResults=20&printType=books").optJSONArray("items").objects().mapNotNull {
        val v = it.optJSONObject("volumeInfo") ?: return@mapNotNull null
        val img = v.optJSONObject("imageLinks")?.optString("thumbnail").orEmpty().ifEmpty { return@mapNotNull null }
        val clean = secure(img).replace("&edge=curl", "")
        CoverHit(v.optString("title"), v.optJSONArray("authors").joined(), clean, "$clean&fife=w800-h1200")
    }

    private fun apple(q: String, entity: String) = json("https://itunes.apple.com/search?term=$q&entity=$entity&limit=15").optJSONArray("results").objects().mapNotNull {
        val art = it.optString("artworkUrl100").ifEmpty { return@mapNotNull null }
        CoverHit(
            it.optString("trackName").ifEmpty { it.optString("collectionName") }, it.optString("artistName"),
            art.replace("100x100bb", "300x300bb"), art.replace("100x100bb", "1200x1200bb"),
        )
    }

    private fun openLibrary(q: String) = json("https://openlibrary.org/search.json?q=$q&fields=title,author_name,cover_i&limit=15").optJSONArray("docs").objects().mapNotNull {
        val id = it.optLong("cover_i")
        if (id <= 0) return@mapNotNull null
        CoverHit(it.optString("title"), it.optJSONArray("author_name").joined(), "https://covers.openlibrary.org/b/id/$id-M.jpg", "https://covers.openlibrary.org/b/id/$id-L.jpg")
    }

    /** Words for comparing titles; Arabic letters that people write in several ways are made equal. */
    private fun words(s: String): Set<String> = s.lowercase()
        .replace(Regex("[\\u064B-\\u0652\\u0640]"), "").replace(Regex("[أإآ]"), "ا").replace('ة', 'ه').replace('ى', 'ي')
        .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 1 }.toSet()
}
