package com.bambook.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Palette taken from the reference design: warm cream, deep forest green, coral accents. */
object Bam {
    val Cream = Color(0xFFF4EFE7)
    val CreamDeep = Color(0xFFEAE2D5)
    val Paper = Color(0xFFFBF8F3)
    val Forest = Color(0xFF17352A)
    val ForestSoft = Color(0xFF24503F)
    val ForestTint = Color(0xFFDCE7DF)
    val Coral = Color(0xFFF06A4A)
    val CoralSoft = Color(0xFFFCE1D8)
    val Ink = Color(0xFF1C2621)
    val Muted = Color(0xFF8A8E86)
    val Stroke = Color(0xFFE6DDCF)
    val Glass = Color(0xCCFFFFFF)
}

val SerifDisplay = FontFamily.Serif

private val Type = Typography(
    displaySmall = TextStyle(fontFamily = SerifDisplay, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 40.sp, color = Bam.Ink),
    headlineMedium = TextStyle(fontFamily = SerifDisplay, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = SerifDisplay, fontWeight = FontWeight.SemiBold, fontSize = 23.sp, lineHeight = 29.sp),
    titleLarge = TextStyle(fontFamily = SerifDisplay, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp),
)

@Composable
fun BambookTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Bam.Forest,
            onPrimary = Bam.Cream,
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
            outline = Bam.Stroke,
            outlineVariant = Bam.Stroke,
        ),
        typography = Type,
        content = content,
    )
}
