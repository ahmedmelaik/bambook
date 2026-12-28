package com.bambook.app.ui

import androidx.compose.foundation.layout.navigationBarsPadding
import com.bambook.app.ui.components.clearSides
import com.bambook.app.ui.components.isLow
import com.bambook.app.ui.components.BesideBar
import androidx.compose.foundation.layout.widthIn
import com.bambook.app.ui.components.Centred
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.bambook.app.AppContainer
import com.bambook.app.playback.PlayerConnection
import com.bambook.app.ui.audio.AudioEditScreen
import com.bambook.app.ui.library.EnrichScreen
import com.bambook.app.ui.audio.AudioLibraryScreen
import com.bambook.app.ui.audio.AudioPlayerScreen
import com.bambook.app.ui.audio.AudioSeriesScreen
import android.widget.Toast
import com.bambook.app.ui.audio.MiniPlayer
import com.bambook.app.ui.audio.message
import com.bambook.app.ui.home.HomeScreen
import com.bambook.app.ui.i18n.AppLang
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.library.BookEditScreen
import com.bambook.app.ui.library.LibraryScreen
import com.bambook.app.ui.library.QuotesScreen
import com.bambook.app.ui.library.WordsScreen
import com.bambook.app.ui.reader.ReaderScreen
import com.bambook.app.security.AppLock
import com.bambook.app.ui.library.WishScreen
import com.bambook.app.ui.settings.SettingsScreen
import com.bambook.app.ui.stats.StatsScreen
import com.bambook.app.ui.theme.Bam
import com.bambook.app.ui.welcome.WelcomeScreen
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val LIBRARY = "library?filter={filter}"
    const val AUDIO = "audio"
    const val SETTINGS = "settings"
    const val ENRICH = "enrich"
    const val READER = "reader/{id}?mark={mark}"
    const val BOOK_EDIT = "book/{id}/edit"
    const val BOOK = "bookpage/{id}"
    const val PLAYER = "player/{id}"
    const val AUDIO_EDIT = "audio/{id}/edit"
    const val AUDIO_SERIES = "audioseries/{name}"

    fun library(filter: String = "") = "library?filter=$filter"
    const val QUOTES = "quotes"
    const val STATS = "stats"
    const val ME = "me"
    const val WORDS = "words"
    const val WISHES = "wishes"
    const val FREE = "free"
    const val ABOUT = "about"
    const val ABOUT_PAGE = "about/{page}"
    fun about(page: com.bambook.app.ui.about.AboutPage) = "about/${page.name}"
    fun reader(id: Long, mark: Long = 0) = "reader/$id?mark=$mark"
    fun bookEdit(id: Long) = "book/$id/edit"
    fun book(id: Long) = "bookpage/$id"
    fun player(id: Long) = "player/$id"
    fun audioSeries(name: String) = "audioseries/${Uri.encode(name)}"
    fun audioEdit(id: Long) = "audio/$id/edit"
}

