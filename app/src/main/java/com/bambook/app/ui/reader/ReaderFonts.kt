package com.bambook.app.ui.reader

import android.net.Uri
import java.io.File

/** A font the reader can apply to book text. [url] is null for the book's own or system fonts. */
data class ReaderFont(val id: String, val label: String, val css: String, val url: String?)

object ReaderFonts {
    private fun asset(id: String, label: String, file: String) =
        ReaderFont(id, label, "'bam-$id'", "file:///android_asset/fonts/$file")

    val builtIn = listOf(
        ReaderFont("book", "—", "", null),
        asset("naskh", "Noto Naskh", "NotoNaskhArabic.ttf"),
        asset("amiri", "Amiri أميري", "Amiri-Regular.ttf"),
        asset("kufi", "Noto Kufi كوفي", "NotoKufiArabic.ttf"),
        asset("cairo", "Cairo القاهرة", "Cairo.ttf"),
        asset("tajawal", "Tajawal تجوال", "Tajawal-Regular.ttf"),
        asset("scheherazade", "Scheherazade", "ScheherazadeNew-Regular.ttf"),
        asset("lateef", "Lateef لطيف", "Lateef-Regular.ttf"),
        asset("ubuntu", "Ubuntu", "Ubuntu-Regular.ttf"),
        asset("literata", "Literata", "Literata.ttf"),
        asset("lora", "Lora", "Lora.ttf"),
        ReaderFont("serif", "Serif", "serif", null),
        ReaderFont("sans", "Sans", "sans-serif", null),
    )

    fun user(files: List<File>) = files.map { f ->
        ReaderFont("u:" + f.name, f.nameWithoutExtension, "'bam-u-${f.nameWithoutExtension.hashCode()}'", Uri.fromFile(f).toString())
    }

    fun fontFaceCss(f: ReaderFont): String = if (f.url == null) "" else
        "@font-face{font-family:${f.css};src:url('${f.url}');font-display:block}"
}
