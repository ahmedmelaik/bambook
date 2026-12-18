package com.bambook.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import com.bambook.app.ui.i18n.tr
import com.bambook.app.ui.theme.Bam
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private fun part(p: Float, from: Float, to: Float) = ((p - from) / (to - from)).coerceIn(0f, 1f)
private fun easeOut(t: Float) = 1f - (1f - t).pow(3)
private fun easeInOut(t: Float) = if (t < 0.5f) 2 * t * t else 1f - (-2 * t + 2).pow(2) / 2
private fun overshoot(t: Float) = 1f + 2.9f * (t - 1f).pow(3) + 1.9f * (t - 1f).pow(2)

/** Everything the jump animation needs at progress p (0 = leaving the old tab, 1 = resting on the new one). */
private object Jump {
    fun leaving(p: Float) = 1f - easeOut(part(p, 0f, 0.38f))
    fun landing(p: Float) = if (p <= 0.52f) 0f else overshoot(part(p, 0.52f, 1f))
    fun travel(p: Float) = part(p, 0.06f, 0.66f)
    fun lift(p: Float) = sin(PI.toFloat() * travel(p))
    fun x(from: Float, to: Float, p: Float) = from + (to - from) * easeInOut(travel(p))
}

/**
 * Switch tabs. Home is the root, so it is reached by popping: navigating to it with restoreState brings back the
 * screen that was just saved, which left the Home button dead on a Library opened from a home card.
 */
fun NavController.openTab(target: String) {
    if (target == Routes.HOME) { popBackStack(Routes.HOME, inclusive = false); return }
    navigate(target) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Full-width ink bar that dips under a coral ball; the ball hops to the chosen tab and the bar follows like liquid. */
@Composable
fun BottomBar(route: String, nav: NavHostController) {
    data class Tab(val route: String, val target: String, val label: String, val icon: ImageVector)
    val tabs = listOf(
        Tab(Routes.HOME, Routes.HOME, tr("الرئيسية", "Home"), Icons.Rounded.Home),
        Tab("library", Routes.library(), tr("المكتبة", "Library"), Icons.Rounded.AutoStories),
        Tab(Routes.AUDIO, Routes.AUDIO, tr("صوتيات", "Audio"), Icons.Rounded.Headphones),
    )
    val match = tabs.indexOfFirst { route == it.route || (it.route == "library" && route.startsWith("library")) }
    // While the bar slides away (opening a book) the route is none of the tabs: stay where we are.
    var to by remember { mutableIntStateOf(match.coerceAtLeast(0)) }
    var from by remember { mutableFloatStateOf(to.toFloat()) }
    val anim = remember { Animatable(1f) }
    LaunchedEffect(match) {
        if (match >= 0 && match != to) {
            from = Jump.x(from, to.toFloat(), anim.value)
            to = match
            anim.snapTo(0f)
        }
        // Also finishes a jump that was cut short by leaving the tabs.
        if (anim.value < 1f) anim.animateTo(1f, tween((640 * (1f - anim.value)).roundToInt(), easing = LinearEasing))
    }

    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dip = 26.dp
    val side = 10.dp
    val barColor = if (Bam.palette.dark) Color(0xFF26302B) else Color(0xFF1B1F1C)
    BoxWithConstraints(Modifier.fillMaxWidth().height(dip + 64.dp + inset)) {
        val density = LocalDensity.current
        val width = constraints.maxWidth.toFloat()
        fun centre(i: Float): Float = with(density) {
            val start = side.toPx() + (width - 2 * side.toPx()) * (i + 0.5f) / tabs.size
            if (rtl) width - start else start
        }

        Canvas(Modifier.fillMaxSize()) {
            val p = anim.value
            val top = dip.toPx()
            val half = 48.dp.toPx()
            val deep = 37.dp.toPx()
            val r = 22.dp.toPx()
            val old = centre(from)
            val new = centre(to.toFloat())
            val a = Jump.leaving(p)
            val b = Jump.landing(p)
            fun dent(x: Float, c: Float, d: Float): Float {
                val u = abs(x - c) / half
                return if (u >= 1f || d == 0f) 0f else d * deep * (0.5f + 0.5f * cos(PI.toFloat() * u.pow(1.12f)))
            }
            fun y(x: Float) = top + dent(x, old, a) + dent(x, new, b)
            val step = 1.5.dp.toPx()
            val path = Path().apply {
                moveTo(0f, top + r)
                quadraticTo(0f, top, r, y(r))
                var x = r + step
                while (x < size.width - r) { lineTo(x, y(x)); x += step }
                lineTo(size.width - r, y(size.width - r))
                quadraticTo(size.width, top, size.width, top + r)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(path, barColor)
        }

        Row(Modifier.fillMaxSize().padding(top = dip).padding(horizontal = side)) {
            tabs.forEachIndexed { i, t ->
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = t.label) {
                            if (i != match) nav.openTab(t.target)
                        }
                        .padding(top = 10.dp)
                        .graphicsLayer {
                            val p = anim.value
                            val under = (if (i == to) Jump.landing(p) else 0f) + (if (abs(i - from) < 0.5f) Jump.leaving(p) else 0f)
                            alpha = (1f - under * 1.6f).coerceIn(0f, 1f)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(t.icon, t.label, tint = Color.White, modifier = Modifier.size(23.dp))
                    Text(t.label, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }

        val ball = 50.dp
        Box(
            Modifier.align(AbsoluteAlignment.TopLeft)
                .absoluteOffset {
                    val p = anim.value
                    IntOffset(
                        (centre(Jump.x(from, to.toFloat(), p)) - ball.toPx() / 2).roundToInt(),
                        (2.dp.toPx() - 24.dp.toPx() * Jump.lift(p)).roundToInt(),
                    )
                }
                .graphicsLayer {
                    val h = Jump.lift(anim.value)
                    scaleX = 1f - 0.07f * h
                    scaleY = 1f + 0.09f * h
                }
                .size(ball).shadow(8.dp, CircleShape, spotColor = Bam.Coral).clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xFFFF9D82), Color(0xFFF06A4A), Color(0xFFDD4F30))))
                .border(1.2.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.6f), Color.Transparent)), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                tabs[to].icon, null, tint = Color.White,
                modifier = Modifier.size(24.dp).graphicsLayer { alpha = if (anim.value >= 1f) 1f else part(anim.value, 0.62f, 0.9f) },
            )
        }
    }
}
