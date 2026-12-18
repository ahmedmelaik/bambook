package com.bambook.app.formats

/** One place where a search found the words: the [nth] match inside [chapter]. */
data class TextMatch(val chapter: Int, val nth: Int, val before: String, val hit: String, val after: String)

/** A piece of text to read aloud; [start] and [end] count characters of the chapter, [opens] marks the first one of a paragraph. */
data class Sentence(val start: Int, val end: Int, val text: String, val opens: Boolean = false)

/**
 * The text of a chapter as the WebView sees it (`textContent` of the body), so positions mean the same in both.
 * Pure Kotlin, so it can be tested without Android.
 */
object ChapterText {
    private val SKIP = Regex("<!--.*?-->|<(script|style|head|template)\\b[^>]*>.*?</\\1\\s*>|<!\\[CDATA\\[|]]>|<[!?][^>]*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val BODY = Regex("<body\\b[^>]*>(.*)</body\\s*>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val TAG = Regex("</?[a-zA-Z][^>]*>")
    private val ENTITY = Regex("&(#[xX]?[0-9a-fA-F]+|[a-zA-Z][a-zA-Z0-9]*);")
    private val NAMED = mapOf(
        "nbsp" to "\u00a0", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "amp" to "&", "ndash" to "–", "mdash" to "—", "lsquo" to "‘", "rsquo" to "’",
        "ldquo" to "“", "rdquo" to "”", "laquo" to "«", "raquo" to "»", "hellip" to "…", "copy" to "©", "reg" to "®", "trade" to "™", "bull" to "•", "middot" to "·",
        "shy" to "\u00ad", "zwnj" to "\u200c", "zwj" to "\u200d", "lrm" to "\u200e", "rlm" to "\u200f", "ensp" to "\u2002", "emsp" to "\u2003", "thinsp" to "\u2009",
        "eacute" to "é", "egrave" to "è", "agrave" to "à", "ccedil" to "ç", "uuml" to "ü", "ouml" to "ö", "auml" to "ä", "deg" to "°", "times" to "×", "frac12" to "½",
    )

    private val BLOCK = Regex("</?(?:p|div|h[1-6]|li|ul|ol|br|hr|tr|td|th|table|blockquote|section|article|header|footer|pre|dd|dt|figcaption)\\b[^>]*>", RegexOption.IGNORE_CASE)
    private const val EDGE = '\u0001'

    /** The text and the places where a paragraph, heading or line ends, for reading aloud. */
    fun withBreaks(html: String): Pair<String, Set<Int>> {
        val marked = of(BLOCK.replace(html, EDGE.toString()))
        val edges = HashSet<Int>()
        val text = StringBuilder(marked.length)
        for (c in marked) if (c == EDGE) edges += text.length else text.append(c)
        return text.toString() to edges
    }

    fun of(html: String): String {
        val src = html.replace("\r\n", "\n").replace('\r', '\n')
        val body = BODY.find(src)?.groupValues?.get(1) ?: src
        val bare = TAG.replace(SKIP.replace(body, ""), "")
        return ENTITY.replace(bare) { m ->
            val e = m.groupValues[1]
            if (e[0] != '#') NAMED[e] ?: m.value
            else {
                val code = if (e[1] == 'x' || e[1] == 'X') e.drop(2).toIntOrNull(16) else e.drop(1).toIntOrNull()
                if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
            }
        }
    }

    /** Simplified letters and, for each of them, its place in [s]. Spaces are joined, Arabic marks dropped, letter shapes made equal. */
    fun fold(s: String): Pair<String, IntArray> {
        val out = StringBuilder(s.length)
        val at = IntArray(s.length)
        for (i in s.indices) {
            val c = when (val c = s[i]) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ة' -> 'ه'
                'ى' -> 'ي'
                in '\u064B'..'\u0652', '\u0640', '\u0670', '\u00ad', '\u200c', '\u200d', '\u200e', '\u200f' -> continue
                else -> if (c.isWhitespace() || c == '\u00a0') ' ' else c.lowercaseChar()
            }
            if (c == ' ' && out.isNotEmpty() && out.last() == ' ') continue
            at[out.length] = i
            out.append(c)
        }
        return out.toString() to at.copyOf(out.length)
    }

    /** Every place of [query] in one chapter's text. */
    fun find(text: String, query: String, chapter: Int, limit: Int = 200): List<TextMatch> {
        val want = fold(query.trim()).first
        if (want.isBlank()) return emptyList()
        val (plain, at) = fold(text)
        val out = ArrayList<TextMatch>()
        var from = 0
        while (out.size < limit) {
            val k = plain.indexOf(want, from)
            if (k < 0) break
            val a = at[k]
            val b = at[k + want.length - 1] + 1
            out += TextMatch(chapter, out.size, snip(text.substring((a - 45).coerceAtLeast(0), a), true), snip(text.substring(a, b), null), snip(text.substring(b, (b + 60).coerceAtMost(text.length)), false))
            from = k + want.length
        }
        return out
    }

    private val SPACES = Regex("\\s+")

    /** [head] true cuts a broken first word, false a broken last word. */
    private fun snip(s: String, head: Boolean?): String {
        val t = s.replace(SPACES, " ")
        return when {
            head == null || t.length < 40 -> t
            head -> "…" + t.substring(t.indexOf(' ').coerceAtLeast(0)).trimStart()
            else -> t.substring(0, t.lastIndexOf(' ').takeIf { it > 0 } ?: t.length) + "…"
        }
    }

    private const val LONGEST = 260

    /** Splits a chapter for reading aloud: at sentence ends and line breaks, and at commas when a sentence is very long. */
    fun sentences(text: String, breaks: Set<Int> = emptySet()): List<Sentence> {
        val out = ArrayList<Sentence>()
        var start = 0
        var opens = true
        fun close(end: Int) {
            var a = start
            var b = end
            while (a < b && text[a].isWhitespace()) a++
            while (b > a && text[b - 1].isWhitespace()) b--
            if (b > a && (a until b).any { text[it].isLetterOrDigit() }) out += Sentence(a, b, text.substring(a, b).replace(SPACES, " "), opens).also { opens = false }
            start = end
        }
        for (i in text.indices) {
            if (i in breaks) { if (i > start) close(i); opens = true }
            val c = text[i]
            val next = text.getOrNull(i + 1)
            val edge = next == null || next.isWhitespace() || next in "\"”»’)]"
            when {
                c in ".!?؟…۔؛" && edge -> close(i + 1)
                c == '\n' && (next == '\n' || (i > 0 && text[i - 1] in ":.")) -> { close(i + 1); opens = true }
                i - start > LONGEST && (c in "،,;:" || c.isWhitespace() && i - start > LONGEST + 80) -> close(i + 1)
            }
        }
        close(text.length)
        return out
    }
}
