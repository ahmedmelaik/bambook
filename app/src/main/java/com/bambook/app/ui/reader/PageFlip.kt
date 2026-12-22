package com.bambook.app.ui.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale

/** The old page as a picture, turning away; [at] tells two turns apart. */
class Flip(val picture: ImageBitmap, val forward: Boolean, val at: Long)

/**
 * A paper page turn: the old page swings about the book's spine (right edge in Arabic books, left in others)
 * and darkens as it goes, showing the new page under it.
 */
@Composable
fun PageFlip(f: Flip, rtl: Boolean, onDone: () -> Unit) {
    val p = remember(f.at) { Animatable(0f) }
    LaunchedEffect(f.at) {
        p.animateTo(1f, tween(430, easing = FastOutSlowInEasing))
        onDone()
    }
    // Going on in a right-to-left book the page lifts from the left and swings to the right edge.
    val spineRight = rtl == f.forward
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            cameraDistance = 14f * density
            transformOrigin = TransformOrigin(if (spineRight) 1f else 0f, 0.5f)
            rotationY = (if (spineRight) -1f else 1f) * 92f * p.value
            alpha = if (p.value > 0.92f) (1f - p.value) / 0.08f else 1f
        },
    ) {
        Image(f.picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    if (spineRight) listOf(Color.Black.copy(alpha = 0.35f * p.value), Color.Transparent)
                    else listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f * p.value)),
                ),
            ),
        )
    }
}
