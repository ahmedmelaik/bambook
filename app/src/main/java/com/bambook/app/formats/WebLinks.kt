package com.bambook.app.formats

/** Web and e-mail addresses written out in plain text, with no link behind them. The page engine has the same rule in JavaScript. */
object WebLinks {
    private val ADDRESS = Regex("""(?:https?://|www\.)[^\s<>"'«»“”]+|[A-Z0-9._%+-]+@[A-Z0-9-]+(?:\.[A-Z0-9-]+)*\.[A-Z]{2,}""", RegexOption.IGNORE_CASE)

    private fun more(s: String, open: Char, close: Char) = s.count { it == close } > s.count { it == open }

    /** The address in one word of a page, ready to be opened; null when there is none. */
    fun of(word: String): String? {
        var found = ADDRESS.find(word)?.value ?: return null
        while (true) {
            val last = found.last()
            // A closing bracket belongs to the address only when it was opened inside it.
            val loose = last in ".,;:!?،؛؟…" || last == ')' && more(found, '(', ')') || last == ']' && more(found, '[', ']')
            if (!loose) break
            found = found.dropLast(1)
        }
        return when {
            found.startsWith("www.", true) -> if (found.length > 6) "https://$found" else null
            "://" in found -> found.takeIf { it.substringAfter("://").isNotEmpty() }
            else -> "mailto:$found"
        }
    }
}

/** Where a box of a PDF page lands on the screen. Pure Kotlin. */
object PdfPlace {
    /**
     * The box ([x0], [y0]) to ([x1], [y1]) in the file's own measure (up from the bottom left) as left, top, right and bottom
     * shares of the page as it is shown: cut to its crop box ([cx], [cy], [cw] wide, [ch] high) and turned by [turn] degrees.
     */
    fun shares(x0: Float, y0: Float, x1: Float, y1: Float, cx: Float, cy: Float, cw: Float, ch: Float, turn: Int): FloatArray {
        val l = (minOf(x0, x1) - cx) / cw
        val r = (maxOf(x0, x1) - cx) / cw
        val b = (minOf(y0, y1) - cy) / ch
        val t = (maxOf(y0, y1) - cy) / ch
        val box = when (((turn % 360) + 360) % 360) {
            90 -> floatArrayOf(b, l, t, r)
            180 -> floatArrayOf(1 - r, b, 1 - l, t)
            270 -> floatArrayOf(1 - t, 1 - r, 1 - b, 1 - l)
            else -> floatArrayOf(l, 1 - t, r, 1 - b)
        }
        return FloatArray(4) { box[it].coerceIn(0f, 1f) }
    }
}
