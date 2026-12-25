package com.bambook.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

/**
 * Links many books to their audiobooks at once (personal edition). Each book gets its likeliest audiobook; a touch on a
 * row picks another one or none. [onConfirm] gets book id to audiobook id, 0 to unlink.
 */
@Composable
fun BulkLinkDialog(books: List<Book>, audio: List<AudioBook>, onDismiss: () -> Unit, onConfirm: (Map<Long, Long>) -> Unit) {
    val s = LocalStrings.current
    val plan = remember(books, audio) {
        mutableStateMapOf<Long, Long>().apply {
            books.forEach { put(it.id, it.audioId) }
            putAll(BookLink.pairs(books, audio))
        }
    }
    var picking by remember { mutableStateOf<Book?>(null) }
    val changes = books.count { (plan[it.id] ?: 0) != it.audioId }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Bam.Paper,
        title = { Text(s.t("ربط بالنسخ الصوتية", "Link to audiobooks")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (audio.isEmpty()) s.t("لا توجد كتب صوتية في التطبيق بعد.", "There are no audiobooks in the app yet.")
                    else s.t("اقترح التطبيق النسخة الأقرب لكل كتاب. المس أي كتاب لتغيير نسخته.", "Each book has the closest audiobook. Touch a book to change it."),
                    color = Bam.Muted, style = MaterialTheme.typography.bodyMedium,
                )
                LazyColumn(Modifier.heightIn(max = 440.dp)) {
                    items(books, key = { it.id }) { b ->
                        val a = audio.firstOrNull { it.id == plan[b.id] }
                        Row(Modifier.fillMaxWidth().clickable { picking = b }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Cover(b.coverPath, b.title, Modifier.size(40.dp, 56.dp), radius = 8.dp)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(b.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Headphones, null, tint = if (a != null) Bam.Accent else Bam.Muted, modifier = Modifier.size(14.dp))
                                    Text(
                                        a?.title ?: s.t("بلا نسخة صوتية", "No audiobook"),
                                        color = if (a != null) Bam.Accent else Bam.Muted, style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp),
                                    )
                                }
                            }
                            if (a != null) Cover(a.coverPath, a.title, Modifier.size(40.dp), radius = 10.dp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ onConfirm(books.associate { it.id to (plan[it.id] ?: 0) }.filter { (id, a) -> books.first { it.id == id }.audioId != a }) }, enabled = changes > 0) {
                Text(s.t("ربط ($changes)", "Link ($changes)"))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(s.t("إلغاء", "Cancel")) } },
    )
    picking?.let { b ->
        LinkDialog(b.copy(audioId = plan[b.id] ?: 0), audio, onDismiss = { picking = null }) { id ->
            // One audiobook belongs to one book: take it from any other book in this list.
            if (id > 0) plan.keys.filter { plan[it] == id }.forEach { plan[it] = 0 }
            plan[b.id] = id
            picking = null
        }
    }
}
