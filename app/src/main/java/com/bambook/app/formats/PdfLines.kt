package com.bambook.app.formats

import java.text.Normalizer
import kotlin.math.abs

/** One drawn sign of a PDF page: its left edge, its base line (down from the top), its width, and the size of its type. */
class Glyph(val text: String, val x: Float, val y: Float, val w: Float, val size: Float)

/** A word in reading order, with its place on the page. */
class PdfWord(val text: String, val left: Float, val base: Float, val right: Float, val size: Float)

/**
 * Puts the signs of a page back into lines and words. A PDF only says where each sign is drawn, so Arabic comes out
 * left to right and in pieces; here every line is turned to the order it is read in. Pure Kotlin.
 */
object PdfLines {
    fun text(lines: List<List<PdfWord>>) = lines.joinToString("\n") { l -> l.joinToString(" ") { it.text } }

    /** The lines of a page, in the order they were drawn, so columns stay apart. */
    fun of(glyphs: List<Glyph>): List<List<PdfWord>> {
        class Item(val g: Glyph, val at: Int, var text: String)
        val items = glyphs.mapIndexedNotNull { i, g ->
            val t = Normalizer.normalize(g.text, Normalizer.Form.NFKC).filter { !it.isISOControl() && it.category != CharCategory.FORMAT }
            if (t.isEmpty()) null else Item(g, i, if (t.isBlank()) " " else t)
        }
        // Signs on one base line; small ones above or below it still belong to it.
        val rows = ArrayList<MutableList<Item>>()
        for (it in items.sortedBy { it.g.y }) {
            val row = rows.lastOrNull()
            if (row != null && abs(it.g.y - row[0].g.y) <= 0.35f * maxOf(it.g.size, row[0].g.size)) row += it else rows += mutableListOf(it)
        }
        val parts = ArrayList<List<Item>>()
        for (row in rows) {
            row.sortBy { it.g.x }
            // Vowel marks have no width: each joins the letter it is drawn over.
            val (marks, letters) = row.partition { it.text != " " && (it.g.w < 0.05f || it.text.all { c -> c.category == CharCategory.NON_SPACING_MARK }) }
            for (m in marks) letters.filter { it.text != " " }.minByOrNull { l -> (l.g.x - m.g.x).coerceAtLeast(0f) + (m.g.x - l.g.x - l.g.w).coerceAtLeast(0f) }?.let { it.text += m.text }
            var part = ArrayList<Item>()
            var end = 0f
            for (l in letters) {
                // The same letter drawn twice in one place is bold type.
                if (part.any { it.text == l.text && l.text != " " && abs(it.g.x - l.g.x) < 0.1f * l.g.size }) continue
                if (part.isNotEmpty() && l.g.x - end > 2.2f * l.g.size) { parts += part; part = ArrayList() }
                part += l
                end = maxOf(if (part.size == 1) l.g.x else end, l.g.x + l.g.w)
            }
            parts += part
        }
        // On an Arabic page a line is read from the right even when most of it is Latin.
        fun letters(all: List<Item>, k: Int) = all.sumOf { i -> i.text.count { kind(it.toString()) == k } }
        val arabic = parts.sumOf { letters(it, R) } > parts.sumOf { letters(it, L) }
        return parts.mapNotNull { p -> p.filter { it.text != " " }.minOfOrNull { it.at }?.let { it to p } }.sortedBy { it.first }
            .map { (_, p) -> words(p.map { Glyph(it.text, it.g.x, it.g.y, it.g.w, it.g.size) }, letters(p, R).let { it > 0 && (arabic || it > letters(p, L)) }) }.filter { it.isNotEmpty() }
    }

    private const val L = 0
    private const val R = 1
    private const val DIGIT = 2
    private const val OTHER = 3

    private fun kind(s: String): Int {
        for (c in s) when {
            c.isDigit() -> return DIGIT
            c in '\u0590'..'\u08FF' && c.isLetter() -> return R
            c.isLetter() -> return L
        }
        return OTHER
    }

