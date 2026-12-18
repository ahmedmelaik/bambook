package com.bambook.app.data

import android.content.Context
import android.net.Uri
import com.bambook.app.ui.i18n.AppLang
import com.bambook.app.ui.theme.AppStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

class AppSettings(private val context: Context) {
    private val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    private val _lang = MutableStateFlow(
        prefs.getString("lang", null)?.let { runCatching { AppLang.valueOf(it) }.getOrNull() } ?: AppLang.AR,
    )
    val lang: StateFlow<AppLang> = _lang

    fun setLang(l: AppLang) {
        prefs.edit().putString("lang", l.name).apply()
        _lang.value = l
    }

    /** "system", "light" or "dark". */
    private val _theme = MutableStateFlow(prefs.getString("themeMode", "system")!!)
    val themeMode: StateFlow<String> = _theme
    fun setThemeMode(m: String) {
        prefs.edit().putString("themeMode", m).apply()
        _theme.value = m
    }

    /** Soft or matte look. */
    private val _style = MutableStateFlow(
        prefs.getString("style", null)?.let { runCatching { AppStyle.valueOf(it) }.getOrNull() } ?: AppStyle.SOFT,
    )
    val style: StateFlow<AppStyle> = _style
    fun setStyle(st: AppStyle) {
        prefs.edit().putString("style", st.name).apply()
        _style.value = st
    }

    // ---- user fonts for the reader
    val fontsDir: File get() = File(context.filesDir, "fonts").apply { mkdirs() }

    private val _fonts = MutableStateFlow(listUserFonts())
    val userFonts: StateFlow<List<File>> = _fonts

    private fun listUserFonts() = fontsDir.listFiles().orEmpty()
        .filter { it.extension.lowercase() in FONT_EXT }.sortedBy { it.name.lowercase() }

    /** Copies a font file the user picked. Returns false when it isn't a font. */
    fun importFont(uri: Uri, displayName: String): Boolean {
        val ext = displayName.substringAfterLast('.', "").lowercase()
        if (ext !in FONT_EXT) return false
        val safe = displayName.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_")
        val out = File(fontsDir, safe)
        context.contentResolver.openInputStream(uri)?.use { i -> out.outputStream().use { i.copyTo(it) } } ?: return false
        _fonts.value = listUserFonts()
        return true
    }

    fun deleteFont(f: File) {
        f.delete()
        _fonts.value = listUserFonts()
    }

    companion object {
        val FONT_EXT = setOf("ttf", "otf", "woff", "woff2")
    }
}
