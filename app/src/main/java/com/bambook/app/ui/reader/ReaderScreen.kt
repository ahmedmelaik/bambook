package com.bambook.app.ui.reader

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bambook.app.AppContainer
import com.bambook.app.data.Book
import com.bambook.app.data.Bookmark
import com.bambook.app.formats.PreparedBook
import com.bambook.app.formats.UnsupportedBookException
import com.bambook.app.ui.components.EmptyState
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.shareBook
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.launch

private sealed interface ReaderState {
    data object Loading : ReaderState
    data class Ready(val book: Book, val prepared: PreparedBook) : ReaderState
    data class Error(val ar: String, val en: String) : ReaderState
}

/** What every reader needs from the outside world. */
class ReaderHost(val book: Book, private val container: AppContainer, val onBack: () -> Unit) {
    val bookmarks = container.books.observeBookmarks(book.id)
    fun save(progress: Float, position: String) {
        container.appScope.launch { container.books.saveProgress(book.id, progress, position) }
    }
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
fun ReaderScreen(container: AppContainer, bookId: Long, onBack: () -> Unit) {
    val s = LocalStrings.current
    var state by remember { mutableStateOf<ReaderState>(ReaderState.Loading) }
    BackHandler(onBack = onBack)
    LaunchedEffect(bookId) {
        val book = container.books.get(bookId)
        state = if (book == null) ReaderState.Error("الكتاب غير موجود", "Book not found") else try {
            ReaderState.Ready(book, container.books.prepare(book))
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
            val host = remember(st.book.id) { ReaderHost(st.book, container, onBack) }
            when (val p = st.prepared) {
                is PreparedBook.Pdf -> PdfReader(host, p)
                is PreparedBook.Reflow -> WebReader(host, p.book)
                is PreparedBook.Comic -> ComicReader(host, p.pages)
            }
        }
    }
}

@Composable
internal fun ReaderTitle(text: String, sub: String, color: Color = Bam.Ink) {
    Column {
        Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 1, color = color)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = Bam.Muted, textAlign = TextAlign.Start, maxLines = 1, modifier = Modifier.padding(top = 1.dp))
    }
}
