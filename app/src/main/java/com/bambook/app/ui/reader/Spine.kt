package com.bambook.app.ui.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * The fold between two pages side by side: both sheets darken as they bend into the spine, with a thin crease
 * where they meet. It fills the empty gap between the columns only, and lets every touch through.
 */
@Composable
fun Spine(look: PageLook, modifier: Modifier = Modifier) {
    val deep = if (look.dark) 0.55f else 0.2f
    Box(
        modifier.fillMaxHeight().width(80.dp).drawWithCache {
            val shade = Brush.horizontalGradient(
                0f to Color.Transparent,
                0.28f to Color.Black.copy(alpha = deep * 0.14f),
                0.42f to Color.Black.copy(alpha = deep * 0.48f),
                0.5f to Color.Black.copy(alpha = deep),
                0.58f to Color.Black.copy(alpha = deep * 0.48f),
                0.72f to Color.Black.copy(alpha = deep * 0.14f),
                1f to Color.Transparent,
            )
            // On a black page a shadow cannot be seen, so the crease takes the colour of the letters.
            val crease = look.fg.copy(alpha = if (look.dark) 0.3f else 0.28f)
            val line = 1.dp.toPx()
            onDrawBehind {
                drawRect(shade)
                drawRect(crease, Offset((size.width - line) / 2, 0f), Size(line, size.height))
            }
        },
    )
}
