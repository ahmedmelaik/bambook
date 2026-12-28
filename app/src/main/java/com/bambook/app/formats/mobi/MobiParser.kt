package com.bambook.app.formats.mobi

import com.bambook.app.formats.Chapter
import com.bambook.app.formats.ReflowBook
import com.bambook.app.formats.TocEntry
import com.bambook.app.formats.UnsupportedBookException
import com.bambook.app.formats.HtmlUtil
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset

/**
 * Reader for Mobipocket (MOBI / PRC / AZW) and Kindle KF8 (AZW3) files without DRM.
 *
 * KF8 text is stored as skeleton files followed by their fragments; we split the
 * raw markup on each skeleton start which gives one HTML page per book file.
 */
class MobiParser(private val data: ByteArray) {

    private val numRecords = u16(data, 76)
    private val recOffsets = IntArray(numRecords) { u32(data, 78 + it * 8).toInt() }
    private val type = String(data, 60, 8, Charsets.ISO_8859_1)

    private fun record(i: Int): ByteArray {
        if (i < 0 || i >= numRecords) return ByteArray(0)
        val s = recOffsets[i]
        val e = if (i + 1 < numRecords) recOffsets[i + 1] else data.size
        if (s < 0 || e > data.size || s >= e) return ByteArray(0)
        return data.copyOfRange(s, e)
    }

    private class Header(val rec: ByteArray, val base: Int) {
        val compression = u16(rec, 0)
        val textLength = u32(rec, 4)
        val textRecordCount = u16(rec, 8)
        val encryption = u16(rec, 12)
        val hasMobi = rec.size > 20 && String(rec, 16, 4, Charsets.ISO_8859_1) == "MOBI"
        val headerLen = if (hasMobi) u32(rec, 20).toInt() else 0
        val encoding = if (hasMobi) u32(rec, 28).toInt() else 1252
        val version = if (hasMobi && rec.size > 40) u32(rec, 36).toInt() else 0
        val fullName: String = if (hasMobi && rec.size > 92) {
            val off = u32(rec, 84).toInt(); val len = u32(rec, 88).toInt()
            if (off > 0 && off + len <= rec.size) String(rec, off, len, charset(encoding)) else ""
        } else ""
        val firstImage = if (hasMobi && rec.size > 112) u32(rec, 108) else NONE
        val huffOff = if (hasMobi && rec.size > 120) u32(rec, 112) else NONE
        val huffCount = if (hasMobi && rec.size > 120) u32(rec, 116) else 0
        val exthFlags = if (hasMobi && rec.size > 132) u32(rec, 128) else 0
        val extraFlags = if (hasMobi && headerLen >= 0xE4 && rec.size >= 0xF4) u16(rec, 0xF2) else 0
        val fdst = if (hasMobi && headerLen >= 0xE4 && rec.size >= 0xC4) u32(rec, 0xC0) else NONE
        /** First records of the KF8 tables that links need: fragments and skeletons. */
        val fragments = if (hasMobi && rec.size >= 0x100) u32(rec, 0xF8) else NONE
        val skeletons = if (hasMobi && rec.size >= 0x100) u32(rec, 0xFC) else NONE
        val exth: Map<Int, List<ByteArray>> = parseExth()

        private fun parseExth(): Map<Int, List<ByteArray>> {
            val out = HashMap<Int, MutableList<ByteArray>>()
            if (!hasMobi || (exthFlags and 0x40L) == 0L) return out
            var p = 16 + headerLen
            if (p + 12 > rec.size || String(rec, p, 4, Charsets.ISO_8859_1) != "EXTH") return out
            val count = u32(rec, p + 8).toInt()
            p += 12
            repeat(count) {
                if (p + 8 > rec.size) return out
                val t = u32(rec, p).toInt(); val l = u32(rec, p + 4).toInt()
                if (l < 8 || p + l > rec.size) return out
                out.getOrPut(t) { mutableListOf() }.add(rec.copyOfRange(p + 8, p + l))
                p += l
            }
            return out
        }

        fun exthString(t: Int): String? = exth[t]?.firstOrNull()?.let { String(it, charset(encoding)).trim() }
        fun exthInt(t: Int): Long? = exth[t]?.firstOrNull()?.takeIf { it.size >= 4 }?.let { u32(it, 0) }
    }

