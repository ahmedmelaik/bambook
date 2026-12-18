package com.bambook.app.ui.reader

import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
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

    fun close() = runCatching { renderer.close() }
}

private val INVERT = ColorFilter.colorMatrix(
    ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)),
)

@OptIn(FlowPreview::class)
@Composable
fun PdfReader(host: ReaderHost, pdf: PreparedBook.Pdf) {
    val book = host.book
    val context = androidx.compose.ui.platform.LocalContext.current
    val s = com.bambook.app.ui.i18n.LocalStrings.current
    val bookmarks by host.bookmarks.collectAsStateWithLifecycle(emptyList())
    var navSheet by remember { mutableStateOf(false) }
    val doc = remember { PdfDoc(pdf.file.open()) }
    DisposableEffect(Unit) { onDispose { doc.close() } }
    val count = doc.pageCount
    val start = (book.position.toIntOrNull() ?: 0).coerceIn(0, (count - 1).coerceAtLeast(0))
    val list = rememberLazyListState(start)
    val scope = rememberCoroutineScope()
    var chrome by remember { mutableStateOf(false) }
    var night by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var firstAspect by remember { mutableFloatStateOf(0.707f) }
    var sliderValue by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(Unit) { if (count > 0) firstAspect = doc.aspect(0) }
    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex }.debounce(400).collect { i ->
            host.save(if (count <= 1) 1f else i.toFloat() / (count - 1), i.toString())
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(if (night) androidx.compose.ui.graphics.Color(0xFF1B1F1D) else androidx.compose.ui.graphics.Color(0xFFE9E3D8))) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }.toInt()
        val maxOffset = widthPx * (scale - 1f) / 2f
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(vertical = 8.dp),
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
                }
            }
        }

        val current = list.firstVisibleItemIndex
        ReaderChrome(
            visible = chrome,
            title = book.title,
            subtitle = s.t("صفحة ${current + 1} من $count", "Page ${current + 1} of $count"),
            onBack = host.onBack,
            actions = {
                val marked = bookmarks.any { it.position == current.toString() }
                ChromeIcon(if (marked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, s.t("علامة", "Bookmark"), if (marked) Bam.Coral else Bam.Ink) {
                    if (!marked) host.addBookmark(current.toString(), s.t("صفحة ${current + 1}", "Page ${current + 1}"), if (count <= 1) 1f else current.toFloat() / (count - 1))
                    else bookmarks.filter { it.position == current.toString() }.forEach { host.deleteBookmark(it) }
                }
                ChromeIcon(Icons.AutoMirrored.Rounded.List, s.t("العلامات", "Bookmarks")) { navSheet = true }
                ChromeIcon(if (night) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, s.t("ليلي", "Night")) { night = !night }
                ChromeIcon(Icons.Rounded.Share, s.t("مشاركة", "Share")) { host.share(context, s) }
            },
            bottom = {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("${((sliderValue ?: 0f) * (count - 1)).toInt().takeIf { sliderValue != null }?.plus(1) ?: (current + 1)}",
                        color = Bam.OnDark, style = MaterialTheme.typography.labelMedium)
                    ReaderSlider(
                        sliderValue ?: (if (count <= 1) 0f else current.toFloat() / (count - 1)), 0,
                        onChange = { sliderValue = it },
                        onDone = {
                            val target = ((sliderValue ?: 0f) * (count - 1)).toInt()
                            sliderValue = null
                            scope.launch { list.scrollToItem(target) }
                        },
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    Text("$count", color = Bam.OnDark, style = MaterialTheme.typography.labelMedium)
                }
            },
        )
    }
    if (navSheet) {
        NavSheet(
            toc = null, currentToc = 0, bookmarks = bookmarks, startOnBookmarks = true,
            onToc = {}, onBookmark = { b -> navSheet = false; scope.launch { list.scrollToItem(b.position.toIntOrNull() ?: 0) } },
            onDeleteBookmark = { host.deleteBookmark(it) }, onDismiss = { navSheet = false },
        )
    }
}
