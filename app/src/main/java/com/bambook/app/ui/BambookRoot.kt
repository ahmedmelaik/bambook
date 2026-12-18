package com.bambook.app.ui

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.bambook.app.AppContainer
import com.bambook.app.playback.PlayerConnection
import com.bambook.app.ui.audio.AudioEditScreen
import com.bambook.app.ui.audio.AudioLibraryScreen
import com.bambook.app.ui.audio.AudioPlayerScreen
import com.bambook.app.ui.audio.MiniPlayer
import com.bambook.app.ui.home.HomeScreen
import com.bambook.app.ui.i18n.AppLang
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.i18n.tr
import com.bambook.app.ui.library.BookEditScreen
import com.bambook.app.ui.library.LibraryScreen
import com.bambook.app.ui.reader.ReaderScreen
import com.bambook.app.ui.settings.SettingsScreen
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val LIBRARY = "library?filter={filter}"
    const val AUDIO = "audio"
    const val SETTINGS = "settings"
    const val READER = "reader/{id}"
    const val BOOK_EDIT = "book/{id}/edit"
    const val PLAYER = "player/{id}"
    const val AUDIO_EDIT = "audio/{id}/edit"

    fun library(filter: String = "") = "library?filter=$filter"
    fun reader(id: Long) = "reader/$id"
    fun bookEdit(id: Long) = "book/$id/edit"
    fun player(id: Long) = "player/$id"
    fun audioEdit(id: Long) = "audio/$id/edit"
}

@Composable
fun BambookRoot(container: AppContainer, incomingUri: MutableState<List<Uri>>, lang: AppLang) {
    val strings = remember(lang) { Strings(lang) }
    CompositionLocalProvider(
        LocalStrings provides strings,
        LocalLayoutDirection provides if (lang == AppLang.AR) LayoutDirection.Rtl else LayoutDirection.Ltr,
    ) { RootContent(container, incomingUri) }
}

@Composable
private fun RootContent(container: AppContainer, incomingUri: MutableState<List<Uri>>) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route.orEmpty()
    val player by PlayerConnection.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        runCatching { PlayerConnection.connect(context) }
        container.appScope.launch { container.books.detectSeries() }
    }

    // "Open with Bambook" from a file manager.
    val incoming = incomingUri.value
    LaunchedEffect(incoming) {
        if (incoming.isNotEmpty()) {
            incomingUri.value = emptyList()
            scope.launch {
                val ids = container.books.importUris(incoming)
                if (ids.size == 1) nav.navigate(Routes.reader(ids.first())) else if (ids.isNotEmpty()) nav.navigate(Routes.library())
            }
        }
    }

    val showBar = route == Routes.HOME || route.startsWith("library") || route == Routes.AUDIO
    Surface(Modifier.fillMaxSize(), color = Bam.Cream, contentColor = Bam.Ink) { Box(Modifier.fillMaxSize()) {
        NavHost(nav, startDestination = Routes.HOME, modifier = Modifier.fillMaxSize()) {
            composable(Routes.HOME) { HomeScreen(container, nav) }
            composable(Routes.LIBRARY, arguments = listOf(navArgument("filter") { type = NavType.StringType; defaultValue = "" })) {
                LibraryScreen(container, nav, it.arguments?.getString("filter").orEmpty())
            }
            composable(Routes.AUDIO) { AudioLibraryScreen(container, nav) }
            composable(Routes.SETTINGS) { SettingsScreen(container, onBack = { nav.popBackStack() }) }
            composable(Routes.READER, arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                ReaderScreen(container, it.arguments!!.getLong("id"), onBack = { nav.popBackStack() })
            }
            composable(Routes.BOOK_EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                BookEditScreen(container, it.arguments!!.getLong("id"), onBack = { nav.popBackStack() })
            }
            composable(Routes.PLAYER, arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                AudioPlayerScreen(container, it.arguments!!.getLong("id"), nav)
            }
            composable(Routes.AUDIO_EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                AudioEditScreen(container, it.arguments!!.getLong("id"), onBack = { nav.popBackStack() })
            }
        }

        AnimatedVisibility(
            visible = showBar,
            enter = slideInVertically(spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
                AnimatedVisibility(player.bookId > 0 && route != Routes.HOME, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
                    MiniPlayer(player, onOpen = { nav.navigate(Routes.player(player.bookId)) })
                }
                BottomBar(route, nav)
            }
        }
    } }
}

/** Floating pill bar; a coral indicator springs between tabs and the active label grows in. */
@Composable
private fun BottomBar(route: String, nav: NavHostController) {
    data class Tab(val route: String, val target: String, val label: String, val icon: ImageVector)
    val tabs = listOf(
        Tab(Routes.HOME, Routes.HOME, tr("الرئيسية", "Home"), Icons.Rounded.Home),
        Tab("library", Routes.library(), tr("المكتبة", "Library"), Icons.Rounded.AutoStories),
        Tab(Routes.AUDIO, Routes.AUDIO, tr("صوتيات", "Audio"), Icons.Rounded.Headphones),
    )
    val selectedIndex = tabs.indexOfFirst { route.startsWith(it.route) }.coerceAtLeast(0)
    val shape = RoundedCornerShape(50)
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(top = 8.dp).height(62.dp)
            .shadow(18.dp, shape, spotColor = Bam.Forest)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Bam.Forest, Color(0xFF10271F))))
            .border(1.dp, Bam.Coral.copy(alpha = 0.45f), shape)
            .padding(6.dp),
    ) {
        val tabWidth = maxWidth / tabs.size
        val indicatorOffset by animateDpAsState(
            tabWidth * selectedIndex,
            spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
            label = "indicator",
        )
        Box(
            Modifier.offset(x = indicatorOffset).width(tabWidth).fillMaxHeight()
                .shadow(10.dp, shape, spotColor = Bam.Coral).clip(shape)
                .background(Brush.linearGradient(listOf(Color(0xFFF58A6E), Bam.Coral))),
        )
        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { i, t ->
                val selected = i == selectedIndex
                val iconScale by animateFloatAsState(
                    if (selected) 1.15f else 1f,
                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                    label = "icon",
                )
                Row(
                    Modifier.weight(1f).fillMaxHeight().clip(shape)
                        .clickable(remember { MutableInteractionSource() }, indication = null) {
                            if (!selected) nav.navigate(t.target) {
                                popUpTo(Routes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(t.icon, t.label, tint = if (selected) Color.White else Bam.OnDark.copy(alpha = 0.75f), modifier = Modifier.size(21.dp).scale(iconScale))
                    AnimatedVisibility(selected, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                        Text("  " + t.label, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}
