package com.bambook.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bambook.app.data.AudioBook
import com.bambook.app.data.Book
import com.bambook.app.data.BookLink
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam

/** Choose the audiobook that is the same book; the likeliest titles come first. */
@Composable
fun LinkDialog(book: Book, audio: List<AudioBook>, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val s = LocalStrings.current
    val sorted = remember(audio) { BookLink.likely(book.title, book.author, audio) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Bam.Paper,
        title = { Text(s.t("اختر النسخة الصوتية", "Pick the audiobook")) },
        text = {
            if (sorted.isEmpty()) Text(s.t("لا توجد كتب صوتية في التطبيق بعد.", "There are no audiobooks in the app yet."))
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(sorted, key = { it.id }) { a ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(a.id) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Cover(a.coverPath, a.title, Modifier.size(48.dp), radius = 12.dp)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(a.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (a.author.isNotBlank()) Text(a.author, color = Bam.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(s.t("إلغاء", "Cancel")) } },
        dismissButton = { if (book.audioId > 0) TextButton({ onPick(0) }) { Text(s.t("إلغاء الربط", "Unlink"), color = Bam.Coral) } },
    )
}
