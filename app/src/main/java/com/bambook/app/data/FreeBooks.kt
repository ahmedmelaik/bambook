package com.bambook.app.data

import android.content.Context
import android.util.Base64
import com.bambook.app.formats.Opds
import com.bambook.app.formats.OpdsFeed
import com.bambook.app.formats.OpdsLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A free-books catalog (OPDS). [user] is only for catalogs that ask for a sign-in. */
data class Catalog(
    val name: String, val url: String, val note: String = "", val builtIn: Boolean = false, val user: String = "",
    /** A search address with {searchTerms}, when the catalog's own search description is missing. */
    val search: String? = null,
    val canSearch: Boolean = true,
)

/** Free books from OPDS catalogs, downloaded straight into the library. */
object FreeBooks {
    private const val AGENT = "Pickbook/1.0 (Android ebook reader; +https://github.com/ahmedmelaik/bambook)"
    private const val MAX_FEED = 8L * 1024 * 1024
    private const val MAX_BOOK = 300L * 1024 * 1024

    /** Public-domain and open-access catalogs that welcome reading apps. */
    val builtIn = listOfNotNull(
        // Personal edition only: Gutenberg gives no assurance about copyright outside the US.
        Catalog("Gutenberg", "https://m.gutenberg.org/ebooks.opds/", "gutenberg", true, search = "https://m.gutenberg.org/ebooks/search.opds/?query={searchTerms}")
            .takeIf { com.bambook.app.Edition.PERSONAL },
        // The newest releases are open to all; search and the full catalog are for members.
        Catalog("Standard Ebooks", "https://standardebooks.org/feeds/atom/new-releases", "standard", true, canSearch = false),
        Catalog("Unglue.it", "https://unglue.it/api/opds/", "unglue", true),
        Catalog("ويكي مصدر", WikiSource.HOME, "wikisource", true),
    )

    private val _mine = MutableStateFlow<List<Catalog>>(emptyList())
    val mine: StateFlow<List<Catalog>> = _mine
    private fun prefs(c: Context) = c.getSharedPreferences("reader", Context.MODE_PRIVATE)

    /** Sign-ins live apart from the backed-up settings. */
    private fun secrets(c: Context) = c.getSharedPreferences("opdsAuth", Context.MODE_PRIVATE)

    fun load(c: Context) {
        _mine.value = runCatching {
            val a = JSONArray(prefs(c).getString("catalogs", "[]"))
            List(a.length()) { i -> a.getJSONObject(i).let { Catalog(it.getString("n"), it.getString("u"), user = it.optString("user")) } }
        }.getOrDefault(emptyList())
    }

