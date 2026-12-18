package com.bambook.app.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

enum class AppLang { AR, EN }

/** Very small i18n helper: every UI string is written inline in both languages. */
class Strings(val lang: AppLang) {
    val isAr get() = lang == AppLang.AR
    fun t(ar: String, en: String) = if (isAr) ar else en
    fun part(i: Int) = t("الجزء $i", "Part $i")
    fun books(n: Int) = t(
        when {
            n == 1 -> "كتاب واحد"
            n == 2 -> "كتابين"
            n % 100 in 3..10 -> "$n كتب"
            else -> "$n كتاب"
        },
        if (n == 1) "1 book" else "$n books",
    )
}

val LocalStrings = staticCompositionLocalOf { Strings(AppLang.AR) }

@Composable
@ReadOnlyComposable
fun tr(ar: String, en: String): String = LocalStrings.current.t(ar, en)
