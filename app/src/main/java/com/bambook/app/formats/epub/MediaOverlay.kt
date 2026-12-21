package com.bambook.app.formats.epub

import com.bambook.app.formats.Xml
import com.bambook.app.formats.attr
import com.bambook.app.formats.childElements
import com.bambook.app.formats.descendants
import com.bambook.app.formats.first
import java.io.File
import java.net.URLDecoder

/** One spoken piece of an EPUB 3 read-aloud book: the element [id] of chapter [chapter] is heard in [audio] from [begin] to [end] ms. */
data class Clip(val chapter: Int, val id: String, val audio: File, val begin: Long, val end: Long)

/**
 * Reads the EPUB 3 Media Overlays (SMIL files) of an unzipped book, in reading order.
 * Plain JVM code, so it can be tested without Android.
 */
object MediaOverlay {
    /** [epub] is the unzipped book, [chapters] its chapter files in reading order. Empty when the book has no narration. */
    fun read(epub: File, chapters: List<File>): List<Clip> {
        val opfFile = File(epub, "META-INF/container.xml").takeIf { it.exists() }
            ?.let { runCatching { Xml.parse(it).documentElement.first("rootfile")?.attr("full-path") }.getOrNull() }
            ?.let { File(epub, decode(it)) }?.takeIf { it.exists() }
            ?: epub.walkTopDown().firstOrNull { it.extension.equals("opf", true) } ?: return emptyList()
        val opf = runCatching { Xml.parse(opfFile).documentElement }.getOrNull() ?: return emptyList()
        val items = opf.first("manifest")?.childElements("item").orEmpty()
        val byId = items.associateBy { it.attr("id").orEmpty() }
        val index = chapters.mapIndexed { i, f -> f.canonicalPath to i }.toMap()
        val out = ArrayList<Clip>()
        // The SMIL files, in the order of the chapters they narrate.
        val smils = items.mapNotNull { item ->
            val smil = item.attr("media-overlay")?.let { byId[it] } ?: return@mapNotNull null
            val ch = index[File(opfFile.parentFile, decode(item.attr("href").orEmpty())).canonicalPath] ?: return@mapNotNull null
            ch to File(opfFile.parentFile, decode(smil.attr("href").orEmpty()))
        }.sortedBy { it.first }.map { it.second }.distinct()
        for (smil in smils) {
            val doc = runCatching { Xml.parse(smil).documentElement }.getOrNull() ?: continue
            for (par in doc.descendants("par")) {
                val text = par.first("text")?.attr("src") ?: continue
                val audio = par.first("audio") ?: continue
                val file = File(smil.parentFile, decode(text.substringBefore('#')))
                val ch = index[file.canonicalPath] ?: continue
                val id = text.substringAfter('#', "")
                if (id.isEmpty()) continue
                val sound = File(smil.parentFile, decode(audio.attr("src").orEmpty())).takeIf { it.isFile } ?: continue
                val begin = clock(audio.attr("clipBegin")) ?: 0L
                val end = clock(audio.attr("clipEnd")) ?: Long.MAX_VALUE
                if (end > begin) out += Clip(ch, id, sound, begin, end)
            }
        }
        return out
    }

    /** SMIL clock values: "1:02:03.5", "02:03", "12.5s", "500ms", "1.5min", "2h", "7". */
    fun clock(v: String?): Long? {
        val s = v?.trim()?.ifEmpty { null } ?: return null
        fun n(x: String) = x.toDoubleOrNull()
        val ms = when {
            ':' in s -> s.split(':').let { p -> if (p.any { n(it) == null }) null else p.fold(0.0) { a, x -> a * 60 + n(x)!! } * 1000 }
            s.endsWith("ms") -> n(s.dropLast(2))
            s.endsWith("min") -> n(s.dropLast(3))?.times(60_000)
            s.endsWith("h") -> n(s.dropLast(1))?.times(3_600_000)
            s.endsWith("s") -> n(s.dropLast(1))?.times(1000)
            else -> n(s)?.times(1000)
        } ?: return null
        return ms.toLong()
    }

    private fun decode(s: String) = runCatching { URLDecoder.decode(s.replace("+", "%2B"), "UTF-8") }.getOrDefault(s)
}