@Composable
fun BambookRoot(container: AppContainer, incomingUri: MutableState<List<Uri>>, incomingTarget: MutableState<String>, lang: AppLang) {
    val strings = remember(lang) { Strings(lang) }
    CompositionLocalProvider(
        LocalStrings provides strings,
        LocalLayoutDirection provides if (lang.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
    ) {
        val welcomed by container.settings.welcomed.collectAsStateWithLifecycle()
        Crossfade(welcomed, label = "welcome") { done ->
            if (done) Box(Modifier.fillMaxSize()) {
                RootContent(container, incomingUri, incomingTarget)
                val locked by AppLock.locked.collectAsStateWithLifecycle()
                if (locked) LockedScreen("Pickbook", strings.t("استخدم قفل هاتفك للدخول.", "Use your phone's lock to come in.")) { AppLock.unlockApp() }
            }
            else Surface(Modifier.fillMaxSize(), color = Bam.Cream, contentColor = Bam.Ink) { WelcomeScreen(container) }
        }
    }
}

@Composable
private fun RootContent(container: AppContainer, incomingUri: MutableState<List<Uri>>, incomingTarget: MutableState<String>) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route.orEmpty()
    val player by PlayerConnection.state.collectAsStateWithLifecycle()

    val words = LocalStrings.current
    LaunchedEffect(words) { setShortcuts(context, words) }
    // "A random book" from the app icon. Never over the lock: it shows titles.
    var picking by remember { mutableStateOf(false) }
    val locked by AppLock.locked.collectAsStateWithLifecycle()
    if (picking && !locked) com.bambook.app.ui.home.RandomPickDialog(container, nav) { picking = false }

    LaunchedEffect(Unit) {
        runCatching { PlayerConnection.connect(context) }
        com.bambook.app.data.ReadAloud.load(context)
        container.appScope.launch { container.books.detectSeries() }
        container.appScope.launch { runCatching { container.books.dropOldGuests() } }
        container.appScope.launch { container.audio.addChaptersOnce() }
    }

    // A failed file must never look like a dead Play button.
    val strings = LocalStrings.current
    LaunchedEffect(player.error, player.bookId) {
        player.error?.let { Toast.makeText(context, it.message(strings), Toast.LENGTH_LONG).show() }
    }

    // "Open with Pickbook" from a file manager.
    val incoming = incomingUri.value
    LaunchedEffect(incoming) {
        if (incoming.isNotEmpty()) {
            incomingUri.value = emptyList()
            scope.launch {
                // One file is opened to be read, and the reader offers to add it. Several sent together are meant for the library.
                if (incoming.size == 1) {
                    val id = container.books.openGuest(incoming[0])
                    if (id != null) nav.navigate(Routes.reader(id))
                    else Toast.makeText(context, strings.t("تعذر فتح هذا الملف", "Could not open this file"), Toast.LENGTH_LONG).show()
                    return@launch
                }
                val ids = container.books.importUris(incoming)
                if (ids.size == 1) nav.navigate(Routes.reader(ids.first())) else if (ids.isNotEmpty()) nav.navigate(Routes.library())
            }
        }
    }

    // The home screen widget, the reminder and the shortcuts of the app icon.
    val target = incomingTarget.value
    LaunchedEffect(target) {
        if (target.isEmpty()) return@LaunchedEffect
        incomingTarget.value = ""
        val part = target.split(':')
        // Runs on its own: clearing the target ends this effect.
        scope.launch {
            val listening = PlayerConnection.state.value
            suspend fun listen(id: Long, play: Boolean) {
                val b = container.audio.getBook(id) ?: return
                nav.navigate(Routes.player(id)) { launchSingleTop = true }
                if (play && !(listening.bookId == id && listening.isPlaying)) PlayerConnection.play(context, b, container.audio.getTracks(id))
            }
            when (part[0]) {
                "random" -> picking = true
                "continue" -> {
                    // A finished book only when there is nothing else to go on with.
                    val last = container.database.bookDao().getAll().filter { it.lastOpenedAt > 0 }.maxWithOrNull(compareBy({ it.finishedAt == 0L }, { it.lastOpenedAt }))
                    if (last != null) nav.navigate(Routes.reader(last.id)) { launchSingleTop = true } else nav.openTab(Routes.library())
                }
                "listen" -> {
                    val last = container.database.audioDao().allBooks().filter { it.lastPlayedAt > 0 }.maxByOrNull { it.lastPlayedAt }
                    if (last != null) listen(last.id, true) else nav.openTab(Routes.AUDIO)
                }
                "book" -> part.getOrNull(1)?.toLongOrNull()?.let { container.books.get(it) }?.let { nav.navigate(Routes.reader(it.id)) { launchSingleTop = true } }
                else -> part.getOrNull(1)?.toLongOrNull()?.let { listen(it, part.getOrNull(2) == "play") }
            }
        }
    }

    val showBar = route == Routes.HOME || route.startsWith("library") || route == Routes.AUDIO || route == Routes.ME
    Surface(Modifier.fillMaxSize(), color = Bam.Cream, contentColor = Bam.Ink) { Box(Modifier.fillMaxSize()) {
        if (Bam.style.glass) com.bambook.app.ui.theme.Backdrop(Bam.style, Bam.palette.dark)
        NavHost(nav, startDestination = Routes.HOME, modifier = Modifier.fillMaxSize()) {
            composable(Routes.HOME) { BesideBar { HomeScreen(container, nav) } }
            composable(Routes.LIBRARY, arguments = listOf(navArgument("filter") { type = NavType.StringType; defaultValue = "" })) {
                BesideBar { LibraryScreen(container, nav, it.arguments?.getString("filter").orEmpty()) }
            }
            composable(Routes.ENRICH) { Centred { EnrichScreen(container) { nav.popBackStack() } } }
            composable(Routes.AUDIO) { BesideBar { AudioLibraryScreen(container, nav) } }
            composable(Routes.SETTINGS) { Centred { SettingsScreen(container, onBack = { nav.popBackStack() }, onAbout = { nav.navigate(Routes.ABOUT) }) } }
            composable(Routes.ABOUT) { Centred { com.bambook.app.ui.about.AboutScreen(nav) } }
            composable(Routes.ABOUT_PAGE, arguments = listOf(navArgument("page") { type = NavType.StringType })) {
                Centred { com.bambook.app.ui.about.AboutPageScreen(com.bambook.app.ui.about.AboutPage.valueOf(it.arguments!!.getString("page")!!)) { nav.popBackStack() } }
            }
            composable(Routes.ME) { BesideBar { com.bambook.app.ui.me.MeScreen(container, nav) } }
            composable(Routes.STATS) { Centred { StatsScreen(container, nav) } }
            composable(Routes.WORDS) { Centred { WordsScreen(nav) } }
            composable(Routes.WISHES) { Centred { WishScreen(container, nav) } }
            composable(Routes.FREE) { Centred { com.bambook.app.ui.library.FreeBooksScreen(container, nav) } }
            composable(Routes.QUOTES) { Centred { QuotesScreen(container, nav) } }
            composable(Routes.READER, arguments = listOf(navArgument("id") { type = NavType.LongType }, navArgument("mark") { type = NavType.LongType; defaultValue = 0L })) {
                val id = it.arguments!!.getLong("id")
                BookGate("b$id") {
                    ReaderScreen(container, id, it.arguments!!.getLong("mark"), onAudio = { a -> nav.navigate(Routes.player(a)) { popUpTo(Routes.READER) { inclusive = true } } }, onBack = { nav.popBackStack() })
                }
            }
            composable(Routes.BOOK, arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                com.bambook.app.ui.library.BookScreen(container, nav, it.arguments!!.getLong("id"))
            }
            composable(Routes.BOOK_EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                Centred { BookEditScreen(container, it.arguments!!.getLong("id"), onBack = { nav.popBackStack() }) }
            }
            composable(Routes.PLAYER, arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                val id = it.arguments!!.getLong("id")
                BookGate("a$id") { AudioPlayerScreen(container, id, nav) }
            }
            composable(Routes.AUDIO_SERIES, arguments = listOf(navArgument("name") { type = NavType.StringType })) {
                Centred { AudioSeriesScreen(container, it.arguments?.getString("name").orEmpty(), nav) }
            }
            composable(Routes.AUDIO_EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                Centred {
                    AudioEditScreen(
                        container, it.arguments!!.getLong("id"), onBack = { nav.popBackStack() },
                        onFolderChanged = { if (!nav.popBackStack(Routes.AUDIO, inclusive = false)) nav.openTab(Routes.AUDIO) },
                    )
                }
            }
        }

        // Keeps scrolled content from running under the clock and the status icons.
        if (showBar) Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(
            // On the glass styles it fades out, so no edge shows across the backdrop.
            if (Bam.style.glass) androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Bam.Cream.copy(alpha = 0.85f), Bam.Cream.copy(alpha = 0f)))
            else androidx.compose.ui.graphics.SolidColor(Bam.Cream),
        ))

        // A low window has no height to spare: the bar stands at the side there.
        val low = isLow()
        if (low) AnimatedVisibility(showBar, Modifier.align(Alignment.CenterStart).clearSides().padding(start = 14.dp, top = 18.dp), enter = fadeIn(), exit = fadeOut()) {
            BottomBar(route, nav, standing = true)
        }
        AnimatedVisibility(
            visible = showBar,
            enter = slideInVertically(spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(Modifier.widthIn(max = 480.dp)) {
                AnimatedVisibility(player.bookId > 0 && route != Routes.HOME, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
                    Box(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)) {
                        MiniPlayer(player, onOpen = { nav.navigate(Routes.player(player.bookId)) })
                    }
                }
                if (low) Box(Modifier.navigationBarsPadding().padding(bottom = 4.dp)) else BottomBar(route, nav)
            }
        }
        com.bambook.app.ui.reader.LookupHost()
        CelebrationHost(container)
    } }
}
