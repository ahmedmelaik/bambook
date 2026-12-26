package com.bambook.app.ui.components

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.theme.Bam
import com.bambook.app.ui.theme.SerifDisplay
import java.io.File
import kotlin.math.abs
import kotlin.math.sin

/** Rounded card in the current style. */
@Composable
fun GlassCard(modifier: Modifier = Modifier, radius: Dp = 22.dp, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Box(
        modifier.soft(Tone.CARD, RoundedCornerShape(radius)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) { content() }
}

@Composable
fun PillButton(
    text: String,
    icon: ImageVector?,
    modifier: Modifier = Modifier,
    dark: Boolean = true,
    trailing: ImageVector? = null,
    onClick: () -> Unit,
) {
    val tone = if (dark) Tone.INK else Tone.LIGHT
    val fg = tone.colors.fg
    Row(
        modifier.soft(tone, RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Text(text, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        if (trailing != null) Icon(trailing, null, tint = fg.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
    }
}

/** Filter pill; [count] follows the label in a lighter, smaller text. */
@Composable
fun Chip(text: String, selected: Boolean, count: Int? = null, icon: ImageVector? = null, tone: Tone? = null, minHeight: Dp = 0.dp, font: FontFamily? = null, onClick: () -> Unit) {
    val t = tone ?: if (selected) Tone.SELECTED else Tone.LIGHT
    val fg = t.colors.fg
    Row(
        Modifier.heightIn(min = minHeight).soft(t, RoundedCornerShape(50), 4.dp).clickable(onClick = onClick).padding(horizontal = 17.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(17.dp))
        Text(text, color = fg, style = MaterialTheme.typography.labelLarge.let { if (font == null) it else it.copy(fontFamily = font) }, maxLines = 1)
        if (count != null) Text("$count", color = fg.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            Text(action, color = Bam.Coral, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clickable(onClick = onAction).padding(6.dp))
        }
    }
}

/** Book cover from a local file or a placeholder with the title. */
@Composable
fun Cover(path: String?, title: String, modifier: Modifier = Modifier, radius: Dp = 14.dp, label: String? = null, author: String = "") {
    val shape = RoundedCornerShape(radius)
    Box(modifier.clip(shape).background(placeholderBrush(title))) {
        if (path != null) {
            AsyncImage(model = File(path), contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            MadeCover(title, author, Modifier.fillMaxSize())
        }
        if (label != null) {
            Text(
                label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(6.dp))
                    .background(Bam.Forest.copy(alpha = 0.75f)).padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }
    }
}

/** Deep pairs for made-up covers: each title always gets the same one. */
internal val coverPairs = listOf(
    Color(0xFF2F6F73) to Color(0xFF173B45),
    Color(0xFF9C4A2F) to Color(0xFF4D1F17),
    Color(0xFF6A4C93) to Color(0xFF2E1F4D),
    Color(0xFFC0803A) to Color(0xFF6B3C13),
    Color(0xFF1F4E7A) to Color(0xFF0F2540),
    Color(0xFF7A2E4F) to Color(0xFF3A1226),
    Color(0xFF3F6B4A) to Color(0xFF1C3524),
    Color(0xFF8A6A2F) to Color(0xFF3E2E10),
)

private fun seedOf(s: String) = abs(s.trim().lowercase().hashCode())

fun placeholderBrush(seed: String): Brush {
    val (a, b) = coverPairs[seedOf(seed) % coverPairs.size]
    return Brush.linearGradient(listOf(a, b))
}

/** The main colour of a made-up cover, for pages that take their colour from the cover. */
fun madeCoverColor(title: String): Color = coverPairs[seedOf(title) % coverPairs.size].first

/**
 * A cover for a book that has none: the title's own colour, a geometric pattern on the top half, a thin frame,
 * the title in Kufi and the author under it. The same title always looks the same.
 */
@Composable
fun MadeCover(title: String, author: String, modifier: Modifier = Modifier) {
    val seed = seedOf(title)
    val pattern = (seed / 7) % 3
    // Its own layer: the pattern is drawn once, not again on every frame of a scroll.
    BoxWithConstraints(modifier.graphicsLayer()) {
        val w = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val line = Color.White.copy(alpha = 0.2f)
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(maxOf(1f, size.width / 140f))
            val cell = size.width / 4.3f
            val top = size.height * 0.5f
            clipRect(bottom = top) {
                var y = 0f
                while (y < top + cell) {
                    var x = 0f
                    while (x < size.width + cell) {
                        val c = androidx.compose.ui.geometry.Offset(x + cell / 2, y + cell / 2)
                        when (pattern) {
                            0 -> {
                                // Eight-pointed star: a square and the same square turned.
                                val h = cell * 0.27f
                                drawRect(line, androidx.compose.ui.geometry.Offset(c.x - h, c.y - h), androidx.compose.ui.geometry.Size(2 * h, 2 * h), style = stroke)
                                rotate(45f, c) { drawRect(line, androidx.compose.ui.geometry.Offset(c.x - h, c.y - h), androidx.compose.ui.geometry.Size(2 * h, 2 * h), style = stroke) }
                            }
                            1 -> {
                                drawCircle(line, cell * 0.38f, c, style = stroke)
                                drawCircle(line, cell * 0.38f, androidx.compose.ui.geometry.Offset(x, y), style = stroke)
                            }
                            else -> {
                                val p = androidx.compose.ui.graphics.Path().apply {
                                    moveTo(c.x, c.y - cell / 2); lineTo(c.x + cell / 2, c.y); lineTo(c.x, c.y + cell / 2); lineTo(c.x - cell / 2, c.y); close()
                                }
                                drawPath(p, line, style = stroke)
                            }
                        }
                        x += cell
                    }
                    y += cell
                }
            }
            val inset = size.width * 0.06f
            drawRoundRect(
                Color.White.copy(alpha = 0.38f), androidx.compose.ui.geometry.Offset(inset, inset),
                androidx.compose.ui.geometry.Size(size.width - 2 * inset, size.height - 2 * inset),
                androidx.compose.ui.geometry.CornerRadius(inset), style = stroke,
            )
            drawLine(Color.White.copy(alpha = 0.3f), androidx.compose.ui.geometry.Offset(size.width * 0.22f, top), androidx.compose.ui.geometry.Offset(size.width * 0.78f, top), stroke.width)
        }
        Column(
            Modifier.fillMaxSize().padding(horizontal = w * 0.1f).padding(top = maxHeight * 0.53f, bottom = w * 0.1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                title, color = Color.White, fontFamily = SerifDisplay, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                fontSize = (w.value / 7.5f).coerceIn(9f, 26f).sp, lineHeight = ((w.value / 7.5f).coerceIn(9f, 26f) * 1.7f).sp,
                maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.weight(1f))
            if (author.isNotBlank() && w > 70.dp) Text(
                author, color = Color.White.copy(alpha = 0.85f), fontSize = (w.value / 13f).coerceIn(7f, 14f).sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier, track: Color = Bam.Stroke, bar: Color = Bam.Coral) {
    Box(modifier.height(3.dp).clip(RoundedCornerShape(50)).background(track)) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(3.dp).clip(RoundedCornerShape(50)).background(bar))
    }
}

/** Decorative audio waveform like the "Now playing" card in the reference. */
@Composable
fun Waveform(progress: Float, modifier: Modifier = Modifier, bars: Int = 34, active: Color = Bam.CoralOnDark, idle: Color = Color.White.copy(alpha = 0.35f)) {
    val heights = remember(bars) { List(bars) { i -> 0.25f + 0.75f * abs(sin(i * 0.9f) * sin(i * 0.37f + 1f)) } }
    Canvas(modifier) {
        val gap = size.width / bars
        val w = gap * 0.5f
        heights.forEachIndexed { i, h ->
            val bh = size.height * h
            drawRoundRect(
                color = if (i.toFloat() / bars <= progress) active else idle,
                topLeft = Offset(i * gap, (size.height - bh) / 2),
                size = Size(w, bh),
                cornerRadius = CornerRadius(w / 2, w / 2),
            )
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        EmptyArt(icon)
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = Bam.Muted, textAlign = TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(18.dp)); action() }
    }
}

@Composable
fun RowScope.Gap(w: Dp) = Spacer(Modifier.width(w))

fun formatDuration(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** Rough length for lists: "41 hours" or "6 h 20 min". */
fun formatHours(ms: Long, s: Strings): String {
    val min = (ms / 60_000).toInt()
    val h = min / 60
    val m = min % 60
    return when {
        h >= 10 -> s.t("$h ساعة", "$h hours")
        h > 0 -> s.t("$h س" + (if (m > 0) " $m د" else ""), "$h h" + (if (m > 0) " $m min" else ""))
        else -> s.t("$m ${s.minAr(m)}", "$m min")
    }
}

/** Small round mark on a cover: the EPUB 3 book has its own narration. */
@Composable
fun ReadAloudBadge(modifier: Modifier = Modifier) {
    val s = com.bambook.app.ui.i18n.LocalStrings.current
    Box(modifier.size(26.dp).clip(CircleShape).background(Bam.Forest), contentAlignment = Alignment.Center) {
        Icon(androidx.compose.material.icons.Icons.Rounded.GraphicEq, s.t("كتاب مسموع مع النص", "Read-aloud book"), tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

/** Whether a book is in [com.bambook.app.data.ReadAloud]. */
@Composable
fun narrated(id: Long): Boolean = id in com.bambook.app.data.ReadAloud.ids.collectAsState().value


/** A small drawing for empty screens: an open book on a soft blob, a plant and sparkles, with the screen's icon. */
@Composable
fun EmptyArt(icon: ImageVector, modifier: Modifier = Modifier) {
    val coral = Bam.Coral
    val soft = Bam.CoralSoft
    val ink = Bam.Ink
    val leaf = Color(0xFF6E9A7E)
    Box(modifier.size(170.dp, 130.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // Blob
            val blob = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.15f, h * 0.55f)
                cubicTo(w * 0.05f, h * 0.2f, w * 0.45f, h * 0.02f, w * 0.7f, h * 0.15f)
                cubicTo(w * 0.98f, h * 0.28f, w * 0.95f, h * 0.8f, w * 0.68f, h * 0.9f)
                cubicTo(w * 0.4f, h * 1.0f, w * 0.22f, h * 0.85f, w * 0.15f, h * 0.55f)
                close()
            }
            drawPath(blob, soft)
            // Open book
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(2.2f * density, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
            val cx = w * 0.5f
            val top = h * 0.36f
            val bottom = h * 0.78f
            val left = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx, top + 6 * density); quadraticTo(cx - w * 0.14f, top - 4 * density, cx - w * 0.27f, top + 2 * density)
                lineTo(cx - w * 0.27f, bottom - 4 * density); quadraticTo(cx - w * 0.14f, bottom - 10 * density, cx, bottom); close()
            }
            val right = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx, top + 6 * density); quadraticTo(cx + w * 0.14f, top - 4 * density, cx + w * 0.27f, top + 2 * density)
                lineTo(cx + w * 0.27f, bottom - 4 * density); quadraticTo(cx + w * 0.14f, bottom - 10 * density, cx, bottom); close()
            }
            drawPath(left, Color.White)
            drawPath(right, Color.White)
            drawPath(left, ink, style = stroke)
            drawPath(right, ink, style = stroke)
            for (i in 1..3) {
                val y = top + (bottom - top) * i / 4.5f
                drawLine(ink.copy(alpha = 0.35f), Offset(cx - w * 0.22f, y + 2 * density), Offset(cx - w * 0.05f, y + 4 * density), 1.6f * density)
                drawLine(ink.copy(alpha = 0.35f), Offset(cx + w * 0.05f, y + 4 * density), Offset(cx + w * 0.22f, y + 2 * density), 1.6f * density)
            }
            // Plant
            val stem = Offset(w * 0.86f, bottom)
            drawLine(leaf, stem, Offset(w * 0.86f, h * 0.5f), 2f * density)
            rotate(-35f, Offset(w * 0.86f, h * 0.6f)) { drawOval(leaf, Offset(w * 0.86f, h * 0.56f), androidx.compose.ui.geometry.Size(16 * density, 7 * density)) }
            rotate(215f, Offset(w * 0.86f, h * 0.53f)) { drawOval(leaf, Offset(w * 0.86f, h * 0.49f), androidx.compose.ui.geometry.Size(14 * density, 6 * density)) }
            drawRoundRect(coral, Offset(w * 0.82f, bottom - 2 * density), androidx.compose.ui.geometry.Size(16 * density, 12 * density), androidx.compose.ui.geometry.CornerRadius(3 * density))
            // Sparkles
            fun spark(c: Offset, r: Float) {
                drawLine(coral, Offset(c.x - r, c.y), Offset(c.x + r, c.y), 2f * density, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(coral, Offset(c.x, c.y - r), Offset(c.x, c.y + r), 2f * density, androidx.compose.ui.graphics.StrokeCap.Round)
            }
            spark(Offset(w * 0.2f, h * 0.22f), 5 * density)
            spark(Offset(w * 0.78f, h * 0.2f), 4 * density)
            drawCircle(coral.copy(alpha = 0.6f), 2.5f * density, Offset(w * 0.12f, h * 0.7f))
        }
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = 6.dp).size(34.dp).clip(CircleShape).background(coral),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(19.dp)) }
    }
}
