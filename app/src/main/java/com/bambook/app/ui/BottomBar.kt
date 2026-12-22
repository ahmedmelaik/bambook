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
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.theme.AppStyle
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

private data class Tab(val route: String, val target: String, val label: String, val icon: ImageVector)

/** Floating bar, as wide as the "Continue reading" button. Its selection moves differently in each style. */
@Composable
fun BottomBar(route: String, nav: NavHostController) {
    val tabs = listOf(
        Tab(Routes.HOME, Routes.HOME, tr("الرئيسية", "Home"), Icons.Rounded.Home),
        Tab("library", Routes.library(), tr("المكتبة", "Library"), Icons.Rounded.AutoStories),
        Tab(Routes.AUDIO, Routes.AUDIO, tr("صوتيات", "Audio"), Icons.Rounded.Headphones),
    )
    val match = tabs.indexOfFirst { route == it.route || (it.route == "library" && route.startsWith("library")) }
    // While the bar slides away (opening a book) the route is none of the tabs: stay where we are.
    var last by remember { mutableIntStateOf(match.coerceAtLeast(0)) }
    if (match >= 0) last = match
    val open: (Int) -> Unit = { i -> if (i != match) nav.openTab(tabs[i].target) }
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(Modifier.padding(start = 20.dp, end = 20.dp, bottom = inset + 10.dp)) {
        when {
            Bam.style == AppStyle.SOFT -> BallBar(tabs, last, open)
            Bam.style.glass -> LiquidBar(tabs, last, open)
            else -> SlideBar(tabs, last, open)
        }
    }
}

