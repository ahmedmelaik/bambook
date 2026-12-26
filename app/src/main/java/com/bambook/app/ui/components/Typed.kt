package com.bambook.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay

/** Text that types itself, letter by letter with a caret, the first time it shows after the app starts. */
object Typing {
    /** Texts already typed in this run of the app: they show whole after that. */
    val done = mutableSetOf<String>()
}

@Composable
fun TypedText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val already = text in Typing.done
    var shown by remember(text) { mutableIntStateOf(if (already) text.length else 0) }
    var caret by remember(text) { mutableStateOf(!already) }
    LaunchedEffect(text) {
        if (already) return@LaunchedEffect
        delay(350)
        // Whole grapheme clusters, so Arabic letters join as they appear.
        val breaks = java.text.BreakIterator.getCharacterInstance().apply { setText(text) }
        var end = breaks.next()
        while (end != java.text.BreakIterator.DONE) {
            shown = end
            delay(if (text.getOrNull(end - 1) == ' ' || text.getOrNull(end - 1) == '،') 120 else 55)
            end = breaks.next()
        }
        delay(900)
        Typing.done += text
        shown = text.length
        caret = false
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(text.take(shown), style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // The caret blinks only while typing; once done, nothing keeps animating on the home screen.
        if (caret) {
            val blink = rememberInfiniteTransition(label = "caret").animateFloat(1f, 0f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "caret")
            Text("|", style = style, color = color, modifier = Modifier.graphicsLayer { alpha = blink.value })
        }
    }
}