    /** Signs that keep the numbers beside them in one piece; around any other sign Arabic text turns the numbers too. */
    private const val JOINTS = ".,/:٫٬"
    private const val PAIRS = "()[]{}«»<>‹›"

    /** Some files give brackets as they look and some as they were typed: a line that closes one before opening it has the first kind. */
    private fun brackets(line: List<Glyph>): List<Glyph> {
        var out = line
        for (p in PAIRS.indices step 2) {
            val first = out.firstOrNull { it.text == "${PAIRS[p]}" || it.text == "${PAIRS[p + 1]}" }?.text
            val last = out.lastOrNull { it.text == "${PAIRS[p]}" || it.text == "${PAIRS[p + 1]}" }?.text
            if (first == "${PAIRS[p + 1]}" && last == "${PAIRS[p]}") out = out.map { g ->
                val k = if (g.text.length == 1) PAIRS.indexOf(g.text[0]) else -1
                if (k == p || k == p + 1) Glyph("${PAIRS[k xor 1]}", g.x, g.y, g.w, g.size) else g
            }
        }
        return out
    }

    /** One line, from left to right on the page, to words in reading order. */
    private fun words(seen: List<Glyph>, fromRight: Boolean): List<PdfWord> {
        val line = ArrayList<Glyph>()
        var end = 0f
        for (g in seen) {
            val gap = g.x - end
            if (line.isNotEmpty() && g.text != " " && line.last().text != " " && gap > 0.18f * g.size) line += Glyph(" ", end, g.y, gap, g.size)
            line += g
            end = g.x + g.w
        }
        val kinds = line.map { kind(it.text) }
        val order = brackets(if (fromRight) turned(line, kinds) else straight(line, kinds))
        val out = ArrayList<PdfWord>()
        var from = 0
        for (i in 0..order.size) if (i == order.size || order[i].text == " ") {
            if (i > from) {
                val w = order.subList(from, i)
                out += PdfWord(w.joinToString("") { it.text }, w.minOf { it.x }, w.maxOf { it.y }, w.maxOf { it.x + it.w }, w.maxOf { it.size })
            }
            from = i + 1
        }
        return out
    }

    /** Where a stretch of Latin letters or of digits that begins at [i] ends. */
    private fun stretch(line: List<Glyph>, kinds: List<Int>, i: Int): Int {
        var last = i
        var latin = kinds[i] == L
        var k = i + 1
        while (k < line.size && kinds[k] != R) {
            val near = k == last + 1
            when (kinds[k]) {
                L -> if (latin || near) { last = k; latin = true } else return last
                DIGIT -> if (latin || near || k == last + 2 && line[k - 1].text in JOINTS) last = k else return last
            }
            k++
        }
        return last
    }

    /** A line read from right to left, with its Latin words and numbers kept as they are. */
    private fun turned(line: List<Glyph>, kinds: List<Int>): List<Glyph> {
        val blocks = ArrayList<List<Glyph>>()
        var i = 0
        while (i < line.size) {
            if (kinds[i] == L || kinds[i] == DIGIT) {
                val e = stretch(line, kinds, i)
                blocks += line.subList(i, e + 1)
                i = e + 1
            } else {
                blocks += listOf(line[i++])
            }
        }
        return blocks.asReversed().flatten()
    }

    /** A line read from left to right: only its Arabic stretches are turned. */
    private fun straight(line: List<Glyph>, kinds: List<Int>): List<Glyph> {
        val out = ArrayList<Glyph>()
        var i = 0
        while (i < line.size) {
            if (kinds[i] != R) { out += line[i++]; continue }
            var e = i
            var k = i + 1
            while (k < line.size && kinds[k] != L) { if (kinds[k] == R) e = k; k++ }
            out += turned(line.subList(i, e + 1), kinds.subList(i, e + 1))
            i = e + 1
        }
        return out
    }
}
