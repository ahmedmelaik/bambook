package com.bambook.app.data

import android.content.Context
import android.net.Uri
import com.bambook.app.Edition
import com.bambook.app.ui.i18n.AppLang
import com.bambook.app.ui.theme.AppStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

class AppSettings(private val context: Context) {
    private val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    /** A new install starts in English. A phone from before languages were saved was reading Arabic, and goes on so. */
    private val _lang = MutableStateFlow(
        prefs.getString("lang", null)?.let { runCatching { AppLang.valueOf(it) }.getOrNull() }
            ?: (if (prefs.getBoolean("welcomed", false) || context.getDatabasePath("bambook.db").exists()) AppLang.AR else AppLang.EN)
                .also { prefs.edit().putString("lang", it.name).apply() },
    )
    val lang: StateFlow<AppLang> = _lang

    fun setLang(l: AppLang) {
        prefs.edit().putString("lang", l.name).apply()
        _lang.value = l
    }

    /** The reader's name for the greeting on the home screen; may be empty. */
    private val _userName = MutableStateFlow(prefs.getString("userName", "")!!)
    val userName: StateFlow<String> = _userName
    fun setUserName(n: String) {
        val clean = n.trim().take(MAX_NAME)
        prefs.edit().putString("userName", clean).apply()
        _userName.value = clean
    }

    /** False until a new install has been through the welcome pages. A phone that already has the library skips them. */
    private val _welcomed = MutableStateFlow(
        if (prefs.contains("welcomed")) prefs.getBoolean("welcomed", true)
        else context.getDatabasePath("bambook.db").exists().also { prefs.edit().putBoolean("welcomed", it).apply() },
    )
    val welcomed: StateFlow<Boolean> = _welcomed
    fun finishWelcome() {
        prefs.edit().putBoolean("welcomed", true).apply()
        _welcomed.value = true
    }

    /** "system", "light" or "dark". */
    private val _theme = MutableStateFlow(prefs.getString("themeMode", "system")!!)
    val themeMode: StateFlow<String> = _theme
    fun setThemeMode(m: String) {
        prefs.edit().putString("themeMode", m).apply()
        _theme.value = m
    }

    /** The whole app in shades of grey. Only the personal edition has it. */
    private val _paper = MutableStateFlow(readPaper())
    val paper: StateFlow<Boolean> = _paper
    private fun readPaper() = Edition.PERSONAL && prefs.getBoolean("paper", false)
    fun setPaper(v: Boolean) {
        prefs.edit().putBoolean("paper", v).apply()
        _paper.value = Edition.PERSONAL && v
    }

    /** Soft or matte look. */
    /** Touching a book opens its page (false) or goes straight to reading (true). */
    private val _openDirect = MutableStateFlow(prefs.getBoolean("openDirect", false))
    val openDirect: StateFlow<Boolean> = _openDirect
    fun setOpenDirect(v: Boolean) {
        _openDirect.value = v
        prefs.edit().putBoolean("openDirect", v).apply()
    }

    /** How pages turn in paged reading: "slide", "page", "fade" or "none". */
    private val _turn = MutableStateFlow(prefs.getString("turn", "slide")!!)
    val turn: StateFlow<String> = _turn
    fun setTurn(v: String) {
        _turn.value = v
        prefs.edit().putString("turn", v).apply()
    }

    /** Library as a grid, a list or shelves. */
    private val _shelves = MutableStateFlow(prefs.getBoolean("shelves", false))
    val shelves: StateFlow<Boolean> = _shelves
    fun setShelves(v: Boolean) {
        _shelves.value = v
        prefs.edit().putBoolean("shelves", v).apply()
    }

    private val _style = MutableStateFlow(
        prefs.getString("style", null)?.let { runCatching { AppStyle.valueOf(it) }.getOrNull() } ?: AppStyle.SOFT,
    )
    val style: StateFlow<AppStyle> = _style
    fun setStyle(st: AppStyle) {
        prefs.edit().putString("style", st.name).apply()
        _style.value = st
    }

    /** Minutes of reading and listening to reach every day. */
    private val _goal = MutableStateFlow(prefs.getInt("goalMin", 20))
    val goalMin: StateFlow<Int> = _goal
    fun setGoal(minutes: Int) {
        _goal.value = minutes.coerceIn(5, 240)
        prefs.edit().putInt("goalMin", _goal.value).apply()
    }

    /** Time of the daily reading reminder in minutes after midnight, -1 when it is off. */
    private val _remind = MutableStateFlow(prefs.getInt("remindAt", -1))
    val remindAt: StateFlow<Int> = _remind
    fun setRemindAt(minute: Int) {
        _remind.value = minute.coerceIn(-1, 24 * 60 - 1)
        prefs.edit().putInt("remindAt", _remind.value).apply()
    }

    /** Read everything again after a backup was restored. */
    fun reload() {
        _lang.value = prefs.getString("lang", null)?.let { runCatching { AppLang.valueOf(it) }.getOrNull() } ?: _lang.value
        _userName.value = prefs.getString("userName", "")!!
        _theme.value = prefs.getString("themeMode", "system")!!
        _paper.value = readPaper()
        _style.value = prefs.getString("style", null)?.let { runCatching { AppStyle.valueOf(it) }.getOrNull() } ?: _style.value
        _goal.value = prefs.getInt("goalMin", 20)
        _openDirect.value = prefs.getBoolean("openDirect", false)
        _turn.value = prefs.getString("turn", "slide")!!
        _shelves.value = prefs.getBoolean("shelves", false)
        _remind.value = prefs.getInt("remindAt", -1)
        com.bambook.app.remind.Reminder.schedule(context, _remind.value)
        _fonts.value = listUserFonts()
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
        const val MAX_NAME = 24
        val FONT_EXT = setOf("ttf", "otf", "woff", "woff2")
    }
}
