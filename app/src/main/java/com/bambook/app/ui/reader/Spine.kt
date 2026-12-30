package com.bambook.app.ui.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.pow

/**
 * The fold between two pages side by side: both sheets darken as they bend into the spine, with a thin crease
 * where they meet. It fills the empty gap between the columns only, and lets every touch through.
 */
@Composable
fun Spine(look: PageLook, modifier: Modifier = Modifier) {
    val deep = if (look.dark) 0.55f else 0.2f
    // On a black page a shadow cannot be seen, so the crease takes the colour of the letters.
    val crease = look.fg.copy(alpha = if (look.dark) 0.42f else 0.28f)
    Box(
        modifier.fillMaxHeight().width(80.dp).drawWithCache {
            // One plain strip for each pixel: a gradient brush left a stray line at its edge on an emulator.
            val half = size.width / 2
            val shade = List(size.width.toInt()) { x -> Color.Black.copy(alpha = deep * (1f - abs(x + 0.5f - half) / half).coerceIn(0f, 1f).pow(3.5f)) }
            val line = 1.dp.toPx()
            onDrawBehind {
                shade.forEachIndexed { x, c -> if (c.alpha > 0f) drawRect(c, Offset(x.toFloat(), 0f), Size(1f, size.height)) }
                drawRect(crease, Offset(half - line / 2, 0f), Size(line, size.height))
            }
        },
    )
}
