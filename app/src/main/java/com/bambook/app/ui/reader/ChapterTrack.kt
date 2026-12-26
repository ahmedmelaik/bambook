package com.bambook.app.ui.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.theme.Bam
import kotlin.math.roundToInt

/** "5 minutes left in the chapter", from the pages left and the reader's pace. */
internal fun leftInChapter(s: Strings, pagesLeft: Int, perPage: Float): String {
    if (pagesLeft <= 0) return s.t("آخر صفحة في الفصل", "Last page of the chapter")
    val min = (pagesLeft * perPage / 60f).roundToInt()
    return when {
        min < 1 -> s.t("أقل من دقيقة في الفصل", "Under a minute left in the chapter")
        min == 1 -> s.t("بقيت دقيقة واحدة في الفصل", "1 minute left in the chapter")
        min == 2 -> s.t("بقيت دقيقتان في الفصل", "2 minutes left in the chapter")
        min in 3..10 -> s.t("بقيت $min دقائق في الفصل", "$min minutes left in the chapter")
        else -> s.t("بقيت $min دقيقة في الفصل", "$min minutes left in the chapter")
    }
}

internal fun pct(s: Strings, f: Float): String = if (s.isAr) "٪${(f * 100).toInt()}" else "${(f * 100).toInt()}%"

/**
 * The whole book as one track: a mark where each chapter starts, the part read in coral, a knob to drag.
 * Letting go (or a touch) goes to that place.
 */
@Composable
fun ChapterTrack(value: Float, chapters: Int, modifier: Modifier = Modifier, left: String, pageText: String, onSeek: (Float) -> Unit) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val shown = drag ?: value
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            Text(left, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), maxLines = 1)
            Text(pageText, color = Bam.CoralOnDark, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier.fillMaxWidth().height(30.dp)
                .pointerInput(rtl) {
                    detectTapGestures { o -> onSeek(pos(o.x, size.width.toFloat(), rtl)) }
                }
                .pointerInput(rtl) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> drag = pos(o.x, size.width.toFloat(), rtl) },
                        onDragEnd = { drag?.let(onSeek); drag = null },
                        onDragCancel = { drag = null },
                    ) { change, _ -> drag = pos(change.position.x, size.width.toFloat(), rtl) }
                },
        ) {
            Canvas(Modifier.fillMaxWidth().height(30.dp)) {
                val y = size.height / 2
                val w = size.width
                fun x(f: Float) = if (rtl) w * (1 - f) else w * f
                drawLine(Color.White.copy(alpha = 0.18f), Offset(0f, y), Offset(w, y), 4.dp.toPx(), StrokeCap.Round)
                drawLine(Bam.CoralOnDark, Offset(x(0f), y), Offset(x(shown.coerceIn(0f, 1f)), y), 4.dp.toPx(), StrokeCap.Round)
                // A tick where each chapter starts (too many would be a blur, so only up to 60).
                if (chapters in 2..60) for (i in 1 until chapters) {
                    val f = i.toFloat() / chapters
                    drawLine(
                        if (f <= shown) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.35f),
                        Offset(x(f), y - 5.dp.toPx()), Offset(x(f), y + 5.dp.toPx()), 1.5.dp.toPx(), StrokeCap.Round,
                    )
                }
                drawCircle(Bam.CoralOnDark, if (drag != null) 10.dp.toPx() else 8.dp.toPx(), Offset(x(shown.coerceIn(0f, 1f)), y))
                drawCircle(Color.White, 3.dp.toPx(), Offset(x(shown.coerceIn(0f, 1f)), y))
            }
        }
    }
}

private fun pos(x: Float, w: Float, rtl: Boolean): Float = (if (rtl) 1 - x / w else x / w).coerceIn(0f, 1f)
