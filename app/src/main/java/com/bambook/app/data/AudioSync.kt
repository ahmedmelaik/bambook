package com.bambook.app.data

/** A place the reader confirmed: [ms] into the whole audiobook is [at] characters into the whole text. */
data class SyncPoint(val ms: Long, val at: Long)

/**
 * Where the voice of the audiobook is in the text, and the other way round. [base] is the first guess from [BookLink];
 * the reader's own [points] pull it into place, and between two points the guess is stretched to fit them.
 * Pure Kotlin, so it can be tested without Android.
 */
class AudioSync(
    /** Characters of every chapter of the text. */
    private val chars: List<Int>,
    /** Length of every chapter of the audiobook, in ms. */
    private val tracks: List<Long>,
    /** Audio chapter and time in it -> part of the text and share of it. */
    private val base: (Int, Long) -> Pair<Int, Float>,
    points: List<SyncPoint>,
) {
    private val charStart = LongArray(chars.size + 1).also { a -> chars.forEachIndexed { i, c -> a[i + 1] = a[i] + c } }
    private val trackStart = LongArray(tracks.size + 1).also { a -> tracks.forEachIndexed { i, t -> a[i + 1] = a[i] + t } }
    private val totalMs = trackStart.last().coerceAtLeast(1)
    private val totalChars = charStart.last().coerceAtLeast(1)

    /** The ends of the book and the reader's points, in order of both time and text. */
    private val knots: List<SyncPoint> = run {
        val inside = points.filter { it.ms in 1 until totalMs && it.at in 1 until totalChars }
        // The guess is best where audio chapters begin, so a point moves only its own chapter. The reader's points win over these.
        val starts = (1 until tracks.size).map { SyncPoint(trackStart[it], raw(trackStart[it]).toLong()) }
        listOf(SyncPoint(0, 0)) + tidy(starts + inside) + SyncPoint(totalMs, totalChars)
    }

    fun globalMs(track: Int, ms: Long) = trackStart[track.coerceIn(0, tracks.size)] + ms
    fun globalAt(chapter: Int, at: Int) = charStart[chapter.coerceIn(0, chars.size)] + at

    private fun guess(g: Long): Double = raw(g)

    /** The guess before the reader's points, in characters of the whole text. */
    private fun raw(g: Long): Double {
        val t = (trackStart.indexOfLast { it <= g }).coerceIn(0, (tracks.size - 1).coerceAtLeast(0))
        val (part, share) = base(t, (g - trackStart[t]).coerceAtLeast(0))
        val p = part.coerceIn(0, (chars.size - 1).coerceAtLeast(0))
        return charStart[p] + share.toDouble() * chars.getOrElse(p) { 0 }
    }

    private fun textOf(g: Long): Long {
        val ms = g.coerceIn(0, totalMs)
        val i = knots.indexOfLast { it.ms <= ms }.coerceIn(0, knots.size - 2)
        val a = knots[i]
        val b = knots[i + 1]
        val ga = guess(a.ms)
        val gb = guess(b.ms)
        val share = if (gb - ga > 1) (guess(ms) - ga) / (gb - ga) else (ms - a.ms).toDouble() / (b.ms - a.ms).coerceAtLeast(1)
        return (a.at + share.coerceIn(0.0, 1.0) * (b.at - a.at)).toLong()
    }

    /** Audio chapter and time in it -> chapter of the text and character in it. */
    fun textAt(track: Int, ms: Long): Pair<Int, Int> {
        val x = textOf(globalMs(track, ms))
        val c = charStart.indexOfLast { it <= x }.coerceIn(0, (chars.size - 1).coerceAtLeast(0))
        return c to (x - charStart[c]).toInt().coerceIn(0, chars.getOrElse(c) { 0 })
    }

    /** Chapter of the text and character in it -> audio chapter and time in it. */
    fun audioAt(chapter: Int, at: Int): Pair<Int, Long> {
        val x = globalAt(chapter, at)
        var lo = 0L
        var hi = totalMs
        while (hi - lo > 200) {
            val mid = (lo + hi) / 2
            if (textOf(mid) < x) lo = mid else hi = mid
        }
        val t = trackStart.indexOfLast { it <= lo }.coerceIn(0, (tracks.size - 1).coerceAtLeast(0))
        return t to (lo - trackStart[t]).coerceIn(0, tracks.getOrElse(t) { 0 })
    }

    companion object {
        /** Keeps points that agree with each other; a newer point wins over older ones it contradicts. */
        fun tidy(points: List<SyncPoint>): List<SyncPoint> {
            val kept = ArrayList<SyncPoint>()
            for (p in points.asReversed()) if (kept.none { (it.ms - p.ms).let { d -> d == 0L } || (it.ms < p.ms) != (it.at < p.at) }) kept += p
            return kept.sortedBy { it.ms }
        }

        fun add(points: List<SyncPoint>, p: SyncPoint) = tidy(points + p)
    }
}
