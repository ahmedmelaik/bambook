package com.bambook.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.bambook.app.R
import com.bambook.app.ui.i18n.AppLang

data class Palette(
    val cream: Color, val creamDeep: Color, val paper: Color, val forest: Color, val forestSoft: Color, val forestTint: Color,
    val coral: Color, val coralSoft: Color, val ink: Color, val muted: Color, val stroke: Color, val glass: Color, val dark: Boolean,
)

val LightPalette = Palette(
    cream = Color(0xFFF4EFE7), creamDeep = Color(0xFFEAE2D5), paper = Color(0xFFFBF8F3), forest = Color(0xFF17352A),
    forestSoft = Color(0xFF24503F), forestTint = Color(0xFFDCE7DF), coral = Color(0xFFF06A4A), coralSoft = Color(0xFFFCE1D8),
    ink = Color(0xFF1C2621), muted = Color(0xFF8A8E86), stroke = Color(0xFFE6DDCF), glass = Color(0xCCFFFFFF), dark = false,
)

val DarkPalette = Palette(
    cream = Color(0xFF0F1512), creamDeep = Color(0xFF222B26), paper = Color(0xFF19211D), forest = Color(0xFF1F4536),
    forestSoft = Color(0xFF2C5E4A), forestTint = Color(0xFF16261F), coral = Color(0xFFF2775A), coralSoft = Color(0xFF3B241D),
    ink = Color(0xFFECE6DC), muted = Color(0xFF8F988F), stroke = Color(0xFF2B3530), glass = Color(0xE61B2420), dark = true,
)

/** Palette taken from the reference design: warm cream, deep forest green, coral accents. Switches for dark mode. */
object Bam {
    var palette by mutableStateOf(LightPalette)
    val Cream get() = palette.cream
    val CreamDeep get() = palette.creamDeep
    val Paper get() = palette.paper
    val Forest get() = palette.forest
    val ForestSoft get() = palette.forestSoft
    val ForestTint get() = palette.forestTint
    val Coral get() = palette.coral
    val CoralSoft get() = palette.coralSoft
    val Ink get() = palette.ink
    val Muted get() = palette.muted
    val Stroke get() = palette.stroke
    val Glass get() = palette.glass
    /** Text/icons drawn on the dark green surfaces, same in both modes. */
    val OnDark = Color(0xFFF4EFE7)
    /** Strong "ink capsule" accent from the new design: near-black in light mode, cream in dark mode. */
    val Accent get() = if (palette.dark) OnDark else Color(0xFF1B1F1C)
    val OnAccent get() = if (palette.dark) Color(0xFF1B1F1C) else Color.White
}

@OptIn(ExperimentalTextApi::class)
private fun kufi(w: Int) = Font(
    R.font.noto_kufi_arabic, FontWeight(w),
    variationSettings = FontVariation.Settings(FontVariation.weight(w)),
)

/** User's favourite fonts: Noto Kufi Arabic for Arabic, Ubuntu for English. */
val KufiFamily = FontFamily(kufi(300), kufi(400), kufi(500), kufi(600), kufi(700))
val UbuntuFamily = FontFamily(
    Font(R.font.ubuntu_regular, FontWeight.Normal),
    Font(R.font.ubuntu_medium, FontWeight.Medium),
    Font(R.font.ubuntu_medium, FontWeight.SemiBold),
    Font(R.font.ubuntu_bold, FontWeight.Bold),
)

/** Kept for call sites that want the "display" family; follows the UI language. */
var SerifDisplay: FontFamily = KufiFamily
    private set

private fun typography(f: FontFamily, ar: Boolean): Typography {
    // Kufi has tall Arabic glyphs, so give it a little more line height.
    val lh = if (ar) 1.12f else 1f
    return Typography(
        displaySmall = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = (42 * lh).sp),
        headlineMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = (36 * lh).sp),
        headlineSmall = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = (30 * lh).sp),
        titleLarge = TextStyle(fontFamily = f, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = (27 * lh).sp),
        titleMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = (23 * lh).sp),
        titleSmall = TextStyle(fontFamily = f, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = (20 * lh).sp),
        bodyLarge = TextStyle(fontFamily = f, fontSize = 15.sp, lineHeight = (24 * lh).sp),
        bodyMedium = TextStyle(fontFamily = f, fontSize = 13.sp, lineHeight = (21 * lh).sp),
        bodySmall = TextStyle(fontFamily = f, fontSize = 11.sp, lineHeight = (17 * lh).sp),
        labelLarge = TextStyle(fontFamily = f, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = (19 * lh).sp),
        labelMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = (17 * lh).sp),
        labelSmall = TextStyle(fontFamily = f, fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = (15 * lh).sp),
    )
}

@Composable
fun BambookTheme(lang: AppLang = AppLang.AR, dark: Boolean = false, content: @Composable () -> Unit) {
    Bam.palette = if (dark) DarkPalette else LightPalette
    val family = if (lang == AppLang.AR) KufiFamily else UbuntuFamily
    SerifDisplay = family
    MaterialTheme(
        colorScheme = (if (dark) androidx.compose.material3.darkColorScheme() else lightColorScheme()).copy(
            primary = Bam.Forest,
            onPrimary = Bam.OnDark,
            primaryContainer = Bam.ForestTint,
            onPrimaryContainer = Bam.Forest,
            secondary = Bam.Coral,
            onSecondary = Color.White,
            secondaryContainer = Bam.CoralSoft,
            onSecondaryContainer = Bam.Ink,
            background = Bam.Cream,
            onBackground = Bam.Ink,
            surface = Bam.Paper,
            onSurface = Bam.Ink,
            surfaceVariant = Bam.CreamDeep,
            onSurfaceVariant = Bam.Muted,
            surfaceContainer = Bam.Paper,
            surfaceContainerHigh = Bam.Paper,
            surfaceContainerHighest = Bam.CreamDeep,
            surfaceContainerLow = Bam.Paper,
            outline = Bam.Stroke,
            outlineVariant = Bam.Stroke,
        ),
        typography = typography(family, lang == AppLang.AR),
        content = content,
    )
}
