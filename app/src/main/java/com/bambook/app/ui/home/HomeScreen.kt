package com.bambook.app.ui.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.bambook.app.AppContainer
import com.bambook.app.data.AudioBook
import com.bambook.app.data.Book
import com.bambook.app.formats.BookFormat
import com.bambook.app.playback.PlayerConnection
import com.bambook.app.ui.Routes
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.ProgressLine
import com.bambook.app.ui.components.SectionTitle
import com.bambook.app.ui.components.Waveform
import com.bambook.app.ui.components.placeholderBrush
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.tr
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.absoluteValue
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.draw.blur
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight

/** Mime types offered in the system file picker. */
val BOOK_MIME_TYPES = arrayOf("*/*")

/** Colourful category card colours (same in light and dark mode; text on them is always dark). */
private val TileGreen = Color(0xFFB9D9C3)
private val TileCoral = Color(0xFFF7B5A3)
private val TileSun = Color(0xFFF5D27A)
private val TileLilac = Color(0xFFC9BEF5)
private val TileInk = Color(0xFF1B1F1C)

@Composable
fun HomeScreen(container: AppContainer, nav: NavController) {
    val books by container.books.observeAll().collectAsStateWithLifecycle(emptyList())
    val audiobooks by container.audio.observeBooks().collectAsStateWithLifecycle(emptyList())
    val importing by container.books.importing.collectAsStateWithLifecycle()
    val player by PlayerConnection.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val s = LocalStrings.current

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) container.appScope.launch {
            val ids = container.books.importUris(uris)
            if (ids.size == 1) nav.navigate(Routes.reader(ids.first()))
        }
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) container.appScope.launch { container.books.importFolder(uri) }
    }

    // Carousel: books being read first, then the newest.
    val carousel = remember(books) {
        (books.filter { it.lastOpenedAt > 0 }.sortedByDescending { it.lastOpenedAt } + books.sortedByDescending { it.addedAt })
            .distinctBy { it.id }.take(8)
    }
    val lastAudio = audiobooks.firstOrNull { it.id == player.bookId } ?: audiobooks.firstOrNull()
    var menu by remember { mutableStateOf(false) }
    var heroBook by remember { mutableStateOf<Book?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 150.dp)) {
        // ================= immersive hero: background takes the colours of the centred cover
        Box(Modifier.fillMaxWidth()) {
            HeroBackdrop(heroBook ?: carousel.firstOrNull(), Modifier.matchParentSize())
            Column(Modifier.statusBarsPadding()) {
                // ---- top bar
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(TileInk), contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Rounded.MenuBook, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Text("  Bambook", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    val dark = Bam.palette.dark
                    RoundIcon(Modifier.padding(end = 10.dp), onClick = { container.settings.setThemeMode(if (dark) "light" else "dark") }) {
                        AnimatedContent(dark, label = "themeIcon") { d ->
                            Icon(if (d) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, s.t("الوضع الليلي", "Dark mode"), tint = if (d) Bam.Coral else Bam.Ink)
                        }
                    }
                    Box {
                        RoundIcon(onClick = { menu = true }) { Icon(Icons.Rounded.MoreHoriz, "menu", tint = Bam.Ink) }
                        DropdownMenu(menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(s.t("إضافة ملفات كتب", "Add book files")) }, leadingIcon = { Icon(Icons.Rounded.Add, null) },
                                onClick = { menu = false; pickFiles.launch(BOOK_MIME_TYPES) })
                            DropdownMenuItem(text = { Text(s.t("استيراد فولدر كتب", "Import a books folder")) }, leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null) },
                                onClick = { menu = false; pickFolder.launch(null) })
                            DropdownMenuItem(text = { Text(s.t("الإعدادات واللغة", "Settings & language")) }, leadingIcon = { Icon(Icons.Rounded.Settings, null) },
                                onClick = { menu = false; nav.navigate(Routes.SETTINGS) })
                        }
                    }
                }

                // ---- big bold headline
                Text(
                    s.t("هتقرا إيه\nالنهارده؟", "What will you\nread today?"),
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = MaterialTheme.typography.displaySmall.fontSize * 1.25f, lineHeight = MaterialTheme.typography.displaySmall.lineHeight * 1.15f),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp),
                )

                if (carousel.isEmpty()) {
                    EmptyHero { pickFiles.launch(BOOK_MIME_TYPES) }
                } else {
                    BookCarousel(carousel, onCurrent = { heroBook = it }, onOpen = { nav.navigate(Routes.reader(it.id)) })
                }

                if (importing != null) {
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        Text(s.t("جارٍ استيراد: $importing", "Importing: $importing"), style = MaterialTheme.typography.bodySmall, color = Bam.Muted, maxLines = 1)
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp), color = Bam.Coral, trackColor = Bam.Stroke)
                    }
                }

                // ---- "continue reading >>>" capsule
                val current = heroBook ?: carousel.firstOrNull()
                SwipeCapsule(
                    text = if (current != null) s.t("تابع القراءة", "Continue reading") else s.t("أضف أول كتاب", "Add your first book"),
                    icon = if (current != null) Icons.AutoMirrored.Rounded.MenuBook else Icons.Rounded.Add,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
                ) { current?.let { nav.navigate(Routes.reader(it.id)) } ?: pickFiles.launch(BOOK_MIME_TYPES) }
            }
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            // ================= reading stats
            val reading = books.count { it.progress > 0.005f && it.progress < 0.98f }
            val finished = books.count { it.progress >= 0.98f }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard(reading.toString(), s.t("بتقراها", "Reading"), Icons.Rounded.Bolt, Modifier.weight(1f))
                StatCard(finished.toString(), s.t("خلصتها", "Finished"), Icons.Rounded.CheckCircle, Modifier.weight(1f))
                StatCard(books.size.toString(), s.t("كل الكتب", "All books"), Icons.Rounded.AutoStories, Modifier.weight(1f))
            }

            // ================= colourful category cards
            SectionTitle(s.t("الأقسام", "Collections"), Modifier.padding(top = 24.dp, bottom = 10.dp))
            val pdf = books.count { it.format == "PDF" }
            val ebooks = books.count { BookFormat.valueOf(it.format).let { f -> f.isReflowable || f == BookFormat.KFX } }
            val series = books.map { it.series }.filter { it.isNotBlank() }.distinct().size
            val comics = books.count { BookFormat.valueOf(it.format).isComic }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CategoryCard(s.t("كتب إلكترونية", "eBooks"), s.books(ebooks), Icons.Rounded.AutoStories, TileGreen, Modifier.weight(1f).height(150.dp)) {
                    nav.navigate(Routes.library("ebook"))
                }
                CategoryCard(s.t("السلاسل", "Series"), s.t("$series سلسلة", "$series series"), Icons.AutoMirrored.Rounded.LibraryBooks, TileCoral, Modifier.weight(1f).height(150.dp)) {
                    nav.navigate(Routes.library("series"))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CategoryCard("PDF", s.books(pdf), Icons.Rounded.PictureAsPdf, TileSun, Modifier.weight(1f).height(150.dp)) {
                    nav.navigate(Routes.library("pdf"))
                }
                CategoryCard(s.t("كوميكس", "Comics"), s.books(comics), Icons.Rounded.CollectionsBookmark, TileLilac, Modifier.weight(1f).height(150.dp)) {
                    nav.navigate(Routes.library("comic"))
                }
            }

            // ================= now playing
            NowPlayingCard(
                lastAudio, player.isPlaying && player.bookId == lastAudio?.id,
                progress = if (player.bookId == lastAudio?.id && player.durationMs > 0) player.positionMs.toFloat() / player.durationMs else lastAudio?.progress ?: 0f,
                modifier = Modifier.padding(top = 18.dp),
                onOpen = { lastAudio?.let { nav.navigate(Routes.player(it.id)) } ?: nav.navigate(Routes.AUDIO) },
                onPlay = {
                    val b = lastAudio
                    if (b == null) nav.navigate(Routes.AUDIO)
                    else if (player.bookId == b.id) PlayerConnection.toggle()
                    else container.appScope.launch { PlayerConnection.play(context, b, container.audio.getTracks(b.id)) }
                },
            )
        }

        // ================= recently added, horizontal shelf
        if (books.size > 1) {
            SectionTitle(
                s.t("أحدث الكتب", "Recently added"), Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 10.dp),
                action = s.t("الكل", "All"),
            ) { nav.navigate(Routes.library()) }
            val recent = remember(books) { books.sortedByDescending { it.addedAt }.take(12) }
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(recent, key = { it.id }) { b ->
                    Column(Modifier.width(112.dp).clickable { nav.navigate(Routes.reader(b.id)) }) {
                        Cover(b.coverPath, b.title, Modifier.fillMaxWidth().aspectRatio(0.68f).shadow(8.dp, RoundedCornerShape(16.dp)), radius = 16.dp)
                        Text(b.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        if (b.author.isNotBlank()) Text(b.author, style = MaterialTheme.typography.bodySmall, color = Bam.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // ================= import folder card
        Column(Modifier.padding(horizontal = 20.dp)) {
            val shape = RoundedCornerShape(26.dp)
            Row(
                Modifier.fillMaxWidth().padding(top = 20.dp).clip(shape).background(TileInk).clickable { pickFolder.launch(null) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(Bam.Coral), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.CreateNewFolder, null, tint = Color.White)
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(s.t("استورد فولدر كامل", "Import a whole folder"), style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(s.t("بندوّر على كل الكتب اللي جواه", "We find every book inside it"), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.65f))
                }
                Chevrons(Color.White)
            }
        }
    }
}

/** Blurred, tinted copy of the current cover that fades into the page background. */
@Composable
private fun HeroBackdrop(book: Book?, modifier: Modifier) {
    Box(modifier) {
        Crossfade(book, animationSpec = tween(700), label = "backdrop", modifier = Modifier.fillMaxSize()) { b ->
            Box(Modifier.fillMaxSize().background(placeholderBrush(b?.title ?: "Bambook"))) {
                if (b?.coverPath != null) {
                    AsyncImage(
                        File(b.coverPath), null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.3f; scaleY = 1.3f }.blur(70.dp),
                    )
                }
            }
        }
        // soften and fade into the page colour
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Bam.Cream.copy(alpha = 0.55f),
                    0.55f to Bam.Cream.copy(alpha = 0.7f),
                    1f to Bam.Cream,
                ),
            ),
        )
    }
}

