package com.bambook.app.ui.reader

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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bambook.app.AppContainer
import com.bambook.app.data.Book
import com.bambook.app.formats.PreparedBook
import com.bambook.app.formats.UnsupportedBookException
import com.bambook.app.ui.components.EmptyState
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.launch

private sealed interface ReaderState {
    data object Loading : ReaderState
    data class Ready(val book: Book, val prepared: PreparedBook) : ReaderState
    data class Error(val message: String) : ReaderState
}

@Composable
fun ReaderScreen(container: AppContainer, bookId: Long, onBack: () -> Unit) {
    var state by remember { mutableStateOf<ReaderState>(ReaderState.Loading) }
    BackHandler(onBack = onBack)
    LaunchedEffect(bookId) {
        val book = container.books.get(bookId)
        state = if (book == null) ReaderState.Error("الكتاب غير موجود") else try {
            ReaderState.Ready(book, container.books.prepare(book))
        } catch (e: UnsupportedBookException) {
            ReaderState.Error(e.message ?: "صيغة غير مدعومة")
        } catch (e: Throwable) {
            ReaderState.Error("تعذر فتح الكتاب: ${e.message ?: e.javaClass.simpleName}")
        }
    }
    val save: (Float, String) -> Unit = { progress, position ->
        container.appScope.launch { container.books.saveProgress(bookId, progress, position) }
    }
    when (val s = state) {
        ReaderState.Loading -> Box(Modifier.fillMaxSize().background(Bam.Cream), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Bam.Coral)
                Spacer(Modifier.height(12.dp))
                Text("جارٍ تجهيز الكتاب…", color = Bam.Muted)
            }
        }
        is ReaderState.Error -> Box(Modifier.fillMaxSize().background(Bam.Cream), contentAlignment = Alignment.Center) {
            EmptyState(Icons.Rounded.ErrorOutline, "لا يمكن فتح الكتاب", s.message) {
                PillButton("رجوع", Icons.AutoMirrored.Rounded.ArrowBack, onClick = onBack)
            }
        }
        is ReaderState.Ready -> when (val p = s.prepared) {
            is PreparedBook.Pdf -> PdfReader(s.book, p, onBack, save)
            is PreparedBook.Reflow -> WebReader(s.book, p.book, onBack, save)
            is PreparedBook.Comic -> ComicReader(s.book, p.pages, onBack, save)
        }
    }
}

@Composable
internal fun ReaderTitle(text: String, sub: String) {
    Column {
        Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = Bam.Muted, textAlign = TextAlign.Start, modifier = Modifier.padding(top = 1.dp))
    }
}