/** A dark pill slides inside the bar to the chosen tab, like a switch. */
@Composable
private fun SlideBar(tabs: List<Tab>, selected: Int, onOpen: (Int) -> Unit, glass: Boolean = false) {
    val x by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 0.78f, stiffness = 320f), label = "slide")
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Glass styles: a frosted bar, the chosen tab glows; every tab keeps its name.
    val shape = if (glass) RoundedCornerShape(26.dp) else RoundedCornerShape(50)
    val inner = if (glass) RoundedCornerShape(20.dp) else RoundedCornerShape(50)
    BoxWithConstraints(Modifier.fillMaxWidth().height(if (glass) 70.dp else 64.dp).soft(Tone.DEEP, shape, 10.dp)
            .then(if (glass) Modifier.border(1.dp, Color.White.copy(alpha = 0.16f), shape) else Modifier).padding(6.dp)) {
        val cell = constraints.maxWidth / tabs.size.toFloat()
        Box(
            Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset { IntOffset(((if (rtl) tabs.size - 1 - x else x) * cell).roundToInt(), 0) }
                .width(maxWidth / tabs.size).fillMaxHeight().soft(if (glass) Tone.SELECTED else Tone.NIGHT, inner),
        )
        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { i, t ->
                val on = i == selected
                val alpha by animateFloatAsState(if (on) 1f else 0.6f, label = "tab")
                if (glass) {
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = t.label) { onOpen(i) },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        val tint = if (on) Tone.SELECTED.colors.fg else Bam.Ink.copy(alpha = 0.75f)
                        Icon(t.icon, t.label, tint = tint, modifier = Modifier.size(22.dp))
                        Text(t.label, color = tint, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                    return@forEachIndexed
                }
                Row(
                    Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = t.label) { onOpen(i) },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(t.icon, t.label, tint = Color.White.copy(alpha = alpha), modifier = Modifier.size(22.dp))
                    AnimatedVisibility(on, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                        Text(t.label, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

/** The bar dips under a coral ball; the ball hops to the chosen tab and the bar follows like liquid. */
@Composable
private fun BallBar(tabs: List<Tab>, selected: Int, onOpen: (Int) -> Unit) {
    var to by remember { mutableIntStateOf(selected) }
    var from by remember { mutableFloatStateOf(to.toFloat()) }
    val anim = remember { Animatable(1f) }
    LaunchedEffect(selected) {
        if (selected != to) {
            from = Jump.x(from, to.toFloat(), anim.value)
            to = selected
            anim.snapTo(0f)
        }
        // Also finishes a jump that was cut short by leaving the tabs.
        if (anim.value < 1f) anim.animateTo(1f, tween((640 * (1f - anim.value)).roundToInt(), easing = LinearEasing))
    }

    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dip = 26.dp
    val side = 20.dp
    val barColor = Tone.DEEP.colors.bg
    BoxWithConstraints(Modifier.fillMaxWidth().height(dip + 64.dp)) {
        val density = LocalDensity.current
        val width = constraints.maxWidth.toFloat()
        fun centre(i: Float): Float = with(density) {
            val start = side.toPx() + (width - 2 * side.toPx()) * (i + 0.5f) / tabs.size
            if (rtl) width - start else start
        }

        val shadow = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
        Canvas(Modifier.fillMaxSize()) {
            val p = anim.value
            val top = dip.toPx()
            val r = 32.dp.toPx()
            // On narrow phones the outer tabs sit close to the round ends, so the dip gets narrower.
            val edge = side.toPx() + (width - 2 * side.toPx()) / tabs.size / 2
            val half = (edge - r).coerceIn(33.dp.toPx(), 44.dp.toPx())
            val deep = 33.dp.toPx()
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
                arcTo(Rect(0f, top, 2 * r, top + 2 * r), 180f, 90f, false)
                var x = r
                while (x < size.width - r) { lineTo(x, y(x)); x += step }
                arcTo(Rect(size.width - 2 * r, top, size.width, top + 2 * r), 270f, 180f, false)
                arcTo(Rect(0f, top, 2 * r, top + 2 * r), 90f, 90f, false)
                close()
            }
            if (Build.VERSION.SDK_INT >= 28) drawIntoCanvas {
                shadow.color = barColor.toArgb()
                shadow.setShadowLayer(12.dp.toPx(), 0f, 6.dp.toPx(), 0x38000000)
                it.nativeCanvas.drawPath(path.asAndroidPath(), shadow)
            }
            drawPath(path, barColor)
        }

        Row(Modifier.fillMaxSize().padding(top = dip).padding(horizontal = side)) {
            tabs.forEachIndexed { i, t ->
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = t.label) { onOpen(i) }
                        .padding(top = 11.dp)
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

        val ball = 46.dp
        Box(
            Modifier.align(AbsoluteAlignment.TopLeft)
                .absoluteOffset {
                    val p = anim.value
                    IntOffset(
                        (centre(Jump.x(from, to.toFloat(), p)) - ball.toPx() / 2).roundToInt(),
                        (5.dp.toPx() - 24.dp.toPx() * Jump.lift(p)).roundToInt(),
                    )
                }
                .graphicsLayer {
                    val h = Jump.lift(anim.value)
                    scaleX = 1f - 0.07f * h
                    scaleY = 1f + 0.09f * h
                }
                .size(ball).clip(CircleShape).background(Bam.Coral),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                tabs[to].icon, null, tint = Color.White,
                modifier = Modifier.size(22.dp).graphicsLayer { alpha = if (anim.value >= 1f) 1f else part(anim.value, 0.62f, 0.9f) },
            )
        }
    }
}

/** Opens a book: its page, or straight into reading when the reader chose that in the settings. */
fun NavController.openBook(container: com.bambook.app.AppContainer, id: Long) {
    navigate(if (container.settings.openDirect.value) Routes.reader(id) else Routes.book(id))
}


/**
 * The glass styles' bar, like the liquid glass of new phones: a clear lens sits on the chosen tab. Drag it with a finger
 * and it swells, its rim catches rainbow light and the icon under it grows; let go and it settles on the nearest tab.
 */
@Composable
private fun LiquidBar(tabs: List<Tab>, selected: Int, onOpen: (Int) -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val shape = RoundedCornerShape(32.dp)
    // Lens place in tab units (0 = first tab), and how much it is lifted (0..1) while a finger holds it.
    val at = remember { Animatable(selected.toFloat()) }
    val lift = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(selected) { if (!dragging) at.animateTo(selected.toFloat(), spring(dampingRatio = 0.62f, stiffness = 380f)) }
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(72.dp).soft(Tone.DEEP, shape, 12.dp).border(1.dp, Color.White.copy(alpha = 0.16f), shape),
    ) {
        val pad = with(density) { 6.dp.toPx() }
        val cell = (constraints.maxWidth - 2 * pad) / tabs.size
        // Screen x of a place, and the place under a screen x.
        fun xOf(i: Float) = pad + cell * (if (rtl) tabs.size - 1 - i else i)
        fun placeAt(x: Float): Float {
            val u = ((x - pad) / cell - 0.5f).coerceIn(0f, tabs.size - 1f)
            return if (rtl) tabs.size - 1 - u else u
        }
        val lensW = with(density) { cell.toDp() }
        Box(
            Modifier.fillMaxSize().pointerInput(rtl, tabs.size) {
                detectHorizontalDragGestures(
                    onDragStart = { o ->
                        dragging = true
                        scope.launch { lift.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 500f)) }
                        scope.launch { at.animateTo(placeAt(o.x), spring(stiffness = 900f)) }
                    },
                    onDragEnd = {
                        val i = at.value.roundToInt().coerceIn(0, tabs.size - 1)
                        dragging = false
                        scope.launch { lift.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 300f)) }
                        scope.launch { at.animateTo(i.toFloat(), spring(dampingRatio = 0.6f, stiffness = 420f)) }
                        onOpen(i)
                    },
                    onDragCancel = {
                        dragging = false
                        scope.launch { lift.animateTo(0f) }
                        scope.launch { at.animateTo(selected.toFloat(), spring(dampingRatio = 0.6f)) }
                    },
                ) { change, _ -> scope.launch { at.snapTo(placeAt(change.position.x)) } }
            }.pointerInput(rtl, tabs.size) {
                detectTapGestures { o -> onOpen(placeAt(o.x).roundToInt().coerceIn(0, tabs.size - 1)) }
            },
        ) {
            // The lens: clear glass with a bright rim; held, it grows and the rim turns to rainbow.
            Box(
                Modifier.align(AbsoluteAlignment.CenterLeft)
                    .absoluteOffset { IntOffset(xOf(at.value).roundToInt(), 0) }
                    .width(lensW).fillMaxHeight().padding(vertical = 5.dp)
                    .graphicsLayer {
                        val l = lift.value
                        scaleX = 1f + 0.22f * l
                        scaleY = 1f + 0.30f * l
                        translationY = -6.dp.toPx() * l
                    }
                    .drawBehind {
                        val l = lift.value
                        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
                        drawRoundRect(
                            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f + 0.1f * l), Color.White.copy(alpha = 0.06f))),
                            cornerRadius = r,
                        )
                        // Light caught on the top edge, like curved glass.
                        drawRoundRect(
                            Brush.verticalGradient(0f to Color.White.copy(alpha = 0.55f), 0.35f to Color.Transparent),
                            topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.12f, 2.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(size.width * 0.76f, size.height * 0.4f), cornerRadius = r,
                        )
                        val rim = Brush.sweepGradient(
                            listOf(
                                Color.White.copy(alpha = 0.7f), Color(0xFFFF9EC8).copy(alpha = l), Color(0xFF9EE7FF).copy(alpha = l),
                                Color(0xFFFFF2A0).copy(alpha = l), Color.White.copy(alpha = 0.7f),
                            ),
                        )
                        drawRoundRect(rim, cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(width = (1.2f + 1.3f * l) * this.density))
                    },
            )
            Row(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
                tabs.forEachIndexed { i, t ->
                    // Icons near the lens grow as if seen through it.
                    val near = (1f - abs(at.value - i)).coerceIn(0f, 1f)
                    val on = i == selected
                    val tint = if (near > 0.5f || on && !dragging) Tone.SELECTED.colors.fg else Bam.Ink.copy(alpha = 0.72f)
                    Column(
                        Modifier.weight(1f).fillMaxHeight().graphicsLayer {
                            val g = 1f + near * (0.08f + 0.22f * lift.value)
                            scaleX = g; scaleY = g
                        },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(t.icon, t.label, tint = tint, modifier = Modifier.size(23.dp))
                        Text(t.label, color = tint, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }
    }
}
