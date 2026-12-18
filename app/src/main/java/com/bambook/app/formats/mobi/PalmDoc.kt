package com.bambook.app.formats.mobi

import java.io.ByteArrayOutputStream

internal object PalmDoc {
    fun decompress(src: ByteArray, len: Int = src.size, out: ByteArrayOutputStream) {
        // Work in a local growable buffer so back references are cheap.
        val o = GrowBuf(len * 2 + 16)
        var i = 0
        while (i < len) {
            val c = src[i++].toInt() and 0xFF
            when {
                c in 1..8 -> {
                    var k = 0
                    while (k < c && i < len) { o.add(src[i++]); k++ }
                }
                c < 0x80 -> o.add(c.toByte())
                c >= 0xC0 -> { o.add(' '.code.toByte()); o.add((c xor 0x80).toByte()) }
                else -> {
                    if (i >= len) break
                    val c2 = src[i++].toInt() and 0xFF
                    val m = (c shl 8) or c2
                    val dist = (m shr 3) and 0x7FF
                    val n = (m and 7) + 3
                    if (dist == 0 || dist > o.size) continue
                    for (k in 0 until n) o.add(o.get(o.size - dist))
                }
            }
        }
        out.write(o.data, 0, o.size)
    }

    private class GrowBuf(cap: Int) {
        var data = ByteArray(cap.coerceAtLeast(16))
        var size = 0
        fun add(b: Byte) {
            if (size == data.size) data = data.copyOf(data.size * 2)
            data[size++] = b
        }
        fun get(i: Int) = data[i]
    }
}

/** HUFF/CDIC decompression used by some Mobipocket / Kindle books. */
internal class HuffCdic(huff: ByteArray, cdics: List<ByteArray>) {
    private val d1Len = IntArray(256)
    private val d1Term = BooleanArray(256)
    private val d1Max = LongArray(256)
    private val minCode = LongArray(33)
    private val maxCode = LongArray(33)
    private val dict = ArrayList<ByteArray?>()
    private val dictDone = ArrayList<Boolean>()

    init {
        if (!(huff.size > 16 && String(huff, 0, 4, Charsets.ISO_8859_1) == "HUFF")) {
            throw IllegalArgumentException("Bad HUFF record")
        }
        val off1 = u32(huff, 8).toInt()
        val off2 = u32(huff, 12).toInt()
        for (i in 0 until 256) {
            val v = u32(huff, off1 + 4 * i)
            val codeLen = (v and 0x1F).toInt()
            d1Len[i] = codeLen
            d1Term[i] = (v and 0x80L) != 0L
            val max = v ushr 8
            d1Max[i] = ((max + 1) shl (32 - codeLen)) - 1
        }
        minCode[0] = 0
        maxCode[0] = (1L shl 32) - 1
        for (codeLen in 1..32) {
            val mn = u32(huff, off2 + (codeLen - 1) * 8)
            val mx = u32(huff, off2 + (codeLen - 1) * 8 + 4)
            minCode[codeLen] = mn shl (32 - codeLen)
            maxCode[codeLen] = ((mx + 1) shl (32 - codeLen)) - 1
        }
        for (cdic in cdics) {
            if (String(cdic, 0, 4, Charsets.ISO_8859_1) != "CDIC") continue
            val phrases = u32(cdic, 8).toInt()
            val bits = u32(cdic, 12).toInt()
            val n = minOf(1 shl bits, phrases - dict.size)
            for (j in 0 until n) {
                val off = u16(cdic, 16 + 2 * j)
                val blen = u16(cdic, 16 + off)
                val s = 18 + off
                val e = (s + (blen and 0x7FFF)).coerceAtMost(cdic.size)
                dict.add(cdic.copyOfRange(s, e))
                dictDone.add((blen and 0x8000) != 0)
            }
        }
    }

    fun unpack(data: ByteArray, out: ByteArrayOutputStream, depth: Int = 0) {
        if (depth > 32) return
        var bitsLeft = data.size.toLong() * 8
        val p = data.copyOf(data.size + 8)
        var pos = 0
        var x = u64(p, pos)
        var n = 32
        while (true) {
            if (n <= 0) {
                pos += 4
                if (pos + 8 > p.size) break
                x = u64(p, pos)
                n += 32
            }
            val code = (x ushr n) and 0xFFFFFFFFL
            val idx = (code ushr 24).toInt()
            var codeLen = d1Len[idx]
            var max = d1Max[idx]
            if (!d1Term[idx]) {
                while (codeLen < 32 && code < minCode[codeLen]) codeLen++
                max = maxCode[codeLen]
            }
            if (codeLen == 0) break
            n -= codeLen
            bitsLeft -= codeLen
            if (bitsLeft < 0) break
            val r = ((max - code) ushr (32 - codeLen)).toInt()
            if (r < 0 || r >= dict.size) break
            var slice = dict[r] ?: break
            if (!dictDone[r]) {
                dict[r] = null
                val sub = ByteArrayOutputStream()
                unpack(slice, sub, depth + 1)
                slice = sub.toByteArray()
                dict[r] = slice
                dictDone[r] = true
            }
            out.write(slice)
        }
    }

    companion object {
        fun u16(b: ByteArray, o: Int) = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
        fun u32(b: ByteArray, o: Int): Long =
            ((b[o].toLong() and 0xFF) shl 24) or ((b[o + 1].toLong() and 0xFF) shl 16) or
                ((b[o + 2].toLong() and 0xFF) shl 8) or (b[o + 3].toLong() and 0xFF)
        fun u64(b: ByteArray, o: Int): Long = (u32(b, o) shl 32) or u32(b, o + 4)
    }
}
