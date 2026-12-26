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
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.BookmarkAdd
import com.bambook.app.data.Wishes
import androidx.compose.material.icons.rounded.LocalFireDepartment
import com.bambook.app.data.StatsMath
import com.bambook.app.ui.stats.minutes
import com.bambook.app.ui.stats.perDay
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Palette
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bambook.app.ui.i18n.currentHour
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.bambook.app.AppContainer
import com.bambook.app.Edition
import com.bambook.app.data.AudioBook
import com.bambook.app.data.Words
import com.bambook.app.data.Book
import com.bambook.app.formats.BookFormat
import com.bambook.app.playback.PlayerConnection
import com.bambook.app.ui.Routes
import com.bambook.app.ui.openBook
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.ReadAloudBadge
import com.bambook.app.ui.components.narrated
import com.bambook.app.ui.components.LitDial
import com.bambook.app.ui.components.ProgressLine
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.SectionTitle
import com.bambook.app.ui.theme.AppStyle
import com.bambook.app.ui.components.SwipeCapsule
import com.bambook.app.ui.components.Tone
import androidx.compose.ui.unit.sp
import com.bambook.app.ui.components.placeholderBrush
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.tr
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.absoluteValue
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items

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
    val books by remember { container.books.observeAll() }.collectAsStateWithLifecycle(emptyList())
    val audiobooks by remember { container.audio.observeBooks() }.collectAsStateWithLifecycle(emptyList())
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
    var picking by remember { mutableStateOf(false) }
    if (picking) RandomPickDialog(container, nav) { picking = false }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 180.dp)) {
        // ================= hero on a calm, fixed backdrop
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.statusBarsPadding()) {
                // ---- top bar
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Pickbook", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    val dark = Bam.palette.dark
                    if (Edition.PERSONAL) {
                        val paper by container.settings.paper.collectAsStateWithLifecycle()
                        RoundIcon(Modifier.padding(end = 14.dp), onClick = { container.settings.setPaper(!paper) }) {
                            Icon(if (paper) Icons.Rounded.Palette else Icons.Rounded.Contrast, if (paper) s.t("إعادة الألوان", "Back to colours") else s.t("وضع الورق", "Paper mode"), tint = Bam.Ink)
                        }
                    }
                    RoundIcon(Modifier.padding(end = 14.dp), onClick = { picking = true }) { Icon(Icons.Rounded.Casino, s.t("كتاب عشوائي", "A random book"), tint = Bam.Ink) }
                    RoundIcon(Modifier.padding(end = 14.dp), onClick = { container.settings.setThemeMode(if (dark) "light" else "dark") }) {
                        AnimatedContent(dark, label = "themeIcon") { d ->
                            Icon(if (d) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, s.t("الوضع الليلي", "Dark mode"), tint = if (d) Bam.Coral else Bam.Ink)
                        }
                    }
                    Box {
                        RoundIcon(onClick = { menu = true }) { Icon(Icons.Rounded.MoreHoriz, "menu", tint = Bam.Ink) }
                        DropdownMenu(menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(s.t("إضافة ملفات كتب", "Add book files")) }, leadingIcon = { Icon(Icons.Rounded.Add, null) },
                                onClick = { menu = false; pickFiles.launch(BOOK_MIME_TYPES) })
                            DropdownMenuItem(text = { Text(s.t("استيراد مجلد كتب", "Import a books folder")) }, leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null) },
                                onClick = { menu = false; pickFolder.launch(null) })
                            DropdownMenuItem(text = { Text(s.t("الإعدادات واللغة", "Settings & language")) }, leadingIcon = { Icon(Icons.Rounded.Settings, null) },
                                onClick = { menu = false; nav.navigate(Routes.SETTINGS) })
                        }
                    }
                }

                // ---- greeting; the hour is read again whenever the app comes back
                var hour by remember { mutableIntStateOf(currentHour()) }
                LifecycleResumeEffect(Unit) {
                    hour = currentHour()
                    onPauseOrDispose { }
                }
                val userName by container.settings.userName.collectAsStateWithLifecycle()
                com.bambook.app.ui.components.TypedText(
                    s.greeting(hour, userName), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Bam.Greeting, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp),
                )

                // ---- big bold headline
                Text(
                    s.t("ماذا ستقرأ\nاليوم؟", "What will you\nread today?"),
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = MaterialTheme.typography.displaySmall.fontSize * 1.25f, lineHeight = MaterialTheme.typography.displaySmall.lineHeight * 1.15f),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp),
                )

                // ---- days in a row
                val days by remember { container.stats.observe() }.collectAsStateWithLifecycle(emptyList())
                val row = com.bambook.app.ui.streak(days)
                if (row >= 2) Row(
                    Modifier.padding(start = 20.dp, top = 8.dp).soft(Tone.CORAL, RoundedCornerShape(50), 2.dp).padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("🔥", fontSize = 15.sp)
                    Text(
                        " " + s.t(if (row == 2) "يومان متتاليان" else if (row <= 10) "$row أيام متتالية" else "$row يومًا متتاليًا", "$row days in a row"),
                        color = Tone.CORAL.colors.fg, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                    )
                }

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
                    text = if (current != null) s.t("تابع القراءة", "Continue reading") else s.t("أضف كتابك الأول", "Add your first book"),
                    icon = if (current != null) Icons.AutoMirrored.Rounded.MenuBook else Icons.Rounded.Add,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
                ) { current?.let { nav.navigate(Routes.reader(it.id)) } ?: pickFiles.launch(BOOK_MIME_TYPES) }
            }
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            // ================= reading stats
            val reading = books.count { it.progress > 0.005f && it.progress < 0.98f }
            val finished = books.count { it.progress >= 0.98f }
            val total = books.size.coerceAtLeast(1)
            Row(Modifier.fillMaxWidth().padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                StatDial(reading, reading.toFloat() / total, s.t("قيد القراءة", "Reading"), Modifier.weight(1f)) { nav.navigate(Routes.library("reading")) }
                StatDial(books.size, if (books.isEmpty()) 0f else 1f, s.t("كل الكتب", "All books"), Modifier.weight(1.35f)) { nav.navigate(Routes.library()) }
                StatDial(finished, finished.toFloat() / total, s.t("المكتملة", "Finished"), Modifier.weight(1f)) { nav.navigate(Routes.library("done")) }
            }

            // ================= today's goal
            val times by remember { container.stats.observe() }.collectAsStateWithLifecycle(emptyList())
            val goal by container.settings.goalMin.collectAsStateWithLifecycle()
            val perDay = remember(times) { times.perDay() }
            val today = java.time.LocalDate.now().toEpochDay()
            GoalCard(minutes(perDay[today] ?: 0), goal, StatsMath.streak(perDay, goal * 60_000L, today), Modifier.padding(top = 22.dp)) { nav.navigate(Routes.STATS) }

            // ================= colourful category cards
            SectionTitle(s.t("الأقسام", "Collections"), Modifier.padding(top = 24.dp, bottom = 10.dp))
            val pdf = books.count { it.format == "PDF" }
            val ebooks = books.count { BookFormat.valueOf(it.format).let { f -> f.isReflowable || f == BookFormat.KFX } }
            val series = books.map { it.series }.filter { it.isNotBlank() }.distinct().size
            val comics = books.count { BookFormat.valueOf(it.format).isComic }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                CategoryCard(s.t("كتب إلكترونية", "eBooks"), s.books(ebooks), Icons.Rounded.AutoStories, TileGreen, Modifier.weight(1f).height(112.dp)) {
                    nav.navigate(Routes.library("ebook"))
                }
                CategoryCard(s.t("السلاسل", "Series"), s.t("$series سلسلة", "$series series"), Icons.AutoMirrored.Rounded.LibraryBooks, TileCoral, Modifier.weight(1f).height(112.dp)) {
                    nav.navigate(Routes.library("series"))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                CategoryCard("PDF", s.books(pdf), Icons.Rounded.PictureAsPdf, TileSun, Modifier.weight(1f).height(112.dp)) {
                    nav.navigate(Routes.library("pdf"))
                }
                CategoryCard(s.t("كوميكس", "Comics"), s.books(comics), Icons.Rounded.CollectionsBookmark, TileLilac, Modifier.weight(1f).height(112.dp)) {
                    nav.navigate(Routes.library("comic"))
                }
            }

            val quotes by remember { container.books.observeAllHighlights() }.collectAsStateWithLifecycle(emptyList())
            WideCard(s.t("اقتباساتي", "My quotes"), s.t("التظليل والملاحظات: ${quotes.size}", "Highlights and notes: ${quotes.size}"), Icons.Rounded.FormatQuote, Modifier.padding(top = 14.dp)) {
                nav.navigate(Routes.QUOTES)
            }
            val words by Words.all.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { Words.load(context) }
            val due = words.count { it.due <= System.currentTimeMillis() }
            WideCard(s.t("كلماتي", "My words"), if (due > 0) s.t("للمراجعة: $due", "To practise: $due") else s.t("الكلمات: ${words.size}", "Words: ${words.size}"), Icons.Rounded.Spellcheck, Modifier.padding(top = 14.dp)) {
                nav.navigate(Routes.WORDS)
            }

            val wishes by Wishes.all.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { Wishes.load(context) }
            WideCard(s.t("أريد قراءته", "Want to read"), s.books(wishes.size), Icons.Rounded.BookmarkAdd, Modifier.padding(top = 14.dp)) { nav.navigate(Routes.WISHES) }
            WideCard(s.t("كتب مجانية", "Free books"), s.t("كلاسيكيات وكتب مفتوحة", "Classics and open books"), Icons.Rounded.Public, Modifier.padding(top = 14.dp)) { nav.navigate(Routes.FREE) }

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
                    Column(Modifier.width(112.dp).clickable { nav.openBook(container, b.id) }) {
                        Box {
                            Cover(b.coverPath, b.title, author = b.author, modifier = Modifier.fillMaxWidth().aspectRatio(0.68f).shadow(8.dp, RoundedCornerShape(16.dp)), radius = 16.dp)
                            if (narrated(b.id)) ReadAloudBadge(Modifier.align(Alignment.BottomEnd).padding(6.dp))
                        }
                        Text(b.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        if (b.author.isNotBlank()) Text(b.author, style = MaterialTheme.typography.bodySmall, color = Bam.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // ================= import folder card
        Column(Modifier.padding(horizontal = 20.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 22.dp).soft(Tone.CARD, RoundedCornerShape(26.dp), 6.dp).clickable { pickFolder.launch(null) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.CreateNewFolder, null, tint = Bam.Coral, modifier = Modifier.size(26.dp))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(s.t("استورد مجلدًا كاملًا", "Import a whole folder"), style = MaterialTheme.typography.titleMedium)
                    Text(s.t("نبحث عن جميع الكتب بداخله", "We find every book inside it"), style = MaterialTheme.typography.bodySmall, color = Bam.Muted)
                }
            }
        }
    }
}

