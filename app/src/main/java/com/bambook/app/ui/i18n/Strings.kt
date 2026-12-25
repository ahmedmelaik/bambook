package com.bambook.app.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Calendar
import java.util.Locale

/** The app's languages, in the order they are offered. [own] is the language's name in itself. Saved by the entry's name. */
enum class AppLang(val code: String, val own: String, val rtl: Boolean = false) {
    EN("en", "English"),
    AR("ar", "العربية", true),
    FR("fr", "Français"),
    ES("es", "Español"),
    DE("de", "Deutsch"),
    PT("pt", "Português"),
    TR("tr", "Türkçe"),
    ID("id", "Bahasa Indonesia"),
    RU("ru", "Русский"),
    HI("hi", "हिन्दी"),
    UR("ur", "اردو", true),
    FA("fa", "فارسی", true),
    ;

    val locale: Locale get() = Locale(code)
}

/**
 * Very small i18n helper: every UI string is written inline in Arabic and English. The other languages are looked up
 * by the English sentence in [Translations]; a sentence that is missing there stays English.
 */
class Strings(val lang: AppLang) {
    val isAr get() = lang == AppLang.AR
    val isRtl get() = lang.rtl
    val locale: Locale get() = lang.locale
    fun t(ar: String, en: String) = when (lang) {
        AppLang.AR -> ar
        AppLang.EN -> en
        else -> Translations.of(lang).say(en)
    }
    fun greeting(hour: Int, name: String = ""): String {
        val hello = if (hour in 4..11) t("صباح الخير", "Good morning") else if (hour in 12..16) t("مساء الخير", "Good afternoon") else t("مساء الخير", "Good evening")
        return if (name.isBlank()) hello else hello + (if (isRtl) "، " else ", ") + name
    }
    fun part(i: Int) = t("الجزء $i", "Part $i")
    fun books(n: Int) = t(
        when {
            n == 1 -> "كتاب واحد"
            n == 2 -> "كتابان"
            n % 100 in 3..10 -> "$n كتب"
            else -> "$n كتاب"
        },
        if (n == 1) "1 book" else "$n books",
    )
}

fun currentHour(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

val LocalStrings = staticCompositionLocalOf { Strings(AppLang.EN) }

@Composable
@ReadOnlyComposable
fun tr(ar: String, en: String): String = LocalStrings.current.t(ar, en)