@Composable
private fun RoundIcon(modifier: Modifier = Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier.size(42.dp).clip(CircleShape).background(Bam.Paper.copy(alpha = 0.85f))
            .border(1.dp, Bam.Stroke.copy(alpha = 0.6f), CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** ">>>" chevrons that point in the reading direction. */
@Composable
private fun Chevrons(color: Color) {
    // Auto-mirrored icon: already points left in Arabic.
    Row {
        listOf(0.35f, 0.65f, 1f).forEach { a ->
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = color.copy(alpha = a), modifier = Modifier.size(20.dp).offset(x = (-8).dp))
        }
    }
}

/** Dark capsule with a white circle at the start and ">>>" at the end. */
@Composable
private fun SwipeCapsule(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().height(62.dp).shadow(14.dp, RoundedCornerShape(50), spotColor = TileInk).clip(RoundedCornerShape(50))
            .background(TileInk).clickable(onClick = onClick).padding(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = TileInk, modifier = Modifier.size(22.dp))
        }
        Text(text, color = Color.White, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(horizontal = 16.dp))
        Chevrons(Color.White)
        Spacer(Modifier.width(10.dp))
    }
}

@Composable
private fun StatCard(value: String, label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.clip(shape).background(Bam.Paper).border(1.dp, Bam.Stroke, shape).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(Bam.ForestTint), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Bam.Forest, modifier = Modifier.size(18.dp))
        }
        Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = Bam.Muted, maxLines = 1)
    }
}