@Composable
private fun RoundIcon(modifier: Modifier = Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier.size(42.dp).soft(Tone.LIGHT, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Number inside a lit dial; the glowing arc is its share of the whole library. */
@Composable
private fun StatDial(value: Int, fraction: Float, label: String, modifier: Modifier, onClick: () -> Unit) {
    LitDial(fraction, modifier, onClick = onClick) { d ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val size = with(LocalDensity.current) { (d * (if (value > 999) 0.19f else 0.24f)).toSp() }
            Text("$value", fontSize = size, lineHeight = size * 1.1f, fontWeight = FontWeight.SemiBold, color = Bam.Ink, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = Bam.Muted, maxLines = 1, modifier = Modifier.offset(y = if (LocalStrings.current.isRtl) -(d * 0.05f) else 0.dp))
        }
    }
}

@Composable
private fun GoalCard(done: Int, goal: Int, streak: Int, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(26.dp), 6.dp).clickable(onClick = onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        LitDial((done.toFloat() / goal).coerceIn(0f, 1f), Modifier.size(78.dp)) { Text("$done", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(if (done >= goal) tr("أكملت هدف اليوم", "Today's goal is done") else tr("هدف اليوم", "Today's goal"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(tr("$done من $goal دقيقة", "$done of $goal min"), style = MaterialTheme.typography.bodySmall, color = Bam.Muted)
        }
        Icon(Icons.Rounded.LocalFireDepartment, tr("أيام متتالية", "Day streak"), tint = if (streak > 0) Bam.Coral else Bam.Muted, modifier = Modifier.size(24.dp))
        Text("$streak", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, end = 6.dp))
    }
}

@Composable
private fun WideCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(26.dp), 6.dp).clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Bam.Coral, modifier = Modifier.size(26.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(horizontal = 14.dp), maxLines = 1)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Bam.Muted, maxLines = 1)
    }
}

