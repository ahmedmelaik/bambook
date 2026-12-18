package com.bambook.app.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.bambook.app.AppContainer
import com.bambook.app.data.Book
import com.bambook.app.formats.BookFormat
import com.bambook.app.ui.Routes
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.EmptyState
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.ProgressLine
import com.bambook.app.ui.home.BOOK_MIME_TYPES
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.launch

private val FILTERS = listOf(
    "" to "الكل", "reading" to "أقرأها الآن", "pdf" to "PDF", "ebook" to "EPUB و Kindle", "comic" to "كوميكس", "fav" to "المفضلة",
)

private fun Book.matches(filter: String): Boolean {
    val f = BookFormat.valueOf(format)
    return when (filter) {
        "pdf" -> f == BookFormat.PDF
        "ebook" -> f.isReflowable || f == BookFormat.KFX
        "comic" -> f.isComic
        "reading" -> progress > 0f && progress < 0.99f
        "fav" -> favorite
        else -> true
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(container: AppContainer, nav: NavController, initialFilter: String) {
    val books by container.books.observeAll().collectAsStateWithLifecycle(emptyList())
    val importing by container.books.importing.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(initialFilter) }
    var query by remember { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<Book?>(null) }
    var confirmDelete by remember { mutableStateOf<Book?>(null) }

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) container.appScope.launch { container.books.importUris(uris) }
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) container.appScope.launch { container.books.importFolder(uri) }
    }

    val shown = books.filter { it.matches(filter) }
        .filter { query.isBlank() || it.title.contains(query, true) || it.author.contains(query, true) }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(104.dp),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Text("المكتبة", style = MaterialTheme.typography.displaySmall)
                Text("${books.size} كتاب", color = Bam.Muted, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("إضافة ملفات", Icons.Rounded.Add, Modifier.weight(1f)) { pickFiles.launch(BOOK_MIME_TYPES) }
                    PillButton("فولدر", Icons.Rounded.CreateNewFolder, Modifier.weight(0.8f), dark = false) { pickFolder.launch(null) }
                }
                if (importing != null) {
                    Text("جارٍ استيراد: $importing", style = MaterialTheme.typography.bodySmall, color = Bam.Muted, modifier = Modifier.padding(top = 10.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp), color = Bam.Coral, trackColor = Bam.Stroke)
                }
                OutlinedTextField(
                    query, { query = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                    placeholder = { Text("ابحث بالعنوان أو المؤلف") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Bam.Paper, unfocusedContainerColor = Bam.Paper,
                        focusedBorderColor = Bam.Forest, unfocusedBorderColor = Bam.Stroke,
                    ),
                )
                LazyRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(FILTERS) { (key, label) -> Chip(label, filter == key) { filter = key } }
                }
            }
        }
        if (shown.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    Icons.Rounded.AutoStories,
                    if (books.isEmpty()) "المكتبة فارغة" else "لا نتائج",
                    if (books.isEmpty()) "أضف كتب PDF أو EPUB أو AZW3 أو MOBI أو FB2 أو كوميكس CBR/CBZ" else "جرّب فلتر أو بحث مختلف",
                )
            }
        }
        items(shown, key = { it.id }) { b ->
            Box {
                Column(
                    Modifier.combinedClickable(
                        onClick = { nav.navigate(Routes.reader(b.id)) },
                        onLongClick = { menuFor = b },
                    ),
                ) {
                    Cover(b.coverPath, b.title, Modifier.fillMaxWidth().aspectRatio(0.68f), radius = 16.dp, label = BookFormat.valueOf(b.format).label)
                    Text(b.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    if (b.author.isNotBlank()) Text(b.author, style = MaterialTheme.typography.bodySmall, color = Bam.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (b.progress > 0f) ProgressLine(b.progress, Modifier.fillMaxWidth().padding(top = 5.dp))
                }
                DropdownMenu(menuFor?.id == b.id, onDismissRequest = { menuFor = null }) {
                    DropdownMenuItem(text = { Text(if (b.favorite) "إزالة من المفضلة" else "إضافة للمفضلة") }, onClick = {
                        menuFor = null; container.appScope.launch { container.books.update(b.copy(favorite = !b.favorite)) }
                    })
                    DropdownMenuItem(text = { Text("تعديل البيانات والصورة") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = {
                        menuFor = null; nav.navigate(Routes.bookEdit(b.id))
                    })
                    DropdownMenuItem(text = { Text("حذف من المكتبة") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = {
                        menuFor = null; confirmDelete = b
                    })
                }
            }
        }
    }

    confirmDelete?.let { b ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("حذف الكتاب؟") },
            text = { Text("سيُحذف \"${b.title}\" من المكتبة فقط، والملف الأصلي يبقى على الموبايل.") },
            confirmButton = { TextButton({ confirmDelete = null; container.appScope.launch { container.books.delete(b) } }) { Text("حذف") } },
            dismissButton = { TextButton({ confirmDelete = null }) { Text("إلغاء") } },
        )
    }
}
