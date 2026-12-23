package com.bambook.app.formats

import java.io.InputStream
import java.net.URL

data class OpdsLink(val href: String, val rel: String, val type: String, val title: String)

/** One row of a catalog: a book with [downloads], or a [shelf] that opens another page of the catalog. */
data class OpdsEntry(
    val title: String, val author: String, val summary: String, val cover: String?, val thumb: String?, val shelf: String?, val downloads: List<OpdsLink>, val language: String,
)

/** A page of an OPDS 1 catalog. [search] is a link with {searchTerms}, or a search description to read first. */
data class OpdsFeed(val title: String, val entries: List<OpdsEntry>, val next: String?, val search: String?, val searchIsTemplate: Boolean)

/** OPDS 1.x catalogs (Atom). Plain JVM code. */
object Opds {
    private const val ACQ = "http://opds-spec.org/acquisition"

    @Suppress("DEPRECATION")
    fun resolve(base: String, href: String): String {
        // Java drops the last part of the address when only the query changes ("?page=2").
        if (href.startsWith("?")) return base.substringBefore('#').substringBefore('?') + href
        return runCatching { URL(URL(base), href).toString() }.getOrDefault(href)
    }

    private fun links(e: org.w3c.dom.Element, base: String) = e.childElements("link").map {
        OpdsLink(resolve(base, it.attr("href").orEmpty()), it.attr("rel").orEmpty(), it.attr("type").orEmpty(), it.attr("title").orEmpty())
    }.filter { it.href.isNotBlank() }

    fun parse(input: InputStream, base: String): OpdsFeed {
        val feed = Xml.parse(input).documentElement
        val own = links(feed, base)
        val entries = feed.childElements("entry").map { e ->
            val l = links(e, base)
            val kinds = l.filter { it.rel == "enclosure" || it.rel.startsWith(ACQ) && !it.rel.endsWith("/buy") && !it.rel.endsWith("/borrow") && !it.rel.endsWith("/subscribe") && !it.rel.endsWith("/sample") }
            val shelf = l.firstOrNull {
                (it.type.contains("profile=opds-catalog") || it.type.startsWith("application/atom+xml")) && it.rel !in listOf("alternate", "self", "related", "up", "start")
            }?.href
            OpdsEntry(
                e.first("title")?.textContent?.trim().orEmpty(),
                e.childElements("author").mapNotNull { it.first("name")?.textContent?.trim() }.joinToString(", "),
                HtmlUtil.stripTags((e.first("summary") ?: e.first("content"))?.textContent.orEmpty()).trim().take(1500),
                l.firstOrNull { it.rel == "http://opds-spec.org/image" || it.rel == "http://opds-spec.org/cover" }?.href,
                l.firstOrNull { it.rel == "http://opds-spec.org/image/thumbnail" || it.rel == "http://opds-spec.org/thumbnail" }?.href,
                if (kinds.isEmpty()) shelf else null, kinds,
                e.first("language")?.textContent?.trim().orEmpty(),
            )
        }.filter { it.title.isNotBlank() && (it.shelf != null || it.downloads.isNotEmpty()) }
        val search = own.firstOrNull { it.rel == "search" && "{searchTerms}" in it.href } ?: own.firstOrNull { it.rel == "search" }
        return OpdsFeed(
            feed.childElements("title").firstOrNull()?.textContent?.trim().orEmpty(), entries, own.firstOrNull { it.rel == "next" }?.href,
            search?.href, search != null && "{searchTerms}" in search.href,
        )
    }

    /** The search link inside an OpenSearch description. */
    fun searchTemplate(input: InputStream, base: String): String? {
        val urls = Xml.parse(input).documentElement.childElements("url")
        val pick = urls.firstOrNull { it.attr("type").orEmpty().contains("atom") } ?: urls.firstOrNull()
        return pick?.attr("template")?.let { resolve(base, it) }
    }

    /** The best file to download: EPUB first, then the other formats Pickbook reads. */
    fun best(links: List<OpdsLink>): OpdsLink? {
        val order = listOf("application/epub+zip", "application/x-mobipocket-ebook", "application/vnd.amazon.ebook", "application/x-fictionbook+xml", "application/fb2", "application/pdf", "text/plain")
        return links.filter { l -> order.any { l.type.startsWith(it) } }
            // Gutenberg gives "EPUB3 (E-readers incl. Send-to-Kindle)" and an older EPUB: the newer one has images.
            .sortedWith(compareBy({ l -> order.indexOfFirst { l.type.startsWith(it) } }, { l -> if ("noimages" in l.href) 2 else if ("epub3" in l.href || "images" in l.href) 0 else 1 }))
            .firstOrNull()
    }

    fun extension(type: String) = when {
        type.startsWith("application/epub+zip") -> "epub"
        type.startsWith("application/x-mobipocket-ebook") -> "mobi"
        type.startsWith("application/vnd.amazon.ebook") -> "azw3"
        type.contains("fictionbook") || type.contains("fb2") -> "fb2"
        type.startsWith("application/pdf") -> "pdf"
        else -> "txt"
    }
}
