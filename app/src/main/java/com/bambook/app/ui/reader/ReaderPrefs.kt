package com.bambook.app.ui.reader

import android.content.Context
import androidx.compose.ui.graphics.Color

/** Reading themes; [bgCss] can carry gradients/texture for the "paper" look. */
data class ReaderTheme(
    val id: String,
    val ar: String,
    val en: String,
    val bg: Color,
    val fg: Color,
    val bgCss: String,
    val fgHex: String,
    val dark: Boolean = false,
)

private const val PAPER_NOISE = "url(\"data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='180' height='180'>" +
    "<filter id='n'><feTurbulence type='fractalNoise' baseFrequency='.85' numOctaves='3' stitchTiles='stitch'/>" +
    "<feColorMatrix values='0 0 0 0 .42 0 0 0 0 .33 0 0 0 0 .2 0 0 0 .09 0'/></filter>" +
    "<rect width='100%' height='100%' filter='url(%23n)'/></svg>\")"

val READER_THEMES = listOf(
    ReaderTheme("light", "فاتح", "Light", Color(0xFFFBF8F3), Color(0xFF1C2621), "#FBF8F3", "#1C2621"),
    ReaderTheme(
        "paper", "ورق", "Paper", Color(0xFFF3E7CE), Color(0xFF3B2F22),
        "$PAPER_NOISE, radial-gradient(ellipse at 50% 35%, #F8EFDB 0%, #EEDFBF 70%, #E4D1AA 100%) #F3E7CE", "#3B2F22",
    ),
    ReaderTheme("sepia", "سيبيا", "Sepia", Color(0xFFF1E6D0), Color(0xFF4A3B2A), "#F1E6D0", "#4A3B2A"),
    ReaderTheme("calm", "هادئ", "Calm", Color(0xFFE3EBE4), Color(0xFF23332B), "#E3EBE4", "#23332B"),
    ReaderTheme("mist", "ضباب", "Mist", Color(0xFFE6EAF0), Color(0xFF26303D), "#E6EAF0", "#26303D"),
    ReaderTheme("dusk", "غروب", "Dusk", Color(0xFF2B2622), Color(0xFFE4D6C3), "#2B2622", "#E4D6C3", dark = true),
    ReaderTheme("night", "ليلي", "Night", Color(0xFF141A17), Color(0xFFCFC9BE), "#141A17", "#CFC9BE", dark = true),
    ReaderTheme("black", "أسود", "Black", Color(0xFF000000), Color(0xFFA9A398), "#000000", "#A9A398", dark = true),
)

class ReaderPrefs(context: Context) {
    private val p = context.getSharedPreferences("reader", Context.MODE_PRIVATE)
    var fontSize: Int get() = p.getInt("font", 110); set(v) = p.edit().putInt("font", v).apply()
    var theme: String get() = p.getString("themeId", "paper")!!; set(v) = p.edit().putString("themeId", v).apply()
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
