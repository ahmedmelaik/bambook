package com.bambook.app.ui.home

import com.bambook.app.ui.components.sideRoom
import com.bambook.app.ui.components.isLow
import com.bambook.app.ui.components.isWide
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.bambook.app.AppContainer
import com.bambook.app.data.AudioBook
import com.bambook.app.data.Book
import com.bambook.app.data.Pace
import com.bambook.app.data.StatsMath
import com.bambook.app.formats.BookFormat
import com.bambook.app.playback.PlayerConnection
import com.bambook.app.security.AppLock
import com.bambook.app.ui.Routes
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.LitDial
import com.bambook.app.ui.components.ProgressLine
import com.bambook.app.ui.components.ReadAloudBadge
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.SectionTitle
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.TypedText
import com.bambook.app.ui.components.narrated
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.i18n.currentHour
import com.bambook.app.ui.i18n.tr
import com.bambook.app.ui.openBook
import com.bambook.app.ui.openTab
import com.bambook.app.ui.stats.minutes
import com.bambook.app.ui.stats.perDay
import com.bambook.app.ui.theme.Bam
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Mime types offered in the system file picker. */
val BOOK_MIME_TYPES = arrayOf("*/*")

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

    val wide = isWide()
    val side = sideRoom(if (wide) 1000.dp else 640.dp)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(bottom = 180.dp)) {
        val top: @Composable () -> Unit = {
            // ================= greeting and two buttons
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                // The hour is read again whenever the app comes back.
                var hour by remember { mutableIntStateOf(currentHour()) }
                LifecycleResumeEffect(Unit) {
                    hour = currentHour()
                    onPauseOrDispose { }
                }
                val userName by container.settings.userName.collectAsStateWithLifecycle()
                TypedText(s.greeting(hour, userName), style = MaterialTheme.typography.headlineSmall, color = Bam.Ink, modifier = Modifier.weight(1f).padding(end = 12.dp))
                val dark = Bam.palette.dark
                RoundButton(
                    if (dark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, s.t("الوضع الليلي", "Dark mode"), Modifier.padding(end = 14.dp), size = 44.dp,
                ) { container.settings.setThemeMode(if (dark) "light" else "dark") }
                Box {
                    RoundButton(Icons.Rounded.MoreHoriz, "menu", size = 44.dp) { menu = true }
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
        }
        val hero: @Composable () -> Unit = {
            // ================= the books, over the card of the one in the middle
            if (carousel.isEmpty()) EmptyHero { pickFiles.launch(BOOK_MIME_TYPES) }
            else BookHero(carousel) { nav.navigate(Routes.reader(it.id)) }
        }
        val cards: @Composable () -> Unit = {
            Column(Modifier.padding(horizontal = 20.dp)) {
                if (importing != null) {
                    Text(s.t("جارٍ استيراد: $importing", "Importing: $importing"), style = MaterialTheme.typography.bodySmall, color = Bam.Muted, maxLines = 1, modifier = Modifier.padding(top = 14.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp), color = Bam.Coral, trackColor = Bam.Stroke)
                }

                // ================= the last audiobook
                NowPlayingCard(
                    lastAudio, player.isPlaying && player.bookId == lastAudio?.id,
                    modifier = Modifier.padding(top = 18.dp),
                    onOpen = { lastAudio?.let { nav.navigate(Routes.player(it.id)) } ?: nav.openTab(Routes.AUDIO) },
                    onPlay = {
                        val b = lastAudio
                        if (b == null) nav.openTab(Routes.AUDIO)
                        else if (player.bookId == b.id) PlayerConnection.toggle()
                        else container.appScope.launch { PlayerConnection.play(context, b, container.audio.getTracks(b.id)) }
                    },
                )

                // ================= today's goal and my quotes, side by side
                val times by remember { container.stats.observe() }.collectAsStateWithLifecycle(emptyList())
                val goal by container.settings.goalMin.collectAsStateWithLifecycle()
                val perDay = remember(times) { times.perDay() }
                val today = java.time.LocalDate.now().toEpochDay()
                // Nothing from a locked book is shown here
                val quotes by remember { container.books.observeAllHighlights() }.collectAsStateWithLifecycle(emptyList())
                val lockedBooks by AppLock.books.collectAsStateWithLifecycle()
                val last = remember(quotes, lockedBooks) { quotes.filter { it.quote.isNotBlank() && "b${it.bookId}" !in lockedBooks }.maxByOrNull { it.createdAt } }
                Row(Modifier.fillMaxWidth().padding(top = 16.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    GoalCard(minutes(perDay[today] ?: 0), goal, StatsMath.streak(perDay, goal * 60_000L, today), Modifier.weight(1f).fillMaxHeight()) { nav.navigate(Routes.STATS) }
                    QuoteCard(last?.quote, quotes.size, Modifier.weight(1f).fillMaxHeight()) { nav.navigate(Routes.QUOTES) }
                }
            }
        }
        // On its side the phone shows the books next to the cards, not above them.
        if (wide) Row(Modifier.padding(horizontal = side)) {
            Column(Modifier.weight(1f)) { hero() }
            Column(Modifier.weight(1f)) {
                top()
                cards()
            }
        } else Column(Modifier.padding(horizontal = side)) {
            top()
            hero()
            cards()
        }

        // ================= recently added, horizontal shelf
        if (books.size > 1) {
            SectionTitle(
                s.t("أحدث الكتب", "Recently added"), Modifier.padding(start = 20.dp + side, end = 20.dp + side, top = 24.dp, bottom = 10.dp),
                action = s.t("الكل", "All"),
            ) { nav.openTab(Routes.library()) }
            val recent = remember(books) { books.sortedByDescending { it.addedAt }.take(12) }
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp + side), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
    }
}

@Composable
private fun GoalCard(done: Int, goal: Int, streak: Int, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.soft(Tone.CARD, RoundedCornerShape(26.dp), 6.dp).clickable(onClick = onClick).padding(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LitDial((done.toFloat() / goal).coerceIn(0f, 1f), Modifier.size(60.dp)) { Text("$done", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.weight(1f))
            Icon(Icons.Rounded.LocalFireDepartment, tr("أيام متتالية", "Day streak"), tint = if (streak > 0) Bam.Coral else Bam.Muted, modifier = Modifier.size(22.dp))
            Text("$streak", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
        }
        Text(
            if (done >= goal) tr("أكملت هدف اليوم", "Today's goal is done") else tr("هدف اليوم", "Today's goal"),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp),
        )
        Text(tr("$done من $goal ${LocalStrings.current.minAr(goal)}", "$done of $goal min"), style = MaterialTheme.typography.bodySmall, color = Bam.Muted, maxLines = 1)
    }
}

private val COVER_W = 176.dp
private val COVER_H = 264.dp

/** How far apart the covers stand; they are wider than this, so they overlap. */
private val PITCH = 105.dp

/** Where the card starts, behind the covers. */
private val CARD_TOP = 148.dp

/**
 * The reader's books side by side, the middle one large, over a card that tells about the middle one: chapter, time left,
 * progress and the button to go on. It turns only when the reader swipes, so the button never changes under the finger.
 */
@Composable
private fun BookHero(books: List<Book>, onOpen: (Book) -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val k = if (isLow()) 0.52f else 1f
    val coverW = COVER_W * k
    val coverH = COVER_H * k
    val cardTop = CARD_TOP * k
    // With enough books the row has no end, so there are covers on both sides from the start.
    val endless = books.size >= 5
    val scope = rememberCoroutineScope()
    // The place in the row: 0 is the first book, 0.5 is half way to the second.
    val at = remember { Animatable(0f) }
    LaunchedEffect(books.size) { if (endless) at.updateBounds(null, null) else at.updateBounds(0f, books.size - 1f) }
    // The book just read moves to the front: show it again.
    LaunchedEffect(books.first().id) { at.snapTo(0f) }
    val middle by remember { derivedStateOf { at.value.roundToInt() } }
    val book = books[middle.mod(books.size)]

    Box(Modifier.fillMaxWidth().padding(top = if (k < 1f) 10.dp else 20.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = cardTop).soft(Tone.CARD, RoundedCornerShape(30.dp), 7.dp)
                .padding(start = 20.dp, end = 20.dp, top = coverH - cardTop + 14.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(book.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val begun = book.progress > 0.005f
            // Read again when the reader comes back from the book.
            val place = remember(book, s) { if (begun) placeIn(context, book, s) else "" }
            val left = remember(book, s) { if (begun) Pace.left(context, book.id, book.progress)?.let { s.left(it) } else null }
            Row {
                Text(
                    place.ifBlank { book.author.ifBlank { BookFormat.valueOf(book.format).label } } + if (left != null) s.comma else "",
                    color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                if (left != null) Text(left, color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            }
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                ProgressLine(book.progress, Modifier.weight(1f))
                Text("${(book.progress * 100).toInt()}%", color = Bam.Coral, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
            }
            HeroButton(if (begun) s.t("تابع القراءة", "Continue reading") else s.t("ابدأ القراءة", "Start reading"), Icons.AutoMirrored.Rounded.MenuBook) { onOpen(book) }
        }

        // Drawn by hand, not with a pager: the covers are wider than the steps between them.
        val pitch = with(LocalDensity.current) { (PITCH * k).toPx() } * if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
        Box(
            Modifier.fillMaxWidth().height(coverH).draggable(
                rememberDraggableState { d -> scope.launch { at.snapTo(at.value - d / pitch) } }, Orientation.Horizontal,
                onDragStopped = { speed ->
                    val now = at.value.roundToInt()
                    val end = (at.value - speed / pitch * 0.12f).roundToInt().coerceIn(now - 3, now + 3)
                    at.animateTo((if (endless) end else end.coerceIn(0, books.size - 1)).toFloat(), spring(dampingRatio = 0.85f, stiffness = 260f))
                },
            ),
            contentAlignment = Alignment.Center,
        ) {
            for (i in middle - 3..middle + 3) if (endless || i in books.indices) key(i) {
                val b = books[i.mod(books.size)]
                val shape = RoundedCornerShape(18.dp)
                Cover(
                    b.coverPath, b.title, author = b.author, radius = 18.dp,
                    modifier = Modifier.zIndex(-(i - middle).absoluteValue.toFloat()).requiredSize(coverW, coverH).graphicsLayer {
                        val away = (i - at.value).absoluteValue
                        val near = away.coerceAtMost(1f)
                        val far = (away - 1f).coerceIn(0f, 1f)
                        val sc = lerp(lerp(1f, 0.81f, near), 0.67f, far)
                        scaleX = sc
                        scaleY = sc
                        translationX = (i - at.value) * pitch
                        translationY = -(9.5.dp.toPx() * near + 2.dp.toPx() * far)
                        alpha = (3f - away).coerceIn(0f, 1f)
                    }.shadow(10.dp, shape).clip(shape).clickable(onClickLabel = b.title) {
                        if (i == middle) onOpen(b) else scope.launch { at.animateTo(i.toFloat(), spring(dampingRatio = 0.85f, stiffness = 260f)) }
                    },
                )
            }
        }
    }
}

/** Where the book is open: its chapter, or the page of a PDF or a comic. */
private fun placeIn(context: Context, book: Book, s: Strings): String {
    Pace.chapter(context, book.id).takeIf { it.isNotBlank() }?.let { return it }
    val n = (book.position.substringBefore(':').toIntOrNull() ?: return "") + 1
    return if (':' in book.position) s.t("الفصل $n", "Chapter $n") else s.t("الصفحة $n", "Page $n")
}

@Composable
private fun HeroButton(text: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp).height(52.dp).soft(Tone.INK, RoundedCornerShape(50), 2.dp).clickable(onClick = onClick).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Tone.INK.colors.fg, modifier = Modifier.size(21.dp))
        Text(text, color = Tone.INK.colors.fg, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(start = 10.dp))
    }
}

/** The last thing the reader highlighted, in their own page's words. */
@Composable
private fun QuoteCard(quote: String?, count: Int, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.soft(Tone.CARD, RoundedCornerShape(26.dp), 6.dp).clickable(onClick = onClick).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.FormatQuote, null, tint = Bam.Coral, modifier = Modifier.size(24.dp))
            Text(tr("اقتباساتي", "My quotes"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(horizontal = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (count > 0) Text("$count", style = MaterialTheme.typography.titleSmall, color = Bam.Muted)
        }
        Text(
            quote ?: tr("اضغط مطولًا على كلمة داخل الكتاب، ثم اختر لونًا لتظليلها.", "Long-press a word in a book, then pick a colour to highlight it."),
            style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content), color = if (quote == null) Bam.Muted else Bam.Ink,
            maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

fun fmtIndex(f: Float): String = if (f % 1f == 0f) f.toInt().toString() else f.toString()

@Composable
private fun EmptyHero(onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 24.dp).soft(Tone.CARD, RoundedCornerShape(30.dp), 7.dp).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.padding(top = 8.dp).size(150.dp, 216.dp).clip(RoundedCornerShape(18.dp)).background(Bam.CreamDeep)
                .border(1.5.dp, Bam.Stroke, RoundedCornerShape(18.dp)).clickable(onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Add, tr("أضف كتبًا", "Add books"), tint = Bam.Coral, modifier = Modifier.size(48.dp)) }
        HeroButton(tr("أضف كتابك الأول", "Add your first book"), Icons.Rounded.Add, onAdd)
    }
}

@Composable
private fun NowPlayingCard(book: AudioBook?, playing: Boolean, modifier: Modifier, onOpen: () -> Unit, onPlay: () -> Unit) {
    val s = LocalStrings.current
    Row(
        modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(26.dp), 6.dp).clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(book?.coverPath, book?.title ?: "Audio", Modifier.size(58.dp), radius = 14.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(book?.title ?: s.t("اختر مجلد كتبك الصوتية", "Pick your audiobooks folder"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val left = book?.takeIf { it.totalDurationMs > 0 && it.progress < 0.98f }?.let { s.comma + s.left((it.totalDurationMs * (1 - it.progress)).toLong()) }.orEmpty()
            Text(
                (if (playing) s.t("قيد التشغيل", "Now playing") else s.t("كتاب صوتي", "Audiobook")) + left,
                color = Bam.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (book != null) ProgressLine(book.progress, Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        RoundButton(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, s.t("تشغيل", "Play"), tone = Tone.HOT, size = 46.dp, onClick = onPlay)
    }
}