    private fun store(c: Context, list: List<Catalog>) {
        _mine.value = list
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("n", it.name).put("u", it.url).put("user", it.user)) }
        prefs(c).edit().putString("catalogs", a.toString()).apply()
    }

    fun add(c: Context, cat: Catalog, password: String) {
        store(c, _mine.value.filterNot { it.url == cat.url } + cat)
        secrets(c).edit().putString(cat.url, password).apply()
    }

    fun remove(c: Context, cat: Catalog) {
        store(c, _mine.value.filterNot { it.url == cat.url })
        secrets(c).edit().remove(cat.url).apply()
    }

    /** Standard Ebooks gives its whole catalog to members: their email, no password. */
    fun standardEmail(c: Context): String = secrets(c).getString("standard", "").orEmpty()
    fun setStandardEmail(c: Context, email: String) = secrets(c).edit().putString("standard", email.trim()).apply()

    fun standardFull(c: Context) = Catalog("Standard Ebooks", "https://standardebooks.org/feeds/opds", "standard", true, standardEmail(c))

    private fun auth(c: Context, cat: Catalog?): String? {
        cat ?: return null
        if (cat.user.isBlank()) return null
        val pass = if (cat.note == "standard") "" else secrets(c).getString(cat.url, "").orEmpty()
        return "Basic " + Base64.encodeToString("${cat.user}:$pass".toByteArray(), Base64.NO_WRAP)
    }

    class Status(val code: Int) : IOException("HTTP $code")

    private fun open(link: String, authHeader: String?, accept: String): HttpURLConnection {
        var url = link
        repeat(5) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 90_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", AGENT)
            c.setRequestProperty("Accept", accept)
            // Only send the sign-in to the catalog's own host.
            if (authHeader != null) c.setRequestProperty("Authorization", authHeader)
            val code = c.responseCode
            if (code in 300..399) {
                val to = c.getHeaderField("Location") ?: throw Status(code)
                val next = URL(URL(url), to)
                c.disconnect()
                if (next.protocol != "https" && next.protocol != "http") throw Status(code)
                if (next.host != URL(link).host) return open(next.toString(), null, accept)
                url = next.toString()
                return@repeat
            }
            if (code !in 200..299) { c.disconnect(); throw Status(code) }
            return c
        }
        throw Status(310)
    }

    private fun read(c: HttpURLConnection, max: Long): ByteArray = try {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16_384)
        c.inputStream.use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > max) throw IOException("too large")
            }
        }
        out.toByteArray()
    } finally { c.disconnect() }

    suspend fun page(c: Context, url: String, cat: Catalog?): OpdsFeed = withContext(Dispatchers.IO) {
        if (url.startsWith(WikiSource.SCHEME)) return@withContext WikiSource.page(url) { read(open(it, null, "application/json"), MAX_FEED) }
        val bytes = read(open(url, auth(c, cat), "application/atom+xml,application/xml;q=0.9,*/*;q=0.5"), MAX_FEED)
        Opds.parse(bytes.inputStream(), url)
    }

    /** The address of a search in this catalog, or null when it has none. */
    suspend fun searchUrl(c: Context, feed: OpdsFeed, base: String, cat: Catalog?, words: String): String? = withContext(Dispatchers.IO) {
        val link = feed.search ?: return@withContext null
        if (link.startsWith(WikiSource.SCHEME)) return@withContext link.replace("{searchTerms}", URLEncoder.encode(words.trim(), "UTF-8"))
        val template = if (feed.searchIsTemplate) link
        else runCatching { Opds.searchTemplate(read(open(link, auth(c, cat), "application/opensearchdescription+xml,*/*"), MAX_FEED).inputStream(), link) }.getOrNull()
        template?.replace("{searchTerms}", URLEncoder.encode(words.trim(), "UTF-8"))
            ?.replace(Regex("\\{[a-zA-Z:]+\\?\\}"), "")
    }

    /** Downloads [link] into the app and returns the file, named after the book. */
    suspend fun download(c: Context, link: OpdsLink, title: String, cat: Catalog?): File = withContext(Dispatchers.IO) {
        val safe = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().take(80).ifBlank { "book" }
        val dir = File(c.filesDir, "free").apply { mkdirs() }
        val file = File(dir, "$safe.${Opds.extension(link.type)}")
        val part = File(dir, file.name + ".part")
        val accept = link.type.ifBlank { "*/*" } + ",*/*;q=0.5"
        var conn = open(link.href, auth(c, cat), accept)
        if (conn.contentType.orEmpty().contains("html") && !link.type.contains("html")) {
            // Some sites (Standard Ebooks) answer with a "download started" page that refreshes to the file.
            val page = String(read(conn, 256 * 1024))
            val to = Regex("""http-equiv=["']refresh["'][^>]*url=([^"'>\s]+)""", RegexOption.IGNORE_CASE).find(page)?.groupValues?.get(1)?.replace("&amp;", "&")
                ?: throw IOException("not a book")
            val next = URL(URL(link.href), to)
            if (next.host != URL(link.href).host) throw IOException("not a book")
            conn = open(next.toString(), auth(c, cat), accept)
            if (conn.contentType.orEmpty().contains("html")) { conn.disconnect(); throw IOException("not a book") }
        }
        try {
            var total = 0L
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(32_768)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        total += n
                        if (total > MAX_BOOK) throw IOException("too large")
                    }
                }
            }
            if (total < 64) throw IOException("empty")
            file.delete()
            if (!part.renameTo(file)) throw IOException("rename")
            file
        } finally {
            conn.disconnect()
            part.delete()
        }
    }
}