    data class Meta(val title: String, val author: String, val isKf8: Boolean)

    private val h0 = Header(record(0), 0)
    private val kf8: Header? = run {
        if (h0.version >= 8) return@run h0
        val boundary = h0.exthInt(121)
        if (boundary != null && boundary != NONE && boundary > 0 && boundary < numRecords) {
            val h = Header(record(boundary.toInt()), boundary.toInt())
            if (h.hasMobi) h else null
        } else null
    }
    private val main: Header = kf8 ?: h0

    fun meta(): Meta {
        val title = h0.exthString(503)?.takeIf { it.isNotBlank() }
            ?: h0.fullName.takeIf { it.isNotBlank() }
            ?: String(data, 0, 32, Charsets.ISO_8859_1).trim('\u0000', ' ').replace('_', ' ')
        val author = h0.exth[100]?.joinToString(", ") { String(it, charset(h0.encoding)).trim() } ?: ""
        return Meta(title, author, kf8 != null)
    }

    private fun imageBase(): Long = if (kf8 != null && kf8 !== h0) h0.firstImage else main.firstImage

    /** Extract the book into [dir] and describe it. */
    fun extractTo(dir: File): ReflowBook {
        if (type != "BOOKMOBI" && type != "TEXtREAd") throw UnsupportedBookException("ليس ملف Kindle/MOBI صالحًا", "Not a valid Kindle/MOBI file")
        if (main.encryption != 0) throw UnsupportedBookException("هذا الكتاب محمي بـ DRM ولا يمكن فتحه", "This book is DRM protected and cannot be opened")
        dir.mkdirs()
        val images = extractImages(File(dir, "images"))
        val raw = rawText(main)
        val cs = charset(main.encoding)
        val meta = meta()

        val cover = h0.exthInt(201)?.takeIf { it != NONE }?.let { images[(it + 1).toInt()] }

        val chapters = if (kf8 != null) buildKf8(raw, cs, dir, images) else buildMobi6(raw, cs, dir, images)
        val toc = chapters.mapIndexed { i, c -> TocEntry(c.title, i, null, 0) }
        return ReflowBook(meta.title, meta.author, chapters, toc, cover, rtl = false)
    }

    // ---------------------------------------------------------------- text

    private fun rawText(h: Header): ByteArray {
        val out = ByteArrayOutputStream()
        val huff: HuffCdic? = if (h.compression == 0x4448) {
            val off = h.huffOff + h.base
            val recs = (0 until h.huffCount.toInt()).map { record((off + it).toInt()) }
            HuffCdic(recs.first(), recs.drop(1))
        } else null
        for (i in 1..h.textRecordCount) {
            val rec = record(h.base + i)
            if (rec.isEmpty()) continue
            val size = (rec.size - trailingSize(rec, h.extraFlags)).coerceAtLeast(0)
            when (h.compression) {
                1 -> out.write(rec, 0, size)
                2 -> PalmDoc.decompress(rec, size, out)
                0x4448 -> huff!!.unpack(rec.copyOf(size), out)
                else -> throw UnsupportedBookException("ضغط غير مدعوم في الملف", "Unsupported compression")
            }
        }
        val bytes = out.toByteArray()
        val len = h.textLength.toInt()
        return if (len in 1 until bytes.size) bytes.copyOf(len) else bytes
    }

    private fun trailingSize(rec: ByteArray, flags: Int): Int {
        fun entry(size: Int): Int {
            var bitpos = 0; var result = 0; var s = size
            if (s <= 0) return 0
            while (true) {
                val v = rec[s - 1].toInt() and 0xFF
                result = result or ((v and 0x7F) shl bitpos)
                bitpos += 7; s -= 1
                if ((v and 0x80) != 0 || bitpos >= 28 || s == 0) return result
            }
        }
        var num = 0
        var f = flags shr 1
        while (f != 0) {
            if (f and 1 != 0) num += entry(rec.size - num)
            f = f shr 1
        }
        if (flags and 1 != 0) {
            val idx = rec.size - num - 1
            if (idx >= 0) num += (rec[idx].toInt() and 0x3) + 1
        }
        return num
    }

