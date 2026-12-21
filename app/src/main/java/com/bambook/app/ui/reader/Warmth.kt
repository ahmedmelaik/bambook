package com.bambook.app.ui.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import java.time.LocalTime

/** Night ends at this hour. */
private const val MORNING = 6

/** Whether the warm light is on at [time], when it starts at [from] o'clock. */
fun isWarmHour(from: Int, time: LocalTime = LocalTime.now()) = time.hour >= from || time.hour < MORNING

/** The warm colour over the page at night; it does not take touches. */
@Composable
fun WarmLight() {
    val context = LocalContext.current
    val prefs = remember { ReaderPrefs(context) }
    var strength by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            strength = if (prefs.warm && isWarmHour(prefs.warmFrom)) prefs.warmStrength else 0f
            delay(20_000)
        }
    }
    if (strength <= 0f) return
    val tint = Color(1f, 0.86f - 0.24f * strength, 0.62f - 0.34f * strength)
    // Multiplied, so white paper turns amber and black text stays black.
    Canvas(Modifier.fillMaxSize()) { drawRect(tint, blendMode = BlendMode.Multiply, alpha = 0.5f + 0.4f * strength) }
}
