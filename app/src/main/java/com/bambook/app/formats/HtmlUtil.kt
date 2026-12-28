package com.bambook.app.formats

object HtmlUtil {
    private val TAGS = Regex("<[^>]*>")
    private val HEADING = Regex("<h[1-3][^>]*>(.*?)</h[1-3]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val TITLE = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    fun stripTags(s: String): String = decode(TAGS.replace(s, " ")).replace(Regex("\\s+"), " ").trim()

    fun escape(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    /** For text inside a quoted attribute. */
    fun attribute(s: String): String = escape(s).replace("\"", "&quot;")

    fun decode(s: String): String = s.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")

    fun guessTitle(html: String): String? {
        val h = HEADING.find(html)?.groupValues?.get(1)?.let { stripTags(it) }
        if (!h.isNullOrBlank() && h.length < 120) return h
        val t = TITLE.find(html)?.groupValues?.get(1)?.let { stripTags(it) }
        if (!t.isNullOrBlank() && t.length < 120) return t
        return null
    }

    fun wrap(body: String, title: String, dir: String? = null): String = buildString {
        append("<!DOCTYPE html><html")
        if (dir != null) append(" dir=\"").append(dir).append('"')
        append("><head><meta charset=\"utf-8\"/><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"/>")
        append("<title>").append(escape(title)).append("</title></head><body>")
        append(body)
        append("</body></html>")
    }

    private val ARABIC = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\uFB50-\\uFDFF\\uFE70-\\uFEFF\\u0590-\\u05FF]")
    private val LATIN = Regex("[A-Za-z]")

    fun looksRtl(sample: String): Boolean {
        val s = sample.take(4000)
        return ARABIC.findAll(s).count() > LATIN.findAll(s).count()
    }
}