    // ---------------------------------------------------------------- images

    /** Map of 1-based resource index -> extracted image file. */
    private fun extractImages(dir: File): Map<Int, File> {
        val base = imageBase()
        if (base == NONE || base <= 0) return emptyMap()
        dir.mkdirs()
        val end = if (kf8 != null && kf8 !== h0) kf8.base else numRecords
        val out = HashMap<Int, File>()
        var i = base.toInt()
        while (i < end) {
            val r = record(i)
            val ext = imageExt(r)
            if (ext != null) {
                val idx = i - base.toInt() + 1
                val f = File(dir, "img_$idx.$ext")
                f.writeBytes(r)
                out[idx] = f
            }
            i++
        }
        return out
    }

    private fun imageExt(r: ByteArray): String? = when {
        r.size < 4 -> null
        r[0] == 0xFF.toByte() && r[1] == 0xD8.toByte() -> "jpg"
        r[0] == 0x89.toByte() && r[1] == 'P'.code.toByte() -> "png"
        r[0] == 'G'.code.toByte() && r[1] == 'I'.code.toByte() && r[2] == 'F'.code.toByte() -> "gif"
        r[0] == 'B'.code.toByte() && r[1] == 'M'.code.toByte() -> "bmp"
        else -> null
    }

    // ---------------------------------------------------------------- MOBI 6

    private fun buildMobi6(raw: ByteArray, cs: Charset, dir: File, images: Map<Int, File>): List<Chapter> {
        val targets = FILEPOS.findAll(String(raw, Charsets.ISO_8859_1)).mapNotNull { it.groupValues[1].toIntOrNull() }.toSet()
        var html = String(KindleLinks.plant(raw, targets), cs)
        html = RECINDEX.replace(html) { m ->
            val idx = m.groupValues[2].toInt()
            val f = images[idx]
            if (f != null) "src=\"images/${f.name}\"" else m.value
        }
        html = FILEPOS.replace(html) { m -> m.groupValues[1].toIntOrNull()?.let { " href=\"#${KindleLinks.name(it)}\"" } ?: "" }
        val parts = PAGEBREAK.split(html).map { it.trim() }.filter { HtmlUtil.stripTags(it).isNotBlank() || it.contains("<img", true) }
        val merged = KindleLinks.resolve(mergeSmall(parts.ifEmpty { listOf(html) }))
        return merged.mapIndexed { i, body ->
            val f = File(dir, "chapter_$i.html")
            f.writeText(HtmlUtil.wrap(body, ""), Charsets.UTF_8)
            Chapter(f, HtmlUtil.guessTitle(body) ?: "")
        }
    }