@Composable
private fun CategoryCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, modifier: Modifier, onClick: () -> Unit) {
    // Pastel tile in the matte style; in the soft style a raised tile with a tinted icon.
    val soft = Bam.style == AppStyle.SOFT
    val glass = Bam.style.glass
    val shape = RoundedCornerShape(26.dp)
    val fg = if (soft || glass) Bam.Ink else TileInk
    val surface = when {
        // Glass: a frosted tile tinted with the tile's own colour, like the Lotus cards.
        glass -> modifier.soft(Tone.CARD, shape, 6.dp).background(Brush.verticalGradient(listOf(color.copy(alpha = if (Bam.palette.dark) 0.32f else 0.75f), color.copy(alpha = if (Bam.palette.dark) 0.06f else 0.3f))))
        soft -> modifier.soft(Tone.CARD, shape, 6.dp)
        else -> modifier.clip(shape).background(color)
    }
    Column(surface.clickable(onClick = onClick).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(24.dp))
            Spacer(Modifier.weight(1f))
            Text(subtitle, color = fg.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        Text(title, color = fg, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                },
                contentAlignment = Alignment.Center,
            ) {
                // Side cards fade with a page-coloured veil: real alpha would cut or double their shadow.
                val veil = Bam.Cream.copy(alpha = 0.4f * abs)
                val card = Modifier.size(width = 204.dp, height = 300.dp).drawWithContent {
                    drawContent()
                    drawRoundRect(veil, cornerRadius = CornerRadius(30.dp.toPx()))
                }
                TallBookCard(b, card) {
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
        modifier.shadow(12.dp, shape, spotColor = Color.Black).clip(shape)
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
            if (book.progress > 0.005f) ProgressLine(book.progress, Modifier.fillMaxWidth(0.6f).padding(top = 8.dp), track = Color.White.copy(alpha = 0.3f), bar = Bam.CoralOnDark)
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
                Text(tr("أضف كتبًا", "Add books"), color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun NowPlayingCard(book: AudioBook?, playing: Boolean, progress: Float, modifier: Modifier, onOpen: () -> Unit, onPlay: () -> Unit) {
    Row(
        modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(26.dp), 6.dp).clickable(onClick = onOpen).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(book?.coverPath, book?.title ?: "Audio", Modifier.size(64.dp), radius = 17.dp)
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            Text(if (playing) tr("قيد التشغيل", "Now playing") else tr("كتاب صوتي", "Audiobook"), color = Bam.Muted, style = MaterialTheme.typography.labelSmall)
            Text(book?.title ?: tr("اختر مجلد كتبك الصوتية", "Pick your audiobooks folder"), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            ProgressLine(progress, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        RoundButton(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tr("تشغيل", "Play"), tone = Tone.HOT, size = 48.dp, onClick = onPlay)
    }
}
