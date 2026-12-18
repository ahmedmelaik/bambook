package com.bambook.app.formats

import com.github.junrar.Archive
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

object ComicExtractor {
    private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "avif", "heic")

    private fun isImage(name: String) = name.substringAfterLast('.', "").lowercase() in IMAGE_EXT &&
        !name.substringAfterLast('/').startsWith(".") && !name.contains("__MACOSX")

    private fun target(dir: File, name: String) = File(dir, name.replace('\\', '/').replace('/', '_'))

    /** Extract all images and return them in reading order. */
    fun extract(format: BookFormat, open: () -> InputStream, localFile: () -> File, dir: File): List<File> {
        dir.mkdirs()
        when (format) {
            BookFormat.CBR -> extractRar(open, dir)
            BookFormat.CB7 -> extract7z(localFile(), dir)
            BookFormat.CBT -> TarArchiveInputStream(open().buffered()).use { tar ->
                while (true) {
                    val e = tar.nextEntry ?: break
                    if (!e.isDirectory && isImage(e.name)) target(dir, e.name).outputStream().use { tar.copyTo(it) }
                }
            }
            else -> ZipInputStream(open().buffered()).use { zis ->
                while (true) {
                    val e = zis.nextEntry ?: break
                    if (!e.isDirectory && isImage(e.name)) target(dir, e.name).outputStream().use { zis.copyTo(it) }
                }
            }
        }
        val pages = list(dir)
        if (pages.isEmpty()) throw UnsupportedBookException("لا توجد صور داخل ملف الكوميكس", "No images found in this comic")
        return pages
    }

    fun list(dir: File): List<File> =
        dir.listFiles().orEmpty().filter { it.isFile && isImage(it.name) }.sortedWith { a, b -> naturalCompare(a.name, b.name) }

    private fun extractRar(open: () -> InputStream, dir: File) {
        try {
            Archive(open()).use { arch ->
                if (arch.isEncrypted) throw UnsupportedBookException("ملف RAR محمي بكلمة مرور", "This RAR file is password protected")
                var fh = arch.nextFileHeader()
                while (fh != null) {
                    if (!fh.isDirectory && isImage(fh.fileName)) {
                        target(dir, fh.fileName).outputStream().use { arch.extractFile(fh, it) }
                    }
                    fh = arch.nextFileHeader()
                }
            }
        } catch (e: com.github.junrar.exception.UnsupportedRarV5Exception) {
            throw UnsupportedBookException("هذا الملف بصيغة RAR5 وهي غير مدعومة بعد. حوّله إلى CBZ.", "RAR5 archives are not supported yet. Convert it to CBZ.")
        }
    }

    @Suppress("DEPRECATION")
    private fun extract7z(file: File, dir: File) {
        SevenZFile(file).use { sz ->
            for (e in sz.entries) {
                if (!e.isDirectory && isImage(e.name)) {
                    sz.getInputStream(e).use { input -> target(dir, e.name).outputStream().use { input.copyTo(it) } }
                }
            }
        }
    }

    /** "page2" < "page10" */
    fun naturalCompare(a: String, b: String): Int {
        var i = 0; var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]; val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var ei = i; while (ei < a.length && a[ei].isDigit()) ei++
                var ej = j; while (ej < b.length && b[ej].isDigit()) ej++
                val na = a.substring(i, ei).trimStart('0'); val nb = b.substring(j, ej).trimStart('0')
                if (na.length != nb.length) return na.length - nb.length
                val c = na.compareTo(nb); if (c != 0) return c
                i = ei; j = ej
            } else {
                val c = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (c != 0) return c
                i++; j++
            }
        }
        return (a.length - i) - (b.length - j)
    }
}
