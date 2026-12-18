package com.bambook.app.ui.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.Headphones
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import com.bambook.app.ui.components.CoralCircleButton
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.GlassCard
import com.bambook.app.ui.components.MenuTile
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.ProgressLine
import com.bambook.app.ui.components.SectionTitle
import com.bambook.app.ui.components.SmallBadge
import com.bambook.app.ui.components.Waveform
import com.bambook.app.ui.components.placeholderBrush
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.tr
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.absoluteValue

/** Mime types offered in the system file picker. */
val BOOK_MIME_TYPES = arrayOf("*/*")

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

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(bottom = 150.dp),
    ) {
        // ---- top bar
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(Bam.Forest), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.MenuBook, null, tint = Bam.OnDark, modifier = Modifier.size(17.dp))
            }
            Text("  Bambook", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            val dark = Bam.palette.dark
            Box(
                Modifier.padding(end = 10.dp).size(42.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(Bam.Paper)
                    .clickable { container.settings.setThemeMode(if (dark) "light" else "dark") },
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(dark, label = "themeIcon") { d ->
                    Icon(if (d) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, s.t("الوضع الليلي", "Dark mode"), tint = if (d) Bam.Coral else Bam.Ink)
                }
            }
            Box {
                Box(
                    Modifier.size(42.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(Bam.Paper).clickable { menu = true },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.MoreHoriz, "menu") }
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

        // ---- carousel hero
        if (carousel.isEmpty()) {
            EmptyHero { pickFiles.launch(BOOK_MIME_TYPES) }
        } else {
            BookCarousel(carousel, onOpen = { nav.navigate(Routes.reader(it.id)) })
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(
                if (importing != null) s.t("جارٍ استيراد: $importing", "Importing: $importing")
                else s.t("كتبك وكتبك الصوتية في مكان واحد. اقرأ، استمع، وكمّل من حيث توقفت.", "Your books and audiobooks in one place. Read, listen and pick up where you left off."),
                style = MaterialTheme.typography.bodyMedium, color = Bam.Ink.copy(alpha = 0.8f), modifier = Modifier.padding(top = 6.dp),
            )
            if (importing != null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp), color = Bam.Coral, trackColor = Bam.Stroke)

            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(s.t("أضف كتباً", "Add books"), Icons.Rounded.Add, Modifier.weight(1.3f), dark = true, trailing = Icons.AutoMirrored.Rounded.ArrowForward) {
                    pickFiles.launch(BOOK_MIME_TYPES)
                }
                PillButton(s.t("صوتيات", "Audio"), Icons.Rounded.Headphones, Modifier.weight(1f), dark = false) { nav.navigate(Routes.AUDIO) }
            }

            // ---- featured + tiles
            val current = carousel.firstOrNull()
            Row(Modifier.fillMaxWidth().padding(top = 22.dp).height(236.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FeaturedCard(current, Modifier.weight(1.05f).fillMaxHeight()) {
                    current?.let { nav.navigate(Routes.reader(it.id)) } ?: pickFiles.launch(BOOK_MIME_TYPES)
                }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    val pdf = books.count { it.format == "PDF" }
                    val ebooks = books.count { BookFormat.valueOf(it.format).let { f -> f.isReflowable || f == BookFormat.KFX } }
                    val series = books.map { it.series }.filter { it.isNotBlank() }.distinct().size
                    MenuTile(s.t("كتب إلكترونية", "eBooks"), s.books(ebooks), Icons.Rounded.AutoStories, highlighted = true) { nav.navigate(Routes.library("ebook")) }
                    MenuTile(s.t("السلاسل", "Series"), s.t("$series سلسلة", "$series series"), Icons.AutoMirrored.Rounded.LibraryBooks) { nav.navigate(Routes.library("series")) }
                    MenuTile("PDF", s.books(pdf), Icons.Rounded.PictureAsPdf) { nav.navigate(Routes.library("pdf")) }
                }
            }
            val comics = books.count { BookFormat.valueOf(it.format).isComic }
            if (comics > 0) {
                MenuTile(s.t("كوميكس", "Comics"), s.books(comics), Icons.Rounded.CollectionsBookmark, Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    nav.navigate(Routes.library("comic"))
                }
            }

            // ---- now playing
            NowPlayingCard(
                lastAudio, player.isPlaying && player.bookId == lastAudio?.id,
                progress = if (player.bookId == lastAudio?.id && player.durationMs > 0) player.positionMs.toFloat() / player.durationMs else lastAudio?.progress ?: 0f,
                modifier = Modifier.padding(top = 16.dp),
                onOpen = { lastAudio?.let { nav.navigate(Routes.player(it.id)) } ?: nav.navigate(Routes.AUDIO) },
                onPlay = {
                    val b = lastAudio
                    if (b == null) nav.navigate(Routes.AUDIO)
                    else if (player.bookId == b.id) PlayerConnection.toggle()
                    else container.appScope.launch { PlayerConnection.play(context, b, container.audio.getTracks(b.id)) }
                },
            )

            // ---- import folder card
            GlassCard(Modifier.fillMaxWidth().padding(top = 16.dp), radius = 20.dp) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Bam.CoralSoft), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.CreateNewFolder, null, tint = Bam.Coral)
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(s.t("استورد فولدر كامل", "Import a whole folder"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(s.t("نبحث عن كل الكتب داخله تلقائياً", "We find every book inside it"), style = MaterialTheme.typography.bodySmall, color = Bam.Muted)
                    }
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(Bam.Coral).clickable { pickFolder.launch(null) }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(s.t("استيراد", "Import"), color = Color.White, style = MaterialTheme.typography.labelLarge)
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Color.White, modifier = Modifier.padding(start = 4.dp).size(16.dp))
                    }
                }
            }

            // ---- recent covers
            if (books.size > 1) {
                SectionTitle(s.t("أحدث الكتب", "Recently added"), Modifier.padding(top = 22.dp, bottom = 10.dp), action = s.t("الكل", "All")) { nav.navigate(Routes.library()) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val recent = books.sortedByDescending { it.addedAt }.take(4)
                    recent.forEach { b ->
                        Cover(b.coverPath, b.title, Modifier.weight(1f).aspectRatio(0.72f).clickable { nav.navigate(Routes.reader(b.id)) }, radius = 14.dp)
                    }
                    repeat((4 - recent.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Auto-rotating carousel of books in glossy tilted frames, with orbs floating around. */
@Composable
private fun BookCarousel(books: List<Book>, onOpen: (Book) -> Unit) {
    val s = LocalStrings.current
    val pager = rememberPagerState { books.size }
    val scope = rememberCoroutineScope()
    val dragged by pager.interactionSource.collectIsDraggedAsState()

    LaunchedEffect(books.size, dragged) {
        if (books.size < 2 || dragged) return@LaunchedEffect
        while (true) {
            delay(4200)
            pager.animateScrollToPage((pager.currentPage + 1) % books.size)
        }
    }

    Box(Modifier.fillMaxWidth().height(290.dp).padding(top = 6.dp)) {
        Orbs(Modifier.fillMaxSize())
        HorizontalPager(
            pager,
            modifier = Modifier.fillMaxSize(),
            pageSize = PageSize.Fixed(170.dp),
            contentPadding = PaddingValues(horizontal = 95.dp),
            pageSpacing = 4.dp,
            beyondViewportPageCount = 2,
            key = { books[it].id },
        ) { page ->
            val b = books[page]
            val offset = ((pager.currentPage - page) + pager.currentPageOffsetFraction)
            val abs = offset.absoluteValue.coerceIn(0f, 1f)
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val sc = lerp(1f, 0.78f, abs)
                    scaleX = sc; scaleY = sc
                    rotationZ = -5f + 14f * offset.coerceIn(-1f, 1f)
                    alpha = lerp(1f, 0.55f, abs)
                    translationY = lerp(0f, 26.dp.toPx(), abs)
                },
                contentAlignment = Alignment.Center,
            ) {
                GlossyCover(b, Modifier.size(width = 160.dp, height = 228.dp)) {
                    if (page == pager.currentPage) onOpen(b) else scope.launch { pager.animateScrollToPage(page) }
                }
            }
        }
        SmallBadge(
            s.t("تقرأ الآن", "Reading now"),
            Modifier.align(Alignment.CenterStart).offset(x = 10.dp, y = 34.dp),
        )
        // dots
        Row(Modifier.align(Alignment.BottomCenter), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(books.size) { i ->
                val sel = i == pager.currentPage
                Box(Modifier.height(5.dp).width(if (sel) 18.dp else 5.dp).clip(CircleShape).background(if (sel) Bam.Coral else Bam.Stroke))
            }
        }
    }

    // Title of the centred book, animated when the carousel turns.
    val current = books.getOrNull(pager.currentPage)
    AnimatedContent(
        current,
        transitionSpec = { (fadeIn() + slideInVertically { it / 3 }) togetherWith (fadeOut() + slideOutVertically { -it / 3 }) },
        label = "title",
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
    ) { b ->
        if (b != null) Column {
            Text(b.title, style = MaterialTheme.typography.displaySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(
                b.author.ifBlank { null },
                b.series.ifBlank { null }?.let { se -> b.seriesIndex?.let { "$se #${fmtIndex(it)}" } ?: se },
                BookFormat.valueOf(b.format).label,
                "${(b.progress * 100).toInt()}%",
            ).joinToString(" • ")
            Text(meta, color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

fun fmtIndex(f: Float): String = if (f % 1f == 0f) f.toInt().toString() else f.toString()

@Composable
private fun GlossyCover(book: Book, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(40.dp, 20.dp, 46.dp, 24.dp)
    Box(
        modifier.shadow(22.dp, shape, spotColor = Bam.Forest).clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF2F7A57), Bam.Coral.copy(alpha = 0.85f))))
            .padding(5.dp)
            .clip(RoundedCornerShape(36.dp, 16.dp, 42.dp, 20.dp))
            .background(placeholderBrush(book.title))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (book.coverPath != null) {
            AsyncImage(File(book.coverPath), book.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(book.title, color = Bam.OnDark, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(14.dp))
        }
        // glass highlight
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent, Color.Transparent))))
    }
}

