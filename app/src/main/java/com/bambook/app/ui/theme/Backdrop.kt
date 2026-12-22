package com.bambook.app.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** The picture behind every screen in the glass styles, drawn in code (no image files). */
@Composable
fun Backdrop(style: AppStyle, modifier: Modifier = Modifier.fillMaxSize()) {
    val stars = remember { Random(7).let { r -> List(110) { Triple(r.nextFloat(), r.nextFloat() * 0.75f, r.nextFloat()) } } }
    val bokeh = remember { Random(11).let { r -> List(14) { floatArrayOf(r.nextFloat(), r.nextFloat(), 0.02f + r.nextFloat() * 0.07f, r.nextFloat()) } } }
    // A slow breath: stars twinkle, lights drift a little.
    val t by rememberInfiniteTransition(label = "sky").animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "sky")
    Canvas(modifier) {
        if (style == AppStyle.AURORA) aurora(stars, t) else lotus(bokeh, t)
    }
}

private fun DrawScope.glow(c: Offset, r: Float, color: Color) =
    drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), c, r), r, c)

private fun DrawScope.aurora(stars: List<Triple<Float, Float, Float>>, t: Float) {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF241650), Color(0xFF15103A), Color(0xFF0B0A1C)), 0f, h))
    glow(Offset(w * 0.75f, h * 0.06f), w * 0.9f, Color(0x804B2A8A))
    glow(Offset(w * 0.05f, h * 0.22f), w * 0.6f, Color(0x55A24BFF))
    glow(Offset(w * 1.05f, h * (0.55f + 0.03f * t)), w * 0.7f, Color(0x40FF7B2C))
    glow(Offset(w * 0.2f, h * 0.95f), w * 0.8f, Color(0x33FF8A3D))
    stars.forEach { (x, y, k) ->
        val a = (0.25f + 0.6f * ((k + t * (0.5f + k)) % 1f)).coerceIn(0f, 1f)
        drawCircle(Color.White.copy(alpha = a * 0.8f), (0.6f + k * 1.3f) * density, Offset(x * w, y * h))
    }
    // A faint planet ring in the corner, with an orbit that glows orange.
    val c = Offset(w * 0.86f, h * 0.13f)
    val r = w * 0.2f
    glow(c, r * 1.8f, Color(0x30B06CFF))
    drawCircle(Brush.linearGradient(listOf(Color(0xFF3A2C70), Color(0xFF15103A)), Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r)), r, c, alpha = 0.85f)
    for (i in 4 downTo 1) drawCircle(Color(0xFFFF9D4D).copy(alpha = 0.07f * i), r + i * 2.5f * density, c, style = Stroke((5 - i) * 1.4f * density))
    withTransform({ rotate(-14f, c) }) {
        val ow = r * 3.2f
        val oh = r * 0.9f
        for (i in 3 downTo 1) drawOval(
            Color(0xFFC58BFF).copy(alpha = 0.10f * i), Offset(c.x - ow / 2, c.y - oh / 2), Size(ow, oh), style = Stroke((4 - i) * 1.3f * density),
        )
    }
}

private fun DrawScope.lotus(bokeh: List<FloatArray>, t: Float) {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF123A40), Color(0xFF0B2229), Color(0xFF07141A)), 0f, h))
    glow(Offset(w * 0.1f, 0f), w * 0.9f, Color(0x552D7F78))
    glow(Offset(w * 0.95f, h * 0.45f), w * 0.6f, Color(0x305A4B8F))
    val tints = listOf(Color(0xFFFFD6A8), Color(0xFF9FF3E0), Color(0xFFC4A3FF), Color(0xFFFFB3C9), Color(0xFFFFE2A0))
    bokeh.forEachIndexed { i, b ->
        val c = Offset(b[0] * w + sin((t + b[3]) * 6.28f) * 6 * density, b[1] * h * 0.8f)
        glow(c, b[2] * w, tints[i % tints.size].copy(alpha = 0.22f + 0.12f * b[3]))
    }
    // Pastel waves along the bottom.
    fun wave(top: Float, amp: Float, shift: Float, brush: Brush) {
        val p = Path().apply {
            moveTo(0f, h)
            lineTo(0f, top)
            var x = 0f
            while (x <= w) {
                lineTo(x, top + amp * sin((x / w) * 6.28f * 1.1f + shift))
                x += 6 * density
            }
            lineTo(w, h)
            close()
        }
        drawPath(p, brush)
    }
    wave(h * 0.80f, h * 0.025f, t * 1.2f, Brush.horizontalGradient(listOf(Color(0x802D8A80), Color(0x807A5FB0), Color(0x80E3A7A0))))
    wave(h * 0.86f, h * 0.02f, 2f - t, Brush.horizontalGradient(listOf(Color(0x70E8C98F), Color(0x70C98FB8), Color(0x705D7FC4))))
    wave(h * 0.92f, h * 0.015f, 1f + t, Brush.horizontalGradient(listOf(Color(0xE00A2A33), Color(0xE0082028))))
    // A flowering branch reaching in from the top corner.
    val branch = Path().apply {
        moveTo(-10f, h * 0.035f)
        cubicTo(w * 0.2f, h * 0.06f, w * 0.35f, h * 0.02f, w * 0.58f, h * 0.075f)
    }
    drawPath(branch, Color(0xFF2E2222), style = Stroke(4.5f * density))
    val twig = Path().apply {
        moveTo(w * 0.28f, h * 0.05f)
        quadraticTo(w * 0.36f, h * 0.1f, w * 0.44f, h * 0.115f)
    }
    drawPath(twig, Color(0xFF2E2222), style = Stroke(2.5f * density))
    val flowers = listOf(0.06f to 0.045f, 0.15f to 0.055f, 0.24f to 0.046f, 0.33f to 0.042f, 0.45f to 0.055f, 0.55f to 0.072f, 0.38f to 0.1f, 0.44f to 0.118f, 0.2f to 0.075f)
    flowers.forEachIndexed { i, (fx, fy) ->
        val c = Offset(fx * w, fy * h)
        val r = (5.5f + (i % 3) * 1.6f) * density
        glow(c, r * 3.2f, Color(0x40FFB3C9))
        for (k in 0 until 5) {
            val a = k * 72f + i * 17f
            val pc = Offset(c.x + cos(Math.toRadians(a.toDouble())).toFloat() * r * 0.75f, c.y + sin(Math.toRadians(a.toDouble())).toFloat() * r * 0.75f)
            drawCircle(if (i % 2 == 0) Color(0xFFF4A9C4) else Color(0xFFF7C6A6), r * 0.62f, pc)
        }
        drawCircle(Color(0xFFFFE3A0), r * 0.33f, c)
    }
    listOf(0.11f to 0.06f, 0.3f to 0.035f, 0.5f to 0.06f).forEach { (lx, ly) ->
        rotate(-30f, Offset(lx * w, ly * h)) { drawOval(Color(0xAA3E8C74), Offset(lx * w, ly * h), Size(14 * density, 6 * density)) }
    }
}
