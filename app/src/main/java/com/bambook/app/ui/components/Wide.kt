package com.bambook.app.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Room for two columns: a phone or tablet on its side. */
@Composable
fun isWide(): Boolean = LocalConfiguration.current.let { it.orientation == Configuration.ORIENTATION_LANDSCAPE && it.screenWidthDp >= 600 }

/** Wide but low, as phones are: things must be smaller to be seen without scrolling. */
@Composable
fun isLow(): Boolean = isWide() && LocalConfiguration.current.screenHeightDp < 500

/** Space to leave free on both sides: clear of the camera and the buttons, and no line of content wider than [max]. */
@Composable
fun sideRoom(max: Dp = 640.dp): Dp {
    val dir = LocalLayoutDirection.current
    val bars = WindowInsets.navigationBars.union(WindowInsets.displayCutout).asPaddingValues()
    val clear = maxOf(bars.calculateStartPadding(dir), bars.calculateEndPadding(dir))
    return ((LocalConfiguration.current.screenWidthDp.dp - max) / 2).coerceAtLeast(clear)
}

/** A screen of one column stays in the middle of a wide window. */
@Composable
fun Centred(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().padding(horizontal = sideRoom())) { content() }

/** Width of the tab bar when it stands at the side, with the gap next to it. */
val RAIL = 74.dp

/** A tab's screen: on a low window the tab bar stands at its side, so that it hides nothing. */
@Composable
fun BesideBar(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().padding(start = if (isLow()) RAIL else 0.dp)) { content() }

/** Keeps panels over a book clear of the camera and the buttons at the sides. */
@Composable
fun Modifier.clearSides(): Modifier = windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal))
