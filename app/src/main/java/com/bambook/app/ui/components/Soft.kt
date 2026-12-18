package com.bambook.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.bambook.app.ui.theme.Bam

/** Colours of one raised surface: vertical gradient, a lit top edge and a darker bottom edge. */
class SoftColors(val top: Color, val bottom: Color, val edgeTop: Color, val edgeBottom: Color, val fg: Color)

private val NightSoft = SoftColors(Color(0xFF2E3833), Color(0xFF18201C), Color(0x40FFFFFF), Color(0xFF35413B), Color(0xFFECE6DC))

/** LIGHT: normal button, INK: main action (inverts in dark mode), DEEP: always dark, NIGHT: button on a dark panel, HOT: solid coral, the rest are status tints. */
enum class Tone {
    LIGHT, INK, DEEP, NIGHT, HOT, CORAL, GREEN, SUN;

    val colors: SoftColors
        get() = when (this) {
            LIGHT -> if (Bam.palette.dark) NightSoft else SoftColors(Color(0xFFFFFEFB), Color(0xFFECE5D9), Color.White, Color(0xFFD3C8B5), Color(0xFF1C2621))
            INK -> if (Bam.palette.dark) SoftColors(Color(0xFFFFFDF8), Color(0xFFDDD5C7), Color.White, Color(0xFFC9BFAE), Color(0xFF1B1F1C)) else DEEP.colors
            DEEP -> SoftColors(Color(0xFF353C37), Color(0xFF171B18), Color(0x4DFFFFFF), Color(0xFF0D100E), Color.White)
            NIGHT -> NightSoft
            HOT -> SoftColors(Color(0xFFFF8B6D), Color(0xFFE9583A), Color(0x99FFFFFF), Color(0xFFCF4527), Color.White)
            CORAL -> SoftColors(Color(0xFFFFE6DC), Color(0xFFF9C3B1), Color.White, Color(0xFFE79A82), Color(0xFF93341B))
            GREEN -> SoftColors(Color(0xFFE6F3EA), Color(0xFFBDDBC7), Color.White, Color(0xFF90B99E), Color(0xFF1D5236))
            SUN -> SoftColors(Color(0xFFFFF5D9), Color(0xFFF3DC98), Color.White, Color(0xFFD8B85F), Color(0xFF775708))
        }
}

/** Raised pill/circle look shared by every button. */
fun Modifier.soft(tone: Tone, shape: Shape, elevation: Dp = 5.dp): Modifier {
    val c = tone.colors
    val shade = if (tone == Tone.HOT) Bam.Coral else Color(0xFF4A3D28)
    return this
        .shadow(elevation, shape, ambientColor = shade, spotColor = shade)
        .clip(shape)
        .background(Brush.verticalGradient(listOf(c.top, c.bottom)))
        .border(1.3.dp, Brush.verticalGradient(listOf(c.edgeTop, c.edgeBottom)), shape)
}

@Composable
fun RoundButton(
    icon: ImageVector,
    label: String?,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.LIGHT,
    size: Dp = 42.dp,
    tint: Color = tone.colors.fg,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier.size(size).soft(tone, CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (enabled) tint else tint.copy(alpha = 0.3f), modifier = Modifier.size(size * 0.5f)) }
}

/** Dark capsule with a white circle at the start and ">>>" at the end. */
@Composable
fun SwipeCapsule(text: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().height(62.dp).soft(Tone.DEEP, RoundedCornerShape(50), 12.dp).clickable(onClick = onClick).padding(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color(0xFF1B1F1C), modifier = Modifier.size(22.dp))
        }
        Text(
            text, color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
        )
        Chevrons(Color.White)
        Spacer(Modifier.width(10.dp))
    }
}