@Composable
private fun CategoryCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Box(modifier.clip(shape).background(color).clickable(onClick = onClick)) {
        // big faded icon as decoration
        Icon(
            icon, null, tint = TileInk.copy(alpha = 0.08f),
            modifier = Modifier.size(110.dp).align(Alignment.BottomEnd).offset(x = 22.dp, y = 22.dp).graphicsLayer { rotationZ = -12f },
        )
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(TileInk), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(title, color = TileInk, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(subtitle, color = TileInk.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Box(Modifier.size(28.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = TileInk, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

/** Auto-rotating carousel of tall cards (cover + title on it), Apple-Invites style. */
@Composable
private fun BookCarousel(books: List<Book>, onCurrent: (Book) -> Unit, onOpen: (Book) -> Unit) {
    val pager = rememberPagerState { books.size }
    val scope = rememberCoroutineScope()
    val dragged by pager.interactionSource.collectIsDraggedAsState()

    LaunchedEffect(books.size, dragged) {
        if (books.size < 2 || dragged) return@LaunchedEffect
        while (true) {
            delay(4500)
            pager.animateScrollToPage((pager.currentPage + 1) % books.size)
        }
    }
    LaunchedEffect(pager.currentPage, books) { books.getOrNull(pager.currentPage)?.let(onCurrent) }

    Column {
        HorizontalPager(
            pager,
            modifier = Modifier.fillMaxWidth().height(330.dp).padding(top = 14.dp),
            pageSize = PageSize.Fixed(214.dp),
            contentPadding = PaddingValues(horizontal = 80.dp),
            pageSpacing = 0.dp,
            beyondViewportPageCount = 2,
            key = { books[it].id },
        ) { page ->
            val b = books[page]
            val offset = ((pager.currentPage - page) + pager.currentPageOffsetFraction)
            val abs = offset.absoluteValue.coerceIn(0f, 1f)
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val sc = lerp(1f, 0.82f, abs)
                    scaleX = sc; scaleY = sc
                    rotationZ = 6f * offset.coerceIn(-1f, 1f)
                    alpha = lerp(1f, 0.6f, abs)
                },
                contentAlignment = Alignment.Center,
            ) {
                TallBookCard(b, Modifier.size(width = 204.dp, height = 300.dp)) {
                    if (page == pager.currentPage) onOpen(b) else scope.launch { pager.animateScrollToPage(page) }
                }
            }
        }
        Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(books.size) { i ->
                val sel = i == pager.currentPage
                Box(Modifier.height(5.dp).width(if (sel) 18.dp else 5.dp).clip(CircleShape).background(if (sel) (if (Bam.palette.dark) Bam.Coral else TileInk) else Bam.Muted.copy(alpha = 0.4f)))
            }
        }
    }
}

fun fmtIndex(f: Float): String = if (f % 1f == 0f) f.toInt().toString() else f.toString()

@Composable
private fun TallBookCard(book: Book, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Box(
        modifier.shadow(24.dp, shape, spotColor = Color.Black).clip(shape)
            .background(placeholderBrush(book.title)).clickable(onClick = onClick),
    ) {
        if (book.coverPath != null) {
            AsyncImage(File(book.coverPath), book.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
        // progress chip
        Text(
            if (book.progress > 0.005f) "${(book.progress * 100).toInt()}%" else tr("جديد", "New"),
            color = Color.White, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(12.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.35f))
                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
        )
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(book.title, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(
                book.author.ifBlank { null },
                book.series.ifBlank { null }?.let { se -> book.seriesIndex?.let { "$se #${fmtIndex(it)}" } ?: se },
            ).joinToString(" • ").ifBlank { BookFormat.valueOf(book.format).label }
            Text(meta, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (book.progress > 0.005f) ProgressLine(book.progress, Modifier.fillMaxWidth(0.6f).padding(top = 8.dp), track = Color.White.copy(alpha = 0.3f))
        }
    }
}

@Composable
private fun EmptyHero(onAdd: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(190.dp, 270.dp).shadow(20.dp, RoundedCornerShape(30.dp)).clip(RoundedCornerShape(30.dp))
                .background(Brush.linearGradient(listOf(Bam.Forest, Bam.Coral))).clickable(onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(52.dp))
                Text(tr("أضف كتب", "Add books"), color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun NowPlayingCard(book: AudioBook?, playing: Boolean, progress: Float, modifier: Modifier, onOpen: () -> Unit, onPlay: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Box(modifier.fillMaxWidth().shadow(16.dp, shape).clip(shape).background(Bam.Forest).clickable(onClick = onOpen)) {
        if (book?.coverPath != null) {
            AsyncImage(File(book.coverPath), null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize().blur(40.dp).graphicsLayer { alpha = 0.55f })
        }
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Bam.Forest.copy(alpha = 0.9f), Color(0xFF0E1F18).copy(alpha = 0.75f)))))
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(book?.coverPath, book?.title ?: "Audio", Modifier.size(72.dp), radius = 18.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(if (playing) tr("يُشغَّل الآن", "Now playing") else tr("كتاب صوتي", "Audiobook"), color = Bam.OnDark.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                Text(book?.title ?: tr("اختر فولدر كتبك الصوتية", "Pick your audiobooks folder"), color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(book?.let { it.author.ifBlank { it.narrator } } ?: "", color = Bam.OnDark.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                Waveform(progress, Modifier.fillMaxWidth().height(22.dp).padding(top = 6.dp), bars = 26)
            }
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(Color.White).clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = TileInk, modifier = Modifier.size(28.dp))
            }
        }
    }
}
