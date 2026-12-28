package com.bambook.app.formats.mobi

/** A link inside a Kindle book points at a byte of its text. This puts named places there, and finds them again after the text was cut into chapters. */
internal object KindleLinks {
    fun name(at: Int) = "bam-fp$at"

    private val PLACE = Regex("""<a id="(bam-fp\d+)"></a>""")
    private val LINK = Regex("""href\s*=\s*(["'])#(bam-fp\d+)\1""")
    private const val BREAK = "<mbp:pagebreak"

    /** [raw] with an empty named place at each of the bytes [at]. */
    fun plant(raw: ByteArray, at: Collection<Int>): ByteArray {
        if (at.isEmpty()) return raw
        val out = java.io.ByteArrayOutputStream(raw.size + at.size * 32)
        var from = 0
        at.filter { it in 0..raw.size }.distinct().map { spot(raw, it) to it }.sortedBy { it.first }.forEach { (spot, name) ->
            out.write(raw, from, spot - from)
            out.write("<a id=\"${name(name)}\"></a>".toByteArray(Charsets.US_ASCII))
            from = spot
        }
        out.write(raw, from, raw.size - from)
        return out.toByteArray()
    }

    /** Never in the middle of a tag, and after a page break rather than before it. */
    private fun spot(raw: ByteArray, at: Int): Int {
        var i = at - 1
        while (i >= 0 && raw[i] != '<'.code.toByte() && raw[i] != '>'.code.toByte()) i--
        val start = if (i >= 0 && raw[i] == '<'.code.toByte()) i else at
        val here = String(raw, start, minOf(BREAK.length, raw.size - start), Charsets.ISO_8859_1)
        if (!here.equals(BREAK, true)) return start
        var end = start
        while (end < raw.size && raw[end] != '>'.code.toByte()) end++
        return minOf(end + 1, raw.size)
    }

    /** Links between the pieces of the book, now that [parts] are files of their own called chapter_0.html, chapter_1.html… */
    fun resolve(parts: List<String>): List<String> {
        val where = HashMap<String, Int>()
        parts.forEachIndexed { i, p -> PLACE.findAll(p).forEach { where[it.groupValues[1]] = i } }
        return parts.mapIndexed { i, p ->
            LINK.replace(p) { m ->
                val name = m.groupValues[2]
                when (val file = where[name]) {
                    null -> "href=\"#\""
                    i -> "href=\"#$name\""
                    else -> "href=\"chapter_$file.html#$name\""
                }
            }
        }
    }
}

/**
 * The tables of a KF8 file that say where its pieces lie. A link names a piece and a place inside it.
 * [record] gives a record of the file, [skeletons] and [fragments] are the first records of the two tables.
 */
internal class Kf8Places(private val record: (Int) -> ByteArray, skeletons: Int, fragments: Int) {
    /** Start of each piece in the text, and its length. */
    private val pieces = ArrayList<Pair<Int, Int>>()

    init {
        val parts = table(fragments).map { it[6].orEmpty() }
        for (s in table(skeletons)) {
            val count = s[1]?.firstOrNull() ?: 0
            val place = s[6].orEmpty()
            var at = (place.getOrNull(0) ?: 0) + (place.getOrNull(1) ?: 0)
            repeat(count) {
                val length = parts.getOrNull(pieces.size)?.getOrNull(1) ?: return@repeat
                pieces += at to length
                at += length
            }
        }
    }

    /** The byte of the text that "piece [id], [off] bytes on" means. */
    fun byteOf(id: Int, off: Int): Int? = pieces.getOrNull(id)?.let { (at, length) -> at + off.coerceIn(0, length) }

    /** Every entry of an index, as its tags and their numbers. */
    private fun table(first: Int): List<Map<Int, List<Int>>> {
        val head = record(first)
        if (!named(head, 0, "INDX")) return emptyList()
        val tagx = u32(head, 4)
        if (!named(head, tagx, "TAGX")) return emptyList()
        val controls = u32(head, tagx + 8)
        val tags = (tagx + 12 until minOf(tagx + u32(head, tagx + 4), head.size - 3) step 4).map { p -> IntArray(4) { head[p + it].toInt() and 0xFF } }
        val out = ArrayList<Map<Int, List<Int>>>()
        for (r in 1..u32(head, 24)) {
            val rec = record(first + r)
            if (!named(rec, 0, "INDX")) break
            val idxt = u32(rec, 20)
            val count = u32(rec, 24)
            for (j in 0 until count) {
                val from = u16(rec, idxt + 4 + 2 * j)
                val end = if (j + 1 < count) u16(rec, idxt + 6 + 2 * j) else idxt
                out += entry(rec, from + 1 + (rec[from].toInt() and 0xFF), end, controls, tags)
            }
        }
        return out
    }

    private fun entry(rec: ByteArray, from: Int, end: Int, controls: Int, tags: List<IntArray>): Map<Int, List<Int>> {
        var control = from
        var p = from + controls
        fun number(): Int {
            var v = 0
            while (p < end) {
                val b = rec[p++].toInt()
                v = (v shl 7) or (b and 0x7F)
                if (b and 0x80 != 0) break
            }
            return v
        }
        // Tag, numbers for each value, how many values (or null), how many bytes (or null).
        val plan = ArrayList<List<Int?>>()
        for ((tag, each, mask, last) in tags) {
            if (last == 1) { control++; continue }
            val v = rec[control].toInt() and mask
            if (v == 0) continue
            if (v == mask && Integer.bitCount(mask) > 1) plan += listOf(tag, each, null, number())
            else plan += listOf(tag, each, v shr Integer.numberOfTrailingZeros(mask), null)
        }
        val out = HashMap<Int, List<Int>>()
        for ((tag, each, values, bytes) in plan) {
            val numbers = ArrayList<Int>()
            if (values != null) repeat(values * each!!) { numbers += number() }
            else { val stop = minOf(p + bytes!!, end); while (p < stop) numbers += number() }
            out[tag!!] = numbers
        }
        return out
    }

    private fun named(b: ByteArray, at: Int, s: String) = at >= 0 && at + s.length <= b.size && s.indices.all { b[at + it] == s[it].code.toByte() }
    private fun u16(b: ByteArray, o: Int) = MobiParser.u16(b, o)
    private fun u32(b: ByteArray, o: Int) = MobiParser.u32(b, o).toInt()
}
