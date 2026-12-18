package com.bambook.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import android.net.Uri
import com.bambook.app.AppContainer
import com.bambook.app.playback.PlayerConnection
import com.bambook.app.ui.audio.AudioEditScreen
import com.bambook.app.ui.audio.AudioLibraryScreen
import com.bambook.app.ui.audio.AudioPlayerScreen
import com.bambook.app.ui.audio.MiniPlayer
import com.bambook.app.ui.home.HomeScreen
import com.bambook.app.ui.library.BookEditScreen
import com.bambook.app.ui.library.LibraryScreen
import com.bambook.app.ui.reader.ReaderScreen
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val LIBRARY = "library?filter={filter}"
    const val AUDIO = "audio"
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
fun BambookRoot(container: AppContainer, incomingUri: MutableState<Uri?>) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route.orEmpty()
    val player by PlayerConnection.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { runCatching { PlayerConnection.connect(context) } }

    // "Open with Bambook" from a file manager.
    val incoming = incomingUri.value
    LaunchedEffect(incoming) {
        if (incoming != null) {
            incomingUri.value = null
            scope.launch {
                container.books.importUris(listOf(incoming)).firstOrNull()?.let { nav.navigate(Routes.reader(it)) }
            }
        }
    }

    val showBar = route == Routes.HOME || route.startsWith("library") || route == Routes.AUDIO
    Box(Modifier.fillMaxSize().background(Bam.Cream)) {
        NavHost(nav, startDestination = Routes.HOME, modifier = Modifier.fillMaxSize()) {
            composable(Routes.HOME) { HomeScreen(container, nav) }
            composable(Routes.LIBRARY, arguments = listOf(navArgument("filter") { type = NavType.StringType; defaultValue = "" })) {
                LibraryScreen(container, nav, it.arguments?.getString("filter").orEmpty())
            }
            composable(Routes.AUDIO) { AudioLibraryScreen(container, nav) }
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
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
                if (player.bookId > 0 && route != Routes.HOME) {
                    MiniPlayer(player, onOpen = { nav.navigate(Routes.player(player.bookId)) })
                }
                BottomBar(route, nav)
            }
        }
    }
}

@Composable
private fun BottomBar(route: String, nav: NavHostController) {
    data class Tab(val route: String, val target: String, val label: String, val icon: ImageVector)
    val tabs = listOf(
        Tab(Routes.HOME, Routes.HOME, "الرئيسية", Icons.Rounded.Home),
        Tab("library", Routes.library(), "المكتبة", Icons.Rounded.AutoStories),
        Tab(Routes.AUDIO, Routes.AUDIO, "صوتيات", Icons.Rounded.Headphones),
    )
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp)
            .shadow(16.dp, shape)
            .clip(shape)
            .background(Bam.Forest)
            .border(1.dp, Bam.Coral.copy(alpha = 0.5f), shape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { t ->
            val selected = route.startsWith(t.route)
            Row(
                Modifier.weight(1f).clip(shape)
                    .background(if (selected) Bam.Coral else Color.Transparent)
                    .clickable {
                        if (!selected) nav.navigate(t.target) {
                            popUpTo(Routes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(t.icon, t.label, tint = Bam.Cream, modifier = Modifier.size(20.dp))
                if (selected) Text("  " + t.label, color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