@Composable
private fun EmptyHero(onAdd: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
        Orbs(Modifier.fillMaxSize())
        Box(
            Modifier.size(150.dp, 210.dp).shadow(20.dp, RoundedCornerShape(40.dp, 20.dp, 46.dp, 24.dp)).clip(RoundedCornerShape(40.dp, 20.dp, 46.dp, 24.dp))
                .background(Brush.linearGradient(listOf(Bam.Forest, Bam.ForestSoft))).clickable(onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Add, null, tint = Bam.OnDark, modifier = Modifier.size(48.dp)) }
    }
    Text(tr("مكتبتك", "Your library"), style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(horizontal = 20.dp))
}

@Composable
private fun Orbs(modifier: Modifier) {
    Canvas(modifier) {
        val c = Offset(size.width * 0.5f, size.height * 0.48f)
        drawCircle(Brush.radialGradient(listOf(Bam.ForestTint, Color.Transparent), center = c, radius = size.height * 0.75f), radius = size.height * 0.75f, center = c)
        drawArc(Bam.Coral.copy(alpha = 0.55f), 200f, 120f, false, topLeft = Offset(size.width * 0.12f, size.height * 0.02f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.76f, size.height * 0.92f), style = Stroke(1.5f))
        drawArc(Bam.Forest.copy(alpha = 0.45f), 20f, 110f, false, topLeft = Offset(size.width * 0.08f, size.height * 0.06f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.84f, size.height * 0.86f), style = Stroke(1.5f))
        orb(Offset(size.width * 0.84f, size.height * 0.60f), 15f, Bam.Coral)
        orb(Offset(size.width * 0.80f, size.height * 0.08f), 9f, Bam.Coral)
        orb(Offset(size.width * 0.17f, size.height * 0.20f), 11f, Bam.Forest)
        orb(Offset(size.width * 0.88f, size.height * 0.88f), 10f, Bam.Forest)
        orb(Offset(size.width * 0.14f, size.height * 0.78f), 5f, Bam.ForestSoft)
    }
}

