package com.bambook.app.data

import com.bambook.app.formats.OpdsEntry
import com.bambook.app.formats.OpdsFeed
import com.bambook.app.formats.OpdsLink
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Arabic Wikisource as a free-books catalog: search through its API, books made into EPUB by the Wikimedia
 * ws-export tool. Texts there are in the public domain or under free licences (CC BY-SA).
 * Pages use "wikisource:" addresses so the catalog screen treats them like any OPDS page.
 */
object WikiSource {
    const val SCHEME = "wikisource:"
    const val HOME = "wikisource:home"
    private const val API = "https://ar.wikisource.org/w/api.php"

    /** Authors and works to start from. */
    private val starts = listOf("الجاحظ", "المتنبي", "ابن خلدون", "المنفلوطي", "جبران خليل جبران", "ألف ليلة وليلة", "كليلة ودمنة", "ابن المقفع", "أحمد شوقي", "الأغاني")

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun search(q: String, offset: Int = 0) = "${SCHEME}search?q=${enc(q)}&o=$offset"

    fun epub(title: String) = "https://ws-export.wmcloud.org/?format=epub-3&lang=ar&page=${enc(title.replace(' ', '_'))}"

    private fun param(url: String, k: String) = Regex("[?&]$k=([^&]*)").find(url)?.groupValues?.get(1)?.let { URLDecoder.decode(it, "UTF-8") }

    /** [get] reads an https address. */
    fun page(url: String, get: (String) -> ByteArray): OpdsFeed {
        val template = "${SCHEME}search?q={searchTerms}&o=0"
        if (url == HOME) {
            return OpdsFeed("ويكي مصدر", starts.map { OpdsEntry(it, "", "", null, null, search(it), emptyList(), "ar") }, null, template, true)
        }
        val q = param(url, "q").orEmpty()
        val offset = param(url, "o")?.toIntOrNull() ?: 0
        val json = JSONObject(String(get("$API?action=query&list=search&srnamespace=0&srlimit=50&sroffset=$offset&format=json&srsearch=${enc(q)}")))
        val hits = json.optJSONObject("query")?.optJSONArray("search")
        // A hit inside a work ("work/chapter") stands for the whole work.
        val works = LinkedHashSet<String>()
        for (i in 0 until (hits?.length() ?: 0)) works += hits!!.getJSONObject(i).getString("title").substringBefore('/').trim()
        // Magazines and newspapers are hundreds of issues: too big to make into one book.
        works.removeAll { w -> listOf("مجلة", "جريدة", "صحيفة", "الموسوعة", "دائرة المعارف").any { w.startsWith(it) } }
        val next = json.optJSONObject("continue")?.optInt("sroffset", -1)?.takeIf { it > 0 }
        val entries = works.map { w ->
            OpdsEntry(w, "", "", null, null, null, listOf(OpdsLink(epub(w), "http://opds-spec.org/acquisition/open-access", "application/epub+zip", "EPUB")), "ar")
        }
        return OpdsFeed("«$q»", entries, next?.let { search(q, it) }, template, true)
    }
}