/** ">>>" chevrons that point in the reading direction. */
@Composable
fun Chevrons(color: Color) {
    // Auto-mirrored icon: already points left in Arabic.
    Row {
        listOf(0.35f, 0.65f, 1f).forEach { a ->
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = color.copy(alpha = a), modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * Round dial with a lit rim: the arc grows from the bottom and shows [fraction] (0..1).
 * The glow is made of stacked translucent strokes because real blur needs Android 12.
 */
@Composable
fun LitDial(
    fraction: Float,
    modifier: Modifier = Modifier,
    night: Boolean = Bam.palette.dark,
    onClick: (() -> Unit)? = null,
    content: @Composable (Dp) -> Unit,
) {
    var target by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(fraction) { target = fraction.coerceIn(0f, 1f) }
    val f by animateFloatAsState(target, tween(900), label = "dial")
    val colors = if (night) NightSoft else Tone.LIGHT.colors
    BoxWithConstraints(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        val d = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val s = size.minDimension
            val r = s * 0.395f
            val topLeft = Offset(center.x - r, center.y - r)
            val arc = Size(r * 2, r * 2)
            val rim = maxOf(3.dp.toPx(), s * 0.02f)
            drawCircle(Color.White.copy(alpha = if (night) 0.03f else 0.4f), s / 2)
            drawCircle(Color.White.copy(alpha = if (night) 0.08f else 0.75f), s / 2 - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
            if (f > 0.002f) {
                val start = 90f - 180f * f
                for (i in 6 downTo 1) {
                    drawArc(
                        Color(0xFFFF9A4D).copy(alpha = 0.075f), start, 360f * f, false, topLeft, arc,
                        style = Stroke(rim + s * 0.026f * i, cap = StrokeCap.Round),
                    )
                }
            }
            drawCircle(if (night) Color(0xFF34403A) else Color(0xFFDCD5C9), r, style = Stroke(rim))
            if (f > 0.002f) {
                drawArc(
                    Brush.verticalGradient(listOf(Color(0xFFFFE3C2), Color(0xFFFFB25E), Color(0xFFF58A4B)), topLeft.y, topLeft.y + r * 2),
                    90f - 180f * f, 360f * f, false, topLeft, arc, style = Stroke(rim * 1.25f, cap = StrokeCap.Round),
                )
            }
        }
        Box(
            Modifier.size(d * 0.765f).shadow(d * 0.05f, CircleShape, ambientColor = Color(0xFF4A3D28), spotColor = Color(0xFF4A3D28)).clip(CircleShape)
                .background(Brush.verticalGradient(listOf(colors.top, colors.bottom)))
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            contentAlignment = Alignment.Center,
        ) { content(d) }
    }
}

/** Fanned stack of up to three covers; [covers] are (path, title) pairs, first one on top. */
@Composable
fun CoverFan(covers: List<Pair<String?, String>>, aspect: Float, modifier: Modifier = Modifier, radius: Dp = 14.dp, badge: String? = null) {
    val dir = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    BoxWithConstraints(modifier.aspectRatio(1f / (0.8f / aspect + 0.14f)), contentAlignment = Alignment.BottomStart) {
        val w = maxWidth
        val top = covers.take(3)
        for (depth in top.indices.reversed()) {
            val (path, title) = top[depth]
            Cover(
                path, title,
                Modifier.offset(x = w * 0.08f * depth, y = -(w * 0.035f * depth)).rotate(5f * depth * dir)
                    .size(w * 0.8f, w * 0.8f / aspect).shadow(6.dp, RoundedCornerShape(radius)),
                radius = radius,
            )
        }
        if (badge != null) {
            Box(Modifier.padding(6.dp).soft(Tone.DEEP, RoundedCornerShape(50), 3.dp).padding(horizontal = 10.dp, vertical = 3.dp)) {
                Text(badge, color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

/** Lets a row reach the screen edges inside a parent that has [h] side padding. */
fun Modifier.bleed(h: Dp) = layout { measurable, c ->
    val extra = h.roundToPx()
    val p = measurable.measure(c.copy(minWidth = c.maxWidth + extra * 2, maxWidth = c.maxWidth + extra * 2))
    layout(c.maxWidth, p.height) { p.place(-extra, 0) }
}

/** Title + subtitle on one side and round buttons on the other. */
@Composable
fun ScreenHeader(title: String, subtitle: String, actions: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.displaySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Bam.Muted, style = MaterialTheme.typography.bodyMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { actions() }
    }
}
