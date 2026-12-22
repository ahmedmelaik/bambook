package com.bambook.app.ui.library

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.bambook.app.ui.components.PillButton
import com.bambook.app.data.QuotesFile
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.foundation.layout.Box
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.widget.Toast
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.bambook.app.AppContainer
import com.bambook.app.data.Highlight
import com.bambook.app.formats.ChapterText
import com.bambook.app.ui.Routes
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.EmptyState
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.reader.HighlightSheet
import com.bambook.app.ui.reader.QuoteText
import com.bambook.app.ui.reader.asText
import com.bambook.app.ui.reader.shareText
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.launch

/** Every highlight and note from all books, grouped by book; the book marked last comes first. */
@Composable
fun QuotesScreen(container: AppContainer, nav: NavController) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val all by remember { container.books.observeAllHighlights() }.collectAsStateWithLifecycle(null)
    val books by remember { container.books.observeAll() }.collectAsStateWithLifecycle(emptyList())
    var query by rememberSaveable { mutableStateOf("") }
    var open by remember { mutableStateOf<Highlight?>(null) }
    val byId = remember(books) { books.associateBy { it.id } }
    /** What the format question is about: one book, or 0 for all of them. */
    var saving by remember { mutableStateOf<Long?>(null) }
    val save = rememberQuotesSaver(container)
    val q = ChapterText.fold(query.trim()).first
    val shown = all.orEmpty().filter { h ->
        val b = byId[h.bookId] ?: return@filter false
        q.isEmpty() || listOf(h.quote, h.note, b.title, b.author).any { ChapterText.fold(it).first.contains(q) }
    }.groupBy { it.bookId }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 60.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, s.t("رجوع", "Back")) { nav.popBackStack() }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(s.t("اقتباساتي", "My quotes"), style = MaterialTheme.typography.headlineMedium)
                    Text(s.t("التظليل والملاحظات: ${all?.size ?: 0}", "Highlights and notes: ${all?.size ?: 0}"), color = Bam.Muted, style = MaterialTheme.typography.bodyMedium)
                }
                if (!all.isNullOrEmpty()) RoundButton(Icons.Rounded.SaveAlt, s.t("حفظ كل الاقتباسات في ملف", "Save all quotes to a file")) { saving = 0L }
            }
        }
        if (!all.isNullOrEmpty()) item {
            OutlinedTextField(
                query, { query = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text(s.t("ابحث في اقتباساتك", "Search your quotes")) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true, shape = RoundedCornerShape(50),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Bam.Ink, unfocusedBorderColor = Bam.Stroke),
            )
        }
        if (all != null && shown.isEmpty()) item {
            EmptyState(
                Icons.Rounded.FormatQuote, if (all.isNullOrEmpty()) s.t("لا توجد اقتباسات بعد", "No quotes yet") else s.t("لا نتائج", "No results"),
                if (all.isNullOrEmpty()) s.t("اضغط مطولًا على كلمة داخل الكتاب، ثم اختر لونًا لتظليلها.", "Long-press a word in a book, then pick a colour to highlight it.") else s.t("جرّب كلمة أخرى", "Try another word"),
            )
        }
        shown.forEach { (id, list) ->
            val b = byId.getValue(id)
            item(key = "b$id") {
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(b.coverPath, b.title, Modifier.size(38.dp, 54.dp), radius = 8.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(b.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (b.author.isNotBlank()) Text(b.author, color = Bam.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                    RoundButton(Icons.Rounded.SaveAlt, s.t("حفظ اقتباسات الكتاب في ملف", "Save this book's quotes to a file")) { saving = id }
                    Box(Modifier.size(8.dp))
                    RoundButton(Icons.Rounded.Share, s.t("مشاركة كل اقتباسات الكتاب", "Share all quotes of this book")) {
                        shareText(context, list.sortedWith(compareBy({ it.chapter }, { it.start })).joinToString("\n\n") { it.asText(b.title) })
                    }
                }
            }
            items(list.sortedWith(compareBy({ it.chapter }, { it.start })), key = { it.id }) { h ->
                Column(Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(22.dp), 4.dp).clickable { nav.navigate(Routes.reader(b.id, h.id)) }.padding(12.dp)) {
                    if (h.quote.isNotBlank()) QuoteText(h, maxLines = 8)
                    if (h.note.isNotBlank()) Text(h.note, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = if (h.quote.isBlank()) 2.dp else 10.dp))
                    Row(Modifier.padding(start = 6.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${h.label} • ${(h.progress * 100).toInt()}%", color = Bam.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        RoundButton(Icons.Rounded.Edit, s.t("تعديل", "Edit"), size = 34.dp) { open = h }
                    }
                }
            }
        }
    }
    saving?.let { id ->
        val groups = all.orEmpty().filter { id == 0L || it.bookId == id }.groupBy { it.bookId }.mapNotNull { (b, marks) -> byId[b]?.let { QuotesFile.Part(it.title, it.author, marks) } }
        val heading = if (id == 0L) s.t("اقتباساتي", "My quotes") else byId[id]?.title.orEmpty()
        SaveQuotesDialog(heading, onDismiss = { saving = null }) { md ->
            saving = null
            save(QuotesFile.fileName(if (id == 0L) heading else s.t("اقتباسات", "Quotes from") + " " + heading, if (md) "md" else "txt"), if (md) QuotesFile.markdown(heading, groups) else QuotesFile.text(heading, groups), md)
        }
    }
    open?.let { h ->
        HighlightSheet(
            h, byId[h.bookId]?.title.orEmpty(), byId[h.bookId]?.author.orEmpty(), byId[h.bookId]?.coverPath, onSave = { open = null; container.appScope.launch { container.books.saveHighlight(it) } },
            onDelete = { open = null; container.appScope.launch { container.books.deleteHighlight(h) } }, onDismiss = { open = null },
        )
    }
}

/** Asks which kind of file to write. */
@Composable
private fun SaveQuotesDialog(title: String, onDismiss: () -> Unit, onPick: (Boolean) -> Unit) {
    val s = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Bam.Paper,
        title = { Text(s.t("حفظ في ملف", "Save to a file")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                PillButton(s.t("ملف نصي", "Text file"), Icons.AutoMirrored.Rounded.Notes, Modifier.fillMaxWidth()) { onPick(false) }
                PillButton(s.t("Markdown لتطبيقات الملاحظات", "Markdown, for notes apps"), Icons.Rounded.FormatQuote, Modifier.fillMaxWidth(), dark = false) { onPick(true) }
            }
        },
        confirmButton = {}, dismissButton = { TextButton(onDismiss) { Text(s.t("إلغاء", "Cancel")) } },
    )
}

/** Returns a function that asks where to put a file, then writes it: name, content, and true for Markdown. */
@Composable
private fun rememberQuotesSaver(container: AppContainer): (String, String, Boolean) -> Unit {
    val s = LocalStrings.current
    val context = LocalContext.current
    var body by remember { mutableStateOf("") }
    fun write(uri: Uri?) {
        if (uri == null) return
        val text = body
        container.appScope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess }
            Toast.makeText(context, if (ok) s.t("حُفظ الملف", "File saved") else s.t("تعذّر حفظ الملف", "Could not save the file"), Toast.LENGTH_SHORT).show()
        }
    }
    val asText = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { write(it) }
    val asMarkdown = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { write(it) }
    return { name, text, md -> body = text; (if (md) asMarkdown else asText).launch(name) }
}
