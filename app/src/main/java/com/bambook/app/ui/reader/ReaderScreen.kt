package com.bambook.app.ui.reader

import android.content.Context
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bambook.app.AppContainer
import com.bambook.app.data.AudioBook
import com.bambook.app.data.Book
import com.bambook.app.playback.PlayerConnection
import com.bambook.app.data.Bookmark
import com.bambook.app.data.Highlight
import com.bambook.app.data.Pace
import com.bambook.app.data.ReadingStats
import com.bambook.app.formats.PreparedBook
import com.bambook.app.formats.UnsupportedBookException
import com.bambook.app.ui.components.EmptyState
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.speech.Speech
import com.bambook.app.ui.shareBook
import com.bambook.app.ui.theme.Bam
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** A page left open longer than this is not being read. */
private const val IDLE_MS = 5 * 60_000L

private sealed interface ReaderState {
    data object Loading : ReaderState
    data class Ready(val book: Book, val prepared: PreparedBook, val openAt: Highlight?, val audio: AudioBook?) : ReaderState
    data class Error(val ar: String, val en: String) : ReaderState
}

/** What every reader needs from the outside world. */
class ReaderHost(val book: Book, private val container: AppContainer, val openAt: Highlight?, val audio: AudioBook?, private val onAudio: (Long) -> Unit, val onBack: () -> Unit) {
    /** Go on listening from this part of the book. */
    fun listen(context: Context, part: Int, share: Float) {
        val a = audio ?: return
        container.appScope.launch {
            val tracks = container.audio.getTracks(a.id)
            val place = runCatching { container.books.linkTo(book, tracks).toAudio(part, share) }.getOrNull()
            Speech.stop(context)
            onAudio(a.id)
            container.audio.getBook(a.id)?.let { PlayerConnection.play(context, it, tracks, place?.first, place?.second ?: 0) }
        }
    }

    val highlights = container.books.observeHighlights(book.id)
    fun saveHighlight(h: Highlight) { container.appScope.launch { container.books.saveHighlight(h) } }
    fun deleteHighlight(h: Highlight) { container.appScope.launch { container.books.deleteHighlight(h) } }

    val bookmarks = container.books.observeBookmarks(book.id)

    /** The text follows the linked audiobook; that time counts as listening only. */
    @Volatile var following = false

    /** Last time the reader turned a page or touched the book; reading time stops counting a while after it. */
    @Volatile var touchedAt = SystemClock.elapsedRealtime()
    fun touched() { touchedAt = SystemClock.elapsedRealtime() }
    suspend fun countTime() {
        var last = SystemClock.elapsedRealtime()
        touchedAt = last
        while (true) {
            delay(10_000)
            val now = SystemClock.elapsedRealtime()
            if (now - touchedAt < IDLE_MS && !Speech.state.value.playing && !(following && PlayerConnection.state.value.isPlaying)) {
                val ms = (now - last).coerceAtMost(15_000)
                container.stats.add(ReadingStats.READ, ms)
                Pace.addTime(container.context, book.id, ms)
            }
            last = now
        }
    }
    private var at = book.progress
    fun save(progress: Float, position: String) {
        touchedAt = SystemClock.elapsedRealtime()
        Pace.moved(container.context, book.id, at, progress)
        at = progress
        container.appScope.launch { container.books.saveProgress(book.id, progress, position) }
    }
    fun openedChapter(name: String) = Pace.setChapter(container.context, book.id, name)
    fun addBookmark(position: String, label: String, progress: Float) {
        container.appScope.launch { container.books.addBookmark(Bookmark(bookId = book.id, position = position, label = label, progress = progress)) }
    }
    fun deleteBookmark(b: Bookmark) { container.appScope.launch { container.books.deleteBookmark(b) } }
    fun share(context: Context, s: Strings) {
        container.appScope.launch {
            shareBook(context, book, s.t("مشاركة الكتاب", "Share book"), s.t("تعذر تجهيز الملف للمشاركة", "Could not prepare the file"))
        }
    }
}

@Composable
fun ReaderScreen(container: AppContainer, bookId: Long, markId: Long, onAudio: (Long) -> Unit, onBack: () -> Unit) {
    val s = LocalStrings.current
    var state by remember { mutableStateOf<ReaderState>(ReaderState.Loading) }
    BackHandler(onBack = onBack)
    LaunchedEffect(bookId) {
        val book = container.books.get(bookId)
        state = if (book == null) ReaderState.Error("الكتاب غير موجود", "Book not found") else try {
            ReaderState.Ready(book, container.books.prepare(book), if (markId > 0) container.books.observeHighlights(bookId).first().firstOrNull { it.id == markId } else null, if (book.audioId > 0) container.audio.getBook(book.audioId) else null)
        } catch (e: UnsupportedBookException) {
            ReaderState.Error(e.message ?: "صيغة غير مدعومة", e.english)
        } catch (e: Throwable) {
            ReaderState.Error("تعذر فتح الكتاب: ${e.message ?: e.javaClass.simpleName}", "Could not open the book: ${e.message ?: e.javaClass.simpleName}")
        }
    }
    when (val st = state) {
        ReaderState.Loading -> Box(Modifier.fillMaxSize().background(Bam.Cream), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Bam.Coral)
                Spacer(Modifier.height(12.dp))
                Text(s.t("جارٍ تجهيز الكتاب…", "Preparing the book…"), color = Bam.Muted)
            }
        }
        is ReaderState.Error -> Box(Modifier.fillMaxSize().background(Bam.Cream), contentAlignment = Alignment.Center) {
            EmptyState(Icons.Rounded.ErrorOutline, s.t("لا يمكن فتح الكتاب", "Can't open this book"), s.t(st.ar, st.en)) {
                PillButton(s.t("رجوع", "Back"), Icons.AutoMirrored.Rounded.ArrowBack, onClick = onBack)
            }
        }
        is ReaderState.Ready -> {
            val host = remember(st.book.id) { ReaderHost(st.book, container, st.openAt, st.audio, onAudio, onBack) }
            val lifecycle = LocalLifecycleOwner.current
            LaunchedEffect(host) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { host.countTime() } }
            ReadingLight(host)
            val offer = if (st.book.guest) remember(st.book.id) { AddOffer { container.appScope.launch { container.books.keep(st.book.id) } } } else null
            offer?.let { LaunchedEffect(it, it.added) { it.settle() } }
            CompositionLocalProvider(LocalAddOffer provides offer) { Box(Modifier.fillMaxSize()) {
                when (val p = st.prepared) {
                    is PreparedBook.Pdf -> PdfReader(host, p)
                    is PreparedBook.Reflow -> WebReader(host, p.book, p.dir)
                    is PreparedBook.Comic -> ComicReader(host, p.pages)
                }
                WarmLight()
            } }
        }
    }
}
