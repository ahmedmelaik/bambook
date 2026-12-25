package com.bambook.app.ui.reader

import android.content.Context
import androidx.compose.ui.graphics.Color

/** Colours of one book page; [bgCss] can carry gradients/texture for the "paper" look. */
class PageLook(val dark: Boolean, back: Long, text: Long, css: String? = null) {
    val bg = Color(back)
    val fg = Color(text)
    val fgHex = hex(text)
    val bgCss = if (css == null) hex(back) else "$css ${hex(back)}"

    private fun hex(c: Long) = "#%06X".format(java.util.Locale.ROOT, c and 0xFFFFFF)
}

/** A reading theme: the same character by [day] and by [night]. */
class ReaderTheme(val id: String, val ar: String, val en: String, val day: PageLook, val night: PageLook) {
    fun look(dark: Boolean) = if (dark) night else day
}

private const val PAPER_NOISE = "url(\"data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='180' height='180'>" +
    "<filter id='n'><feTurbulence type='fractalNoise' baseFrequency='.85' numOctaves='3' stitchTiles='stitch'/>" +
    "<feColorMatrix values='0 0 0 0 .42 0 0 0 0 .33 0 0 0 0 .2 0 0 0 .09 0'/></filter>" +
    "<rect width='100%' height='100%' filter='url(%23n)'/></svg>\")"

private fun day(back: Long, text: Long, css: String? = null) = PageLook(false, back, text, css)
private fun night(back: Long, text: Long, css: String? = null) = PageLook(true, back, text, css)

val READER_THEMES = listOf(
    ReaderTheme("light", "عاجي", "Ivory", day(0xFFFBF8F3, 0xFF1C2621), night(0xFF1D1C1A, 0xFFDAD5CC)),
    ReaderTheme(
        "paper", "ورق", "Paper",
        day(0xFFF3E7CE, 0xFF3B2F22, "$PAPER_NOISE, radial-gradient(ellipse at 50% 35%, #F8EFDB 0%, #EEDFBF 70%, #E4D1AA 100%)"),
        night(0xFF2A241B, 0xFFDCCFB8, "$PAPER_NOISE, radial-gradient(ellipse at 50% 35%, #302920 0%, #282219 70%, #1F1A13 100%)"),
    ),
    ReaderTheme("sepia", "سيبيا", "Sepia", day(0xFFF1E6D0, 0xFF4A3B2A), night(0xFF33281B, 0xFFE2CFAF)),
    ReaderTheme("calm", "هادئ", "Calm", day(0xFFE3EBE4, 0xFF23332B), night(0xFF1C2A22, 0xFFC9D8CD)),
    ReaderTheme("mist", "ضباب", "Mist", day(0xFFE6EAF0, 0xFF26303D), night(0xFF1C2430, 0xFFC8D2DF)),
    ReaderTheme("dusk", "غروب", "Dusk", day(0xFFF9E7DB, 0xFF452B20), night(0xFF2B2622, 0xFFE4D6C3)),
    ReaderTheme("night", "حبر", "Ink", day(0xFFECECE9, 0xFF1A1E1C), night(0xFF141A17, 0xFFCFC9BE)),
    ReaderTheme("black", "صافٍ", "Pure", day(0xFFFFFFFF, 0xFF111111), night(0xFF000000, 0xFFA9A398)),
)

/** When the page of a book is dark. */
enum class PageMode(val id: String, val ar: String, val en: String) {
    AUTO("auto", "مثل التطبيق", "Like the app"), DAY("day", "نهاري", "Day"), NIGHT("night", "ليلي", "Night");

    fun dark(app: Boolean) = when (this) { AUTO -> app; DAY -> false; NIGHT -> true }

    companion object {
        /** Themes that were always dark before v0.26: whoever reads in one keeps a dark page. */
        private val ONCE_DARK = setOf("dusk", "night", "black")
        fun of(saved: String?, theme: String) = entries.firstOrNull { it.id == saved } ?: if (theme in ONCE_DARK) NIGHT else AUTO
    }
}

class ReaderPrefs(context: Context) {
    private val p = context.getSharedPreferences("reader", Context.MODE_PRIVATE)
    var fontSize: Int get() = p.getInt("font", 110); set(v) = p.edit().putInt("font", v).apply()
    var theme: String get() = p.getString("themeId", "paper")!!; set(v) = p.edit().putString("themeId", v).apply()
    var pageMode: PageMode get() = PageMode.of(p.getString("pageMode", null), theme); set(v) = p.edit().putString("pageMode", v.id).apply()

    /** PDF pages with their colours turned over. */
    var pdfNight: Boolean get() = p.getBoolean("pdfNight", false); set(v) = p.edit().putBoolean("pdfNight", v).apply()
    var lineHeight: Float get() = p.getFloat("lh", 1.7f); set(v) = p.edit().putFloat("lh", v).apply()
    var font: String get() = p.getString("fontId", "book")!!; set(v) = p.edit().putString("fontId", v).apply()
    var paged: Boolean get() = p.getBoolean("paged", true); set(v) = p.edit().putBoolean("paged", v).apply()
    var justify: Boolean get() = p.getBoolean("justify", true); set(v) = p.edit().putBoolean("justify", v).apply()
    /** From 0 to 1; below 0 for the phone's own. */
    var brightness: Float get() = p.getFloat("brightness", -1f); set(v) = p.edit().putFloat("brightness", v).apply()
    var keepOn: Boolean get() = p.getBoolean("keepOn", true); set(v) = p.edit().putBoolean("keepOn", v).apply()
    var volumeKeys: Boolean get() = p.getBoolean("volumeKeys", true); set(v) = p.edit().putBoolean("volumeKeys", v).apply()

    /** The reader's own pace, seconds per page, learnt from page turns. */
    var secondsPerPage: Float get() = p.getFloat("perPage", 40f); set(v) = p.edit().putFloat("perPage", v).apply()

    /** Two pages side by side when the screen is wide (landscape, tablets). Takes effect when the book opens. */
    var spread: Boolean get() = p.getBoolean("spread", true); set(v) = p.edit().putBoolean("spread", v).apply()

    /** While any sound of the book plays, the volume keys change the volume instead of the page. */
    var volumeKeysQuiet: Boolean get() = p.getBoolean("volumeKeysQuiet", true); set(v) = p.edit().putBoolean("volumeKeysQuiet", v).apply()
    var warm: Boolean get() = p.getBoolean("warm", false); set(v) = p.edit().putBoolean("warm", v).apply()
    var warmFrom: Int get() = p.getInt("warmFrom", 20); set(v) = p.edit().putInt("warmFrom", v).apply()
    var warmStrength: Float get() = p.getFloat("warmStrength", 0.5f); set(v) = p.edit().putFloat("warmStrength", v).apply()
    var comicRtl: Boolean get() = p.getBoolean("comicRtl", false); set(v) = p.edit().putBoolean("comicRtl", v).apply()
}