private fun DrawScope.orb(center: Offset, r: Float, color: Color) {
    val rr = r * density
    drawCircle(
        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.9f), color, color.copy(alpha = 0.9f)), center = center + Offset(-rr * 0.4f, -rr * 0.4f), radius = rr * 1.6f),
        radius = rr, center = center,
    )
}

@Composable
private fun FeaturedCard(book: Book?, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Box(modifier.shadow(14.dp, shape).clip(shape).background(placeholderBrush(book?.title ?: "x")).clickable(onClick = onClick)) {
        if (book?.coverPath != null) {
            AsyncImage(File(book.coverPath), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Bam.Forest.copy(alpha = 0.55f), Bam.Forest.copy(alpha = 0.92f)))))
        SmallBadge(tr("تابع القراءة", "Continue"), Modifier.padding(10.dp))
        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            Text(
                book?.title ?: tr("أضف أول كتاب", "Add your first book"), color = Color.White,
                style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (book != null) tr("${(book.progress * 100).toInt()}% مكتمل", "${(book.progress * 100).toInt()}% done") else "PDF، EPUB، AZW3، CBR…",
                color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp),
            )
            if (book != null) ProgressLine(book.progress, Modifier.fillMaxWidth(0.7f).padding(top = 8.dp), track = Color.White.copy(alpha = 0.3f))
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(12.dp)) {
            CoralCircleButton(Icons.AutoMirrored.Rounded.ArrowForward, 44.dp, onClick = onClick)
        }
    }
}

@Composable
private fun NowPlayingCard(book: AudioBook?, playing: Boolean, progress: Float, modifier: Modifier, onOpen: () -> Unit, onPlay: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier.fillMaxWidth().shadow(14.dp, shape).clip(shape)
            .background(Brush.horizontalGradient(listOf(Bam.Forest, Color(0xFF10271F))))
            .clickable(onClick = onOpen).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(book?.coverPath, book?.title ?: "Audio", Modifier.size(64.dp), radius = 14.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(if (playing) tr("يُشغَّل الآن", "Now playing") else tr("كتاب صوتي", "Audiobook"), color = Bam.OnDark.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
            Text(book?.title ?: tr("اختر فولدر كتبك الصوتية", "Pick your audiobooks folder"), color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(book?.let { it.author.ifBlank { it.narrator } } ?: "", color = Bam.OnDark.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
        Waveform(progress, Modifier.width(70.dp).height(26.dp), bars = 18)
        Box(
            Modifier.padding(start = 10.dp).size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))
                .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape).clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White)
        }
    }
}
