package com.bambook.app.formats

import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/** One chapter inside an M4B/M4A file; [endMs] is 0 for "until the end of the file". */
data class AudioChapter(val title: String, val startMs: Long, val endMs: Long, val durationMs: Long)

/**
 * Reads the chapter list of an MP4 audio file. Two formats exist in the wild: a QuickTime text track that the audio
 * track points to, and the Nero "chpl" box. Only the index is read, never the audio, so it is quick on huge files.
 */
object Mp4Chapters {
    private class Box(val type: String, val body: Long, val end: Long)

    /** Empty when the file has no usable chapter list (fewer than two chapters). */
    fun read(ch: FileChannel): List<AudioChapter> {
        val moov = boxes(ch, 0, ch.size()).firstOrNull { it.type == "moov" } ?: return emptyList()
        val inMoov = boxes(ch, moov.body, moov.end).toList()
        val total = inMoov.firstOrNull { it.type == "mvhd" }?.let { duration(ch, it) } ?: 0L
        val marks = runCatching { quickTime(ch, inMoov.filter { it.type == "trak" }) }.getOrDefault(emptyList())
            .ifEmpty { runCatching { nero(ch, inMoov) }.getOrDefault(emptyList()) }
            .filter { total <= 0 || it.first < total }.distinctBy { it.first }.sortedBy { it.first }
        if (marks.size < 2) return emptyList()
        return marks.mapIndexed { i, (start, title) ->
            // The first chapter also covers any silence before it.
            val from = if (i == 0) 0L else start
            val next = marks.getOrNull(i + 1)?.first
            AudioChapter(title.trim().ifEmpty { "${i + 1}" }, from, next ?: 0L, ((next ?: total) - from).coerceAtLeast(0))
        }
    }

    private fun bytes(ch: FileChannel, pos: Long, n: Int): ByteBuffer {
        require(n in 0..MAX_READ) { "box too large" }
        val b = ByteBuffer.allocate(n)
        while (b.hasRemaining()) if (ch.read(b, pos + b.position()) < 0) error("unexpected end of file")
        b.flip()
        return b
    }

    private fun ByteBuffer.u32() = int.toLong() and 0xFFFFFFFFL

    private fun boxes(ch: FileChannel, from: Long, to: Long): Sequence<Box> = sequence {
        var p = from
        while (p + 8 <= to) {
            val h = bytes(ch, p, 8)
            var size = h.u32()
            val type = String(ByteArray(4).also { h.get(it) }, Charsets.ISO_8859_1)
            var head = 8L
            if (size == 1L) { size = bytes(ch, p + 8, 8).long; head = 16 }
            if (size == 0L) size = to - p
            if (size < head || p + size > to) break
            yield(Box(type, p + head, p + size))
            p += size
        }
    }

    private fun find(ch: FileChannel, root: Box, vararg path: String): Box? =
        path.fold(root as Box?) { b, name -> b?.let { boxes(ch, it.body, it.end).firstOrNull { c -> c.type == name } } }

    private fun full(ch: FileChannel, b: Box) = bytes(ch, b.body, (b.end - b.body).toInt())

    private fun duration(ch: FileChannel, mvhd: Box): Long {
        val b = full(ch, mvhd)
        val v1 = b.get(0).toInt() == 1
        b.position(if (v1) 20 else 12)
        val scale = b.u32()
        val d = if (v1) b.long else b.u32()
        return if (scale > 0) d * 1000 / scale else 0
    }

    private fun nero(ch: FileChannel, moov: List<Box>): List<Pair<Long, String>> {
        val udta = moov.firstOrNull { it.type == "udta" } ?: return emptyList()
        val b = full(ch, find(ch, udta, "chpl") ?: return emptyList())
        val version = b.get().toInt()
        b.position(if (version == 0) 4 else 8)
        val n = b.get().toInt() and 0xFF
        return List(n) {
            val start = b.long / 10_000
            val name = ByteArray(b.get().toInt() and 0xFF).also { b.get(it) }
            start to String(name, Charsets.UTF_8)
        }
    }

    private fun quickTime(ch: FileChannel, tracks: List<Box>): List<Pair<Long, String>> {
        val ids = tracks.firstNotNullOfOrNull { t ->
            find(ch, t, "tref", "chap")?.let { c -> full(ch, c).let { b -> List(b.remaining() / 4) { b.u32() } } }
        } ?: return emptyList()
        val text = tracks.firstOrNull { t ->
            val head = find(ch, t, "tkhd")?.let { full(ch, it) } ?: return@firstOrNull false
            val id = head.getInt(if (head.get(0).toInt() == 1) 20 else 12).toLong() and 0xFFFFFFFFL
            val kind = find(ch, t, "mdia", "hdlr")?.let { h -> bytes(ch, h.body + 8, 4).let { String(it.array(), Charsets.ISO_8859_1) } }
            // The other referenced track, if any, holds chapter pictures.
            id in ids && (kind == "text" || kind == "sbtl")
        } ?: return emptyList()

        val mdhd = full(ch, find(ch, text, "mdia", "mdhd") ?: return emptyList())
        val scale = mdhd.getInt(if (mdhd.get(0).toInt() == 1) 20 else 12).toLong() and 0xFFFFFFFFL
        val stbl = find(ch, text, "mdia", "minf", "stbl") ?: return emptyList()
        fun table(name: String) = find(ch, stbl, name)?.let { full(ch, it).apply { position(4) } }

        val sizes = table("stsz")!!.let { b ->
            val same = b.int
            val n = b.int
            require(n in 0..MAX_CHAPTERS)
            IntArray(n) { if (same != 0) same else b.int }
        }
        val starts = LongArray(sizes.size)
        table("stts")!!.let { b ->
            var time = 0L
            var k = 0
            repeat(b.int) {
                val count = b.int
                val delta = b.u32()
                repeat(count) { if (k < starts.size) { starts[k++] = time; time += delta } }
            }
        }
        val chunks = table("stco")?.let { b -> LongArray(b.int) { b.u32() } } ?: table("co64")!!.let { b -> LongArray(b.int) { b.long } }
        val perChunk = IntArray(chunks.size)
        table("stsc")!!.let { b ->
            val runs = List(b.int) { Pair(b.int, b.int).also { b.int } }
            runs.forEachIndexed { i, (first, n) ->
                for (c in first - 1 until (runs.getOrNull(i + 1)?.first?.minus(1) ?: chunks.size)) perChunk[c] = n
            }
        }
        val out = ArrayList<Pair<Long, String>>(sizes.size)
        var k = 0
        for (c in chunks.indices) {
            var pos = chunks[c]
            repeat(perChunk[c]) {
                if (k >= sizes.size) return@repeat
                out += (starts[k] * 1000 / scale) to sampleText(ch, pos, sizes[k])
                pos += sizes[k]
                k++
            }
        }
        return out
    }

    private fun sampleText(ch: FileChannel, pos: Long, size: Int): String {
        if (size < 2) return ""
        val b = bytes(ch, pos, size)
        val n = (b.short.toInt() and 0xFFFF).coerceAtMost(size - 2)
        val raw = ByteArray(n).also { b.get(it) }
        val utf16 = n >= 2 && ((raw[0] == 0xFE.toByte() && raw[1] == 0xFF.toByte()) || (raw[0] == 0xFF.toByte() && raw[1] == 0xFE.toByte()))
        return String(raw, if (utf16) Charsets.UTF_16 else Charsets.UTF_8)
    }

    private const val MAX_READ = 8_000_000
    private const val MAX_CHAPTERS = 20_000
}
