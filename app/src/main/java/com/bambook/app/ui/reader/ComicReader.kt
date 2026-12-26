package com.bambook.app.ui.reader

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.fillMaxWidth
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ComicReader(host: ReaderHost, pages: List<File>) {
    val book = host.book
    val s = com.bambook.app.ui.i18n.LocalStrings.current
    val bookmarks by host.bookmarks.collectAsStateWithLifecycle(emptyList())
    var navSheet by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val prefs = remember { ReaderPrefs(context) }
    var rtl by remember { mutableStateOf(prefs.comicRtl) }
    val start = (book.position.toIntOrNull() ?: 0).coerceIn(0, pages.size - 1)
    val pager = rememberPagerState(start) { pages.size }
    val scope = rememberCoroutineScope()
    var chrome by remember { mutableStateOf(false) }
    var slider by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect { p ->
            host.save(if (pages.size <= 1) 1f else p.toFloat() / (pages.size - 1), p.toString())
        }
    }

    var comfort by remember { mutableStateOf(false) }
    if (comfort) ComfortSheet { comfort = false }
    PageBars(true)
    VolumeTurns { next -> scope.launch { pager.animateScrollToPage((pager.currentPage + if (next) 1 else -1).coerceIn(0, pages.size - 1)) } }

    Box(Modifier.fillMaxSize().background(Color(0xFF101412))) {
        CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            // Pages stay below the clock and the other icons of the phone, also when zoomed.
            HorizontalPager(pager, Modifier.fillMaxSize().statusBarsPadding().clipToBounds(), beyondViewportPageCount = 1, key = { it }) { i ->
                ZoomableImage(pages[i], onTap = { chrome = !chrome })
            }
        }
        ReaderChrome(
            visible = chrome,
            title = book.title,
            heading = s.t("صفحة ${(slider?.let { (it * (pages.size - 1)).toInt() } ?: pager.currentPage) + 1} من ${pages.size}", "Page ${(slider?.let { (it * (pages.size - 1)).toInt() } ?: pager.currentPage) + 1} of ${pages.size}"),
            subtitle = s.t("اسحب للانتقال إلى صفحة", "Drag to jump to a page"),
            progress = if (pages.size <= 1) 1f else pager.currentPage.toFloat() / (pages.size - 1),
            onBack = host.onBack,
            actions = {
                val cur = pager.currentPage
                val marked = bookmarks.any { it.position == cur.toString() }
                ChromeIcon(if (marked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, s.t("علامة", "Bookmark"), if (marked) Bam.Coral else Tone.FLOAT.colors.fg) {
                    if (!marked) host.addBookmark(cur.toString(), s.t("صفحة ${cur + 1}", "Page ${cur + 1}"), if (pages.size <= 1) 1f else cur.toFloat() / (pages.size - 1))
                    else bookmarks.filter { it.position == cur.toString() }.forEach { host.deleteBookmark(it) }
                }
                ChromeIcon(Icons.Rounded.Share, s.t("مشاركة", "Share")) { host.share(context, s) }
            },
            detail = {
                ReaderSlider(
                    slider ?: (if (pages.size <= 1) 0f else pager.currentPage.toFloat() / (pages.size - 1)),
                    onChange = { slider = it },
                    onDone = {
                        val t = ((slider ?: 0f) * (pages.size - 1)).toInt(); slider = null
                        scope.launch { pager.scrollToPage(t) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            tools = {
                Chip(s.t("العلامات", "Bookmarks"), false, icon = Icons.AutoMirrored.Rounded.List, tone = Tone.NIGHT) { navSheet = true }
                Chip(s.t("إضاءة القراءة", "Reading brightness"), false, icon = androidx.compose.material.icons.Icons.Rounded.BrightnessMedium, tone = Tone.NIGHT) { comfort = true }
                Chip(if (rtl) s.t("من اليمين", "Right to left") else s.t("من اليسار", "Left to right"), false, icon = Icons.Rounded.SwapHoriz, tone = Tone.NIGHT) { rtl = !rtl; prefs.comicRtl = rtl }
            },
        )
    }
    if (navSheet) {
        NavSheet(
            toc = null, currentToc = 0, bookmarks = bookmarks, startOnBookmarks = true,
            onToc = {}, onBookmark = { b -> navSheet = false; scope.launch { pager.scrollToPage(b.position.toIntOrNull() ?: 0) } },
            onDeleteBookmark = { host.deleteBookmark(it) }, onDismiss = { navSheet = false },
        )
    }
}

@Composable
private fun ZoomableImage(file: File, onTap: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val multi = event.changes.size >= 2
                        if (multi || scale > 1f) {
                            if (multi) scale = (scale * event.calculateZoom()).coerceIn(1f, 5f)
                            val maxX = size.width * (scale - 1f) / 2f
                            val maxY = size.height * (scale - 1f) / 2f
                            val next = offset + event.calculatePan()
                            val clamped = Offset(next.x.coerceIn(-maxX, maxX), next.y.coerceIn(-maxY, maxY))
                            // Let the pager take over when we hit the edge of a zoomed page.
                            val atEdge = !multi && scale > 1f && clamped.x == offset.x && event.calculatePan().x != 0f
                            offset = clamped
                            if (!atEdge) event.changes.forEach { it.consume() }
                            if (scale <= 1f) offset = Offset.Zero
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = file, contentDescription = null, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y
            },
        )
    }
}