    private fun mergeSmall(parts: List<String>): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        for (p in parts) {
            if (sb.isNotEmpty()) sb.append("<div style=\"page-break-before:always\"></div>")
            sb.append(p)
            if (HtmlUtil.stripTags(sb.toString()).length > 1500 || sb.contains("<img", true)) {
                out += sb.toString(); sb.setLength(0)
            }
        }
        if (sb.isNotEmpty()) out += sb.toString()
        return out
    }

    // ---------------------------------------------------------------- KF8

    private fun buildKf8(raw: ByteArray, cs: Charset, dir: File, images: Map<Int, File>): List<Chapter> {
        val h = kf8!!
        // Split into flows using the FDST table (flow 0 = text, the rest = css/svg).
        val flows = mutableListOf<ByteArray>()
        val fdstIdx = if (h.fdst == NONE) -1 else (h.fdst + h.base).toInt()
        val fdst = if (fdstIdx > 0) record(fdstIdx) else ByteArray(0)
        if (fdst.size > 12 && String(fdst, 0, 4, Charsets.ISO_8859_1) == "FDST") {
            val n = u32(fdst, 8).toInt()
            for (k in 0 until n) {
                val s = u32(fdst, 12 + k * 8).toInt().coerceIn(0, raw.size)
                val e = u32(fdst, 16 + k * 8).toInt().coerceIn(s, raw.size)
                flows += raw.copyOfRange(s, e)
            }
        }
        if (flows.isEmpty()) flows += raw

        val places = runCatching {
            if (h.fragments == NONE || h.skeletons == NONE) null else Kf8Places({ record(it) }, (h.skeletons + h.base).toInt(), (h.fragments + h.base).toInt())
        }.getOrNull()
        fun placeOf(m: MatchResult): Int? = places?.byteOf(base32(m.groupValues[1]), base32(m.groupValues[2]))

        fun fixRefs(s: String): String {
            var t = EMBED.replace(s) { m ->
                val idx = base32(m.groupValues[1])
                images[idx]?.let { "images/${it.name}" } ?: ""
            }
            t = FLOW.replace(t) { m -> "flow_${base32(m.groupValues[1])}.css" }
            t = KPOS.replace(t) { m -> placeOf(m)?.let { "#" + KindleLinks.name(it) } ?: "#" }
            return t
        }

        for (k in 1 until flows.size) {
            val content = String(flows[k], cs)
            File(dir, "flow_$k.css").writeText(fixRefs(content), Charsets.UTF_8)
        }

        val targets = KPOS.findAll(String(flows[0], Charsets.ISO_8859_1)).mapNotNull { placeOf(it) }.toSet()
        val text = fixRefs(String(KindleLinks.plant(flows[0], targets), cs))
        val starts = SKELETON.findAll(text).map { it.range.first }.toMutableList()
        if (starts.isEmpty() || starts[0] != 0) starts.add(0, 0)
        val chunks = starts.distinct().sorted().let { st ->
            st.mapIndexed { i, s -> text.substring(s, if (i + 1 < st.size) st[i + 1] else text.length) }
        }.filter { HtmlUtil.stripTags(it).isNotBlank() || it.contains("<img", true) || it.contains("<svg", true) }.let { KindleLinks.resolve(it) }

        return chunks.mapIndexed { i, chunk ->
            val f = File(dir, "chapter_$i.html")
            val withMeta = if (HEAD.containsMatchIn(chunk)) {
                val m = HEAD.find(chunk)!!
                chunk.replaceRange(m.range, m.value + "<meta charset=\"utf-8\"/>")
            } else HtmlUtil.wrap(chunk, "")
            f.writeText(withMeta, Charsets.UTF_8)
            Chapter(f, HtmlUtil.guessTitle(chunk) ?: "")
        }
    }

    companion object {
        const val NONE = 0xFFFFFFFFL
        private val HEAD = Regex("<head[^>]*>", RegexOption.IGNORE_CASE)
        private val RECINDEX = Regex("""(hi|low)?recindex\s*=\s*["']?0*(\d+)["']?""", RegexOption.IGNORE_CASE)
        private val FILEPOS = Regex("""\s*filepos\s*=\s*["']?(\d+)["']?""", RegexOption.IGNORE_CASE)
        private val PAGEBREAK = Regex("""<mbp:pagebreak\s*/?>""", RegexOption.IGNORE_CASE)
        private val EMBED = Regex("""kindle:embed:([0-9A-Va-v]{4})(\?mime=[^"')\s]*)?""")
        private val FLOW = Regex("""kindle:flow:([0-9A-Va-v]{4})(\?mime=[^"')\s]*)?""")
        private val KPOS = Regex("""kindle:pos:fid:([0-9A-Va-v]{4}):off:([0-9A-Va-v]{10})""")
        private val SKELETON = Regex("""(<\?xml[^>]*>\s*)?(<!DOCTYPE[^>]*>\s*)?<html[\s>]""", RegexOption.IGNORE_CASE)

        fun base32(s: String): Int = s.uppercase().fold(0) { acc, c ->
            acc * 32 + (if (c in '0'..'9') c - '0' else c - 'A' + 10)
        }

        fun charset(code: Int): Charset = if (code == 65001) Charsets.UTF_8 else Charset.forName("windows-1252")

        fun u16(b: ByteArray, o: Int): Int = if (o + 2 > b.size) 0 else HuffCdic.u16(b, o)
        fun u32(b: ByteArray, o: Int): Long = if (o + 4 > b.size) NONE else HuffCdic.u32(b, o)

        fun isMobi(head: ByteArray): Boolean = head.size >= 68 &&
            String(head, 60, 8, Charsets.ISO_8859_1).let { it == "BOOKMOBI" || it == "TEXtREAd" }
    }
}
