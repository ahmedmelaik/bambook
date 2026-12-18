package com.bambook.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.bambook.app.ui.theme.Bam
import com.bambook.app.ui.theme.SerifDisplay
import java.io.File
import kotlin.math.abs
import kotlin.math.sin

/** Soft white "glass" card with a hairline border, like the list tiles in the reference. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    radius: Dp = 22.dp,
    color: Color = Bam.Glass,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Box(
        modifier
            .shadow(10.dp, shape, ambientColor = Color(0x22000000), spotColor = Color(0x22000000))
            .clip(shape)
            .background(color)
            .border(1.dp, Color.White.copy(alpha = 0.8f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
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
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .shadow(if (dark) 8.dp else 4.dp, shape)
            .clip(shape)
            .background(if (dark) Bam.Accent else Bam.Paper)
            .border(1.dp, if (dark) Color.Transparent else Bam.Stroke, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val fg = if (dark) Bam.OnAccent else Bam.Ink
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Text(text, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        if (trailing != null) Icon(trailing, null, tint = fg.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
    }
}

@Composable
fun CoralCircleButton(icon: ImageVector, size: Dp = 46.dp, contentDescription: String? = null, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size)
            .shadow(8.dp, CircleShape, spotColor = Bam.Coral)
            .clip(CircleShape)
            .background(Bam.Coral)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription, tint = Color.White, modifier = Modifier.size(size * 0.48f)) }
}

/** Rounded list tile: icon chip + title + subtitle + chevron. */
@Composable
fun MenuTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    GlassCard(modifier, radius = 18.dp, onClick = onClick) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (highlighted) Bam.Forest else Bam.CoralSoft.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = if (highlighted) Bam.OnDark else Bam.Coral, modifier = Modifier.size(20.dp)) }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Bam.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Bam.Ink.copy(alpha = 0.6f))
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    val bg by androidx.compose.animation.animateColorAsState(if (selected) Bam.Accent else Bam.Paper, label = "chipBg")
    val fg by androidx.compose.animation.animateColorAsState(if (selected) Bam.OnAccent else Bam.Ink, label = "chipFg")
    Box(
        Modifier.clip(shape)
            .background(bg)
            .border(1.dp, if (selected) Color.Transparent else Bam.Stroke, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) { Text(text, color = fg, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun SmallBadge(text: String, modifier: Modifier = Modifier, dark: Boolean = false) {
    Surface(
        modifier,
        shape = RoundedCornerShape(50),
        color = if (dark) Bam.Forest.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.9f),
        border = if (dark) null else BorderStroke(1.dp, Bam.Stroke),
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("✦ ", color = Bam.Coral, fontSize = 11.sp)
            Text(text, style = MaterialTheme.typography.labelSmall, color = if (dark) Bam.OnDark else Bam.Ink)
        }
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
fun Cover(path: String?, title: String, modifier: Modifier = Modifier, radius: Dp = 14.dp, label: String? = null) {
    val shape = RoundedCornerShape(radius)
    Box(modifier.clip(shape).background(placeholderBrush(title))) {
        if (path != null) {
            AsyncImage(model = File(path), contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Icon(Icons.AutoMirrored.Rounded.MenuBook, null, tint = Bam.OnDark.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                Text(
                    title, color = Bam.OnDark, fontFamily = SerifDisplay, fontSize = 13.sp, lineHeight = 16.sp,
                    maxLines = 4, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Start,
                )
            }
        }
        if (label != null) {
            Text(
                label, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(6.dp))
                    .background(Bam.Forest.copy(alpha = 0.75f)).padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }
    }
}

private val placeholderPalette = listOf(
    Bam.Forest to Bam.ForestSoft,
    Color(0xFF8C3B2A) to Bam.Coral,
    Color(0xFF3C4A3E) to Color(0xFF6E7F68),
    Color(0xFF2C3E50) to Color(0xFF52707E),
    Color(0xFF6B4E3D) to Color(0xFFB08968),
)

fun placeholderBrush(seed: String): Brush {
    val (a, b) = placeholderPalette[abs(seed.hashCode()) % placeholderPalette.size]
    return Brush.linearGradient(listOf(a, b))
}

@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier, track: Color = Bam.Stroke, bar: Color = Bam.Coral) {
    Box(modifier.height(4.dp).clip(RoundedCornerShape(50)).background(track)) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(4.dp).clip(RoundedCornerShape(50)).background(bar))
    }
}

/** Decorative audio waveform like the "Now playing" card in the reference. */
@Composable
fun Waveform(progress: Float, modifier: Modifier = Modifier, bars: Int = 34, active: Color = Bam.Coral, idle: Color = Color.White.copy(alpha = 0.35f)) {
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
        Box(Modifier.size(72.dp).clip(CircleShape).background(Bam.CoralSoft), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Bam.Coral, modifier = Modifier.size(34.dp))
        }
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
