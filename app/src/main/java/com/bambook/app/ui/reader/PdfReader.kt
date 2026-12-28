package com.bambook.app.ui.reader

import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.graphics.RectF
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.bambook.app.formats.PreparedBook
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.bambook.app.data.Highlight
import com.bambook.app.formats.ChapterText
import com.bambook.app.speech.Speech
import com.bambook.app.speech.SpeechBook
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Thread-safe wrapper: PdfRenderer allows only one open page at a time. */
private class PdfDoc(pfd: ParcelFileDescriptor) {
    private val renderer = PdfRenderer(pfd)
    private val mutex = Mutex()
    val pageCount = renderer.pageCount
    val aspects = FloatArray(pageCount) { 0f }

    suspend fun aspect(i: Int): Float = mutex.withLock {
        if (aspects[i] == 0f) withContext(Dispatchers.IO) {
            renderer.openPage(i).use { aspects[i] = it.width.toFloat() / it.height }
        }
        aspects[i]
    }

    suspend fun render(i: Int, widthPx: Int): Bitmap = mutex.withLock {
        withContext(Dispatchers.IO) {
            renderer.openPage(i).use { p ->
                aspects[i] = p.width.toFloat() / p.height
                val w = widthPx.coerceIn(200, 2200)
                val h = (w / aspects[i]).toInt().coerceAtLeast(1)
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                    it.eraseColor(AColor.WHITE)
                    p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            }
        }
    }

    /** Links of page [i]. Android 15 can find them itself but misses links by name and written-out addresses, so it only helps when PdfBox cannot. */
    suspend fun links(pdf: PreparedBook.Pdf, i: Int): List<PdfLink> = withContext(Dispatchers.IO) { PdfText.links(pdf, i) }
        ?: if (Build.VERSION.SDK_INT >= 35) mutex.withLock { withContext(Dispatchers.IO) { renderer.openPage(i).use { linksOf(it) } } } else emptyList()

    @RequiresApi(35)
    private fun linksOf(p: PdfRenderer.Page): List<PdfLink> {
        fun share(r: RectF) = RectF(r.left / p.width, r.top / p.height, r.right / p.width, r.bottom / p.height)
        return p.gotoLinks.flatMap { l -> l.bounds.map { PdfLink(share(it), page = l.destination.pageNumber) } } +
            p.linkContents.flatMap { l -> l.bounds.map { PdfLink(share(it), address = l.uri.toString()) } }
    }

    /** Waits for the page being drawn: closing under it throws, and the file would stay open. */
    fun close() { CoroutineScope(Dispatchers.IO).launch { mutex.withLock { runCatching { renderer.close() } } } }
}

private val INVERT = ColorFilter.colorMatrix(
    ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)),
)

/** Lies over a page: a touch on a link opens it, anywhere else it goes on to the page. */
@Composable
private fun PageLinks(links: List<PdfLink>, onOpen: (PdfLink) -> Unit) {
    if (links.isEmpty()) return
    val s = com.bambook.app.ui.i18n.LocalStrings.current
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
        links.forEach { l ->
            // A little larger than the words, for the finger.
            Box(
                Modifier.absoluteOffset(maxWidth * l.box.left - 3.dp, maxHeight * l.box.top - 3.dp)
                    .size(maxWidth * l.box.width() + 6.dp, maxHeight * l.box.height() + 6.dp)
                    .semantics { contentDescription = l.address ?: s.t("صفحة ${l.page + 1}", "Page ${l.page + 1}") }
                    .clickable(role = Role.Button) { onOpen(l) },
            )
        }
    }
}

