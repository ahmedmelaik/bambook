package com.bambook.app.ui.theme

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer

/** What is behind every screen in the glass styles: one calm colour, pale by day and deep by night, with a faint light from the top corner, and nothing else. */
@Composable
fun Backdrop(style: AppStyle, dark: Boolean, modifier: Modifier = Modifier.fillMaxSize()) {
    val aurora = style == AppStyle.AURORA
    // Still, and kept in its own layer: drawn once for the screen's size, never again while you scroll or move.
    Spacer(
        modifier.graphicsLayer().drawWithCache {
            val base = Brush.verticalGradient(
                when {
                    dark -> if (aurora) listOf(Color(0xFF16112F), Color(0xFF0B0A1C)) else listOf(Color(0xFF0C222A), Color(0xFF07141A))
                    aurora -> listOf(Color(0xFFF6F1FC), Color(0xFFEFE9F9))
                    else -> listOf(Color(0xFFF0F8F6), Color(0xFFE6F2EF))
                },
            )
            val tint = when {
                dark -> if (aurora) Color(0xFF3D2670) else Color(0xFF1F5A5A)
                aurora -> Color(0xFFFFE3D0)
                else -> Color(0xFFCDEBE6)
            }
            val light = Brush.radialGradient(
                listOf(tint, tint.copy(alpha = 0.45f), tint.copy(alpha = 0f)), Offset(size.width * if (aurora) 0.8f else 0.2f, -size.height * 0.04f), maxOf(size.width, size.height * 0.5f).coerceAtLeast(1f),
            )
            onDrawBehind {
                drawRect(base)
                drawRect(light)
            }
        },
    )
}
