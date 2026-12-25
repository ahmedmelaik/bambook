package com.bambook.app.formats

import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.CRC32
import java.util.zip.ZipInputStream

/**
 * Unpacks EPUB and CBZ files. Reads by the list at the end of the zip, not from start to end: some makers mark empty
 * folders and files as compressed, and [ZipInputStream] then takes the next entry for their content and gives up on
 * the whole book ("invalid stored block lengths").
 */
internal object BookZip {
    private val PICTURES = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "avif", "heic")

    /**
     * Writes each entry to the file [target] gives for its name (null skips it) and returns the files that are damaged.
     * A damaged picture keeps the part that could be read; any other damaged file is removed.
     */
    fun extract(input: InputStream, dir: File, target: (String) -> File?): Set<File> {
        dir.mkdirs()
        val copy = File.createTempFile("book", ".zip", dir)
        try {
            input.use { i -> copy.outputStream().use { i.copyTo(it) } }
            copy.inputStream().channel.use { channel ->
                val zip = try {
                    ZipFile.builder().setSeekableByteChannel(channel).setIgnoreLocalFileHeader(true).get()
                } catch (e: IOException) {
                    null
                }
                if (zip != null) return zip.use { byList(it, target) }
            }
            inOrder(copy, target)
            return emptySet()
        } finally {
            copy.delete()
        }
    }

    private fun byList(zip: ZipFile, target: (String) -> File?): Set<File> {
        val damaged = mutableSetOf<File>()
        var whole = 0
        for (e in zip.entries) {
            if (e.isDirectory) continue
            val out = target(e.name) ?: continue
            if (e.generalPurposeBit.usesEncryption()) throw UnsupportedBookException("هذا الملف محمي بكلمة مرور", "This file is password protected")
            out.parentFile?.mkdirs()
            if (write(zip, e, out)) { damaged -= out; whole++ } else {
                damaged += out
                if (out.extension.lowercase() !in PICTURES || out.length() == 0L) out.delete()
            }
        }
        if (whole == 0 && damaged.isNotEmpty()) throw broken()
        return damaged
    }

    /** False when the entry cannot be read to its end. Trouble writing, such as a full phone, is thrown. */
    private fun write(zip: ZipFile, e: ZipArchiveEntry, out: File): Boolean = out.outputStream().use { o ->
        if (e.size == 0L) return true
        val crc = CRC32()
        val buffer = ByteArray(32 * 1024)
        val content = try { zip.getInputStream(e) } catch (_: IOException) { null } ?: return false
        content.use {
            while (true) {
                val n = try { it.read(buffer) } catch (_: IOException) { return false }
                if (n < 0) break
                crc.update(buffer, 0, n)
                o.write(buffer, 0, n)
            }
        }
        crc.value == e.crc
    }

    /** The list is missing, as in a download that stopped early: only a file that still reads to its end is a whole book. */
    private fun inOrder(file: File, target: (String) -> File?) {
        ZipInputStream(file.inputStream().buffered()).use { zis ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val e = reading { zis.nextEntry } ?: break
                val out = (if (e.isDirectory) null else target(e.name)) ?: continue
                out.parentFile?.mkdirs()
                out.outputStream().use { o ->
                    while (true) {
                        val n = reading { zis.read(buffer) }
                        if (n < 0) break
                        o.write(buffer, 0, n)
                    }
                }
            }
        }
    }

    private inline fun <T> reading(block: () -> T): T = try { block() } catch (_: IOException) { throw broken() }

    private fun broken() = UnsupportedBookException("ملف الكتاب تالف أو لم يكتمل تنزيله. نزّله من جديد ثم أضفه.", "This book file is damaged or its download did not finish. Download it again, then add it.")
}