@OptIn(FlowPreview::class)
@Composable
fun PdfReader(host: ReaderHost, pdf: PreparedBook.Pdf) {
    val book = host.book
    val context = androidx.compose.ui.platform.LocalContext.current
    val s = com.bambook.app.ui.i18n.LocalStrings.current
    val bookmarks by host.bookmarks.collectAsStateWithLifecycle(emptyList())
    var navSheet by remember { mutableStateOf(false) }
    val doc = remember { PdfDoc(pdf.file.open()) }
    remember { PdfText.load(context) }
    DisposableEffect(Unit) { onDispose { doc.close(); PdfText.close(pdf) } }
    val count = doc.pageCount
    val highlights by host.highlights.collectAsStateWithLifecycle(emptyList())
    val speech by Speech.state.collectAsStateWithLifecycle()
    val speaking = speech.bookId == book.id
    var openMark by remember { mutableStateOf<Highlight?>(null) }
    var searching by remember { mutableStateOf(false) }
    val search = remember { BookSearch(count, { i -> PdfText.of(pdf, i) }, { s.t("صفحة ${it + 1}", "Page ${it + 1}") }) }
    var boxes by remember { mutableStateOf<Pair<Int, List<android.graphics.RectF>>?>(null) }
    val start = (host.openAt?.chapter ?: book.position.toIntOrNull() ?: 0).coerceIn(0, (count - 1).coerceAtLeast(0))
    val list = rememberLazyListState(start)
    val scope = rememberCoroutineScope()
    var chrome by remember { mutableStateOf(false) }
    val prefs = remember { ReaderPrefs(context) }
    var night by remember { mutableStateOf(prefs.pdfNight) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var firstAspect by remember { mutableFloatStateOf(0.707f) }
    var sliderValue by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(Unit) { if (count > 0) runCatching { doc.aspect(0) }.onSuccess { firstAspect = it } }
    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex }.debounce(400).collect { i ->
            host.save(if (count <= 1) 1f else i.toFloat() / (count - 1), i.toString())
        }
    }

    // Where the reader was before each link inside the book; the phone's back button returns there.
    val trail = remember { mutableStateListOf<Pair<Int, Int>>() }
    BackHandler(trail.isNotEmpty()) { val (page, offset) = trail.removeAt(trail.lastIndex); scope.launch { list.scrollToItem(page, offset) } }

    var comfort by remember { mutableStateOf(false) }
    if (comfort) ComfortSheet { comfort = false }
    PageBars(night)
    VolumeTurns { next -> scope.launch { list.animateScrollToItem((list.firstVisibleItemIndex + if (next) 1 else -1).coerceIn(0, (count - 1).coerceAtLeast(0))) } }

    LaunchedEffect(speaking, speech.chapter) { if (speaking && speech.sentence != null && list.firstVisibleItemIndex != speech.chapter) list.scrollToItem(speech.chapter) }

    BoxWithConstraints(Modifier.fillMaxSize().background(if (night) androidx.compose.ui.graphics.Color(0xFF1B1F1D) else androidx.compose.ui.graphics.Color(0xFFE9E3D8))) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }.toInt()
        val maxOffset = widthPx * (scale - 1f) / 2f
        val bottomBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        // Pages stay below the clock and the other icons of the phone, also while they scroll or are zoomed.
        Box(Modifier.fillMaxSize().statusBarsPadding().clipToBounds()) {
            LazyColumn(
                state = list,
                contentPadding = PaddingValues(top = 8.dp, bottom = 8.dp + bottomBar),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { chrome = !chrome },
                            onDoubleTap = { if (scale > 1f) { scale = 1f; offsetX = 0f } else scale = 2f },
                        )
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.size >= 2) {
                                    scale = (scale * event.calculateZoom()).coerceIn(1f, 4f)
                                    event.changes.forEach { it.consume() }
                                } else if (scale > 1f) {
                                    offsetX += event.calculatePan().x
                                }
                                val lim = widthPx * (scale - 1f) / 2f
                                offsetX = offsetX.coerceIn(-lim, lim)
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offsetX.coerceIn(-maxOffset, maxOffset) },
            ) {
                items(count, key = { it }) { i ->
                    val bmp by produceState<Bitmap?>(null, i, widthPx) {
                        value = runCatching { doc.render(i, (widthPx * 1.5f).toInt()) }.getOrNull()
                    }
                    val aspect = doc.aspects[i].takeIf { it > 0f } ?: firstAspect
                    Box(Modifier.fillMaxWidth().padding(horizontal = 6.dp).aspectRatio(aspect).background(androidx.compose.ui.graphics.Color.White)) {
                        bmp?.let {
                            Image(it.asImageBitmap(), "page ${i + 1}", Modifier.fillMaxSize(), colorFilter = if (night) INVERT else null)
                        }
                        // A page that only flies past is not searched for links.
                        val links by produceState(emptyList<PdfLink>(), i) { delay(300); value = runCatching { doc.links(pdf, i) }.getOrDefault(emptyList()) }
                        PageLinks(links) { l ->
                            if (l.address != null) openLink(context, s, l.address)
                            else if (l.page in 0 until count) {
                                trail += list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
                                scope.launch { list.scrollToItem(l.page) }
                            }
                        }
                        boxes?.takeIf { it.first == i }?.second?.let { found ->
                            Canvas(Modifier.fillMaxSize()) {
                                found.forEach { r ->
                                    drawRect(Bam.Coral.copy(alpha = 0.35f), Offset(r.left * size.width, r.top * size.height), Size((r.right - r.left) * size.width, (r.bottom - r.top) * size.height))
                                }
                            }
                        }
                        if (highlights.any { it.chapter == i }) Icon(
                            Icons.Rounded.EditNote, s.t("ملاحظة", "Note"), tint = Bam.Coral,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).size(30.dp).clickable { openMark = highlights.first { it.chapter == i } },
                        )
                    }
                }
            }
        }

        val current = list.firstVisibleItemIndex
        if (speaking && !chrome) SpeechBar(speech, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 8.dp))
        ReaderChrome(
            visible = chrome,
            title = book.title,
            heading = s.t("صفحة ${(sliderValue?.let { (it * (count - 1)).toInt() } ?: current) + 1} من $count", "Page ${(sliderValue?.let { (it * (count - 1)).toInt() } ?: current) + 1} of $count"),
            subtitle = s.t("اسحب للانتقال إلى صفحة", "Drag to jump to a page"),
            progress = if (count <= 1) 1f else current.toFloat() / (count - 1),
            onBack = host.onBack,
            actions = {
                val marked = bookmarks.any { it.position == current.toString() }
                ChromeIcon(if (marked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, s.t("علامة", "Bookmark"), if (marked) Bam.Coral else Tone.FLOAT.colors.fg) {
                    if (!marked) host.addBookmark(current.toString(), s.t("صفحة ${current + 1}", "Page ${current + 1}"), if (count <= 1) 1f else current.toFloat() / (count - 1))
                    else bookmarks.filter { it.position == current.toString() }.forEach { host.deleteBookmark(it) }
                }
                ChromeIcon(Icons.Rounded.EditNote, s.t("ملاحظة على الصفحة", "Note on this page")) {
                    openMark = highlights.firstOrNull { it.chapter == current }
                        ?: Highlight(bookId = book.id, chapter = current, start = 0, end = 0, quote = "", label = s.t("صفحة ${current + 1}", "Page ${current + 1}"), progress = if (count <= 1) 1f else current.toFloat() / (count - 1))
                }
                ChromeIcon(Icons.Rounded.Share, s.t("مشاركة", "Share")) { host.share(context, s) }
            },
            detail = {
                ReaderSlider(
                    sliderValue ?: (if (count <= 1) 0f else current.toFloat() / (count - 1)),
                    onChange = { sliderValue = it },
                    onDone = {
                        val target = ((sliderValue ?: 0f) * (count - 1)).toInt()
                        sliderValue = null
                        scope.launch { list.scrollToItem(target) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            tools = {
                Chip(s.t("العلامات", "Bookmarks"), false, icon = Icons.AutoMirrored.Rounded.List, tone = Tone.NIGHT) { navSheet = true }
                Chip(
                    if (night) s.t("نهاري", "Light") else s.t("ليلي", "Night"), false,
                    icon = if (night) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, tone = Tone.NIGHT,
                ) { night = !night; prefs.pdfNight = night }
                RoundButton(Icons.Rounded.BrightnessMedium, s.t("راحة القراءة", "Reading comfort"), tone = Tone.NIGHT) { comfort = true }
            },
            more = {
                if (host.audio != null) Chip(s.t("استماع", "Listen"), false, icon = Icons.Rounded.Headphones, tone = Tone.NIGHT) { host.listen(context, current, 0f) }
                Chip(s.t("بحث", "Search"), false, icon = Icons.Rounded.Search, tone = Tone.NIGHT) { searching = true }
                Chip(
                    if (speaking) s.t("إيقاف القراءة", "Stop reading") else s.t("اقرأ لي", "Read to me"), false, icon = Icons.AutoMirrored.Rounded.VolumeUp, tone = Tone.NIGHT,
                ) {
                    chrome = false
                    if (speaking) Speech.stop(context)
                    else Speech.start(context, SpeechBook(book.id, book.title, count, book.fileName, book.coverPath, { s.t("صفحة ${it + 1}", "Page ${it + 1}") }) { i -> ChapterText.sentences(PdfText.of(pdf, i).replace(Regex("\\s*\\R\\s*"), " ")) }, current, 0)
                }
            },
        )
    }
    if (navSheet) {
        NavSheet(
            toc = null, currentToc = 0, bookmarks = bookmarks, startOnBookmarks = true,
            onToc = {}, onBookmark = { b -> navSheet = false; scope.launch { list.scrollToItem(b.position.toIntOrNull() ?: 0) } },
            onDeleteBookmark = { host.deleteBookmark(it) }, onDismiss = { navSheet = false },
            highlights = highlights, onHighlight = { h -> navSheet = false; scope.launch { list.scrollToItem(h.chapter) } }, onEditHighlight = { h -> navSheet = false; openMark = h },
        )
    }
    openMark?.let { h ->
        HighlightSheet(
            h, book.title, book.author, book.coverPath, onSave = { openMark = null; if (it.note.isNotBlank()) host.saveHighlight(it) else if (h.id != 0L) host.deleteHighlight(h) },
            onDelete = if (h.id == 0L) null else ({ openMark = null; host.deleteHighlight(h) }), onDismiss = { openMark = null },
        )
    }
    if (searching) SearchSheet(
        search, onOpen = { m ->
            searching = false; chrome = false
            scope.launch {
                list.scrollToItem(m.chapter)
                boxes = m.chapter to withContext(Dispatchers.IO) { runCatching { PdfText.boxes(pdf, m.chapter, search.query.trim()) }.getOrDefault(emptyList()) }
            }
        },
        onDismiss = { searching = false },
    )
    if (speaking) speech.error?.let { e -> SpeechErrorDialog(e) { Speech.stop(context) } }
}
