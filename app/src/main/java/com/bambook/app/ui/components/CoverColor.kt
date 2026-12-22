package com.bambook.app.ui.components

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Colours picked from covers, kept while the app runs. */
private val cache = HashMap<String, Color>()

/**
 * The main colour of a book's cover, deep enough for white text on it: picked from the picture,
 * or the made-up cover's colour when there is no picture.
 */
@Composable
fun rememberCoverColor(path: String?, title: String): Color {
    val fallback = madeCoverColor(title)
    var color by remember(path, title) { mutableStateOf(path?.let { cache[it] } ?: fallback) }
    LaunchedEffect(path) {
        if (path == null || cache.containsKey(path)) return@LaunchedEffect
        val picked = withContext(Dispatchers.IO) {
            runCatching {
                val o = BitmapFactory.Options().apply { inSampleSize = 4 }
                val bmp = BitmapFactory.decodeFile(File(path).path, o) ?: return@runCatching null
                val p = Palette.from(bmp).maximumColorCount(16).generate()
                val sw = p.darkVibrantSwatch ?: p.vibrantSwatch ?: p.darkMutedSwatch ?: p.dominantSwatch
                sw?.rgb?.let { deep(Color(it)) }
            }.getOrNull()
        } ?: fallback
        cache[path] = picked
        color = picked
    }
    return color
}

/** Darkens a colour until white text reads well on it. */
private fun deep(c: Color): Color {
    var x = c
    repeat(8) { if (x.luminance() > 0.22f) x = Color(x.red * 0.82f, x.green * 0.82f, x.blue * 0.82f) }
    return x
}
