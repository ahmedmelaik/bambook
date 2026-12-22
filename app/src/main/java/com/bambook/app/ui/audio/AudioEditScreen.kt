package com.bambook.app.ui.audio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.ImageSearch
import com.bambook.app.ui.library.CoverSearchScreen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.net.Uri
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.runtime.rememberCoroutineScope
import com.bambook.app.AppContainer
import com.bambook.app.playback.PlayerConnection
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.home.fmtIndex
import com.bambook.app.ui.library.BamField
import com.bambook.app.ui.library.EditScaffold
import kotlinx.coroutines.launch
import com.bambook.app.ui.i18n.tr

@Composable
fun AudioEditScreen(container: AppContainer, id: Long, onBack: () -> Unit, onFolderChanged: () -> Unit) {
    val scope = rememberCoroutineScope()
    var folder by remember { mutableStateOf<Uri?>(null) }
    val book by remember(id) { container.audio.observeBook(id) }.collectAsStateWithLifecycle(null)
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var narrator by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var series by remember { mutableStateOf("") }
    var seriesIndex by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(book) {
        val b = book
        if (b != null && !loaded) {
            title = b.title; author = b.author; narrator = b.narrator; genre = b.genre; year = b.year; description = b.description
            series = b.series; seriesIndex = b.seriesIndex?.let { fmtIndex(it) }.orEmpty()
            loaded = true
        }
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val b = book
        if (uri != null && b != null) container.appScope.launch { container.audio.setCover(b, uri) }
    }
    var searching by remember { mutableStateOf(false) }
    val b = book ?: return
    if (searching) {
        CoverSearchScreen(title, author, square = true, onDismiss = { searching = false }) { pic ->
            container.appScope.launch { container.audio.setCover(b, pic) }
        }
        return
    }
    EditScaffold(tr("بيانات الكتاب الصوتي", "Audiobook details"), onBack) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(b.coverPath, b.title, Modifier.size(140.dp), radius = 26.dp)
            Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(tr("بحث عبر الإنترنت", "Search online"), Icons.Rounded.ImageSearch, dark = true) { searching = true }
                PillButton(tr("من الهاتف", "From phone"), Icons.Rounded.Image, dark = false) {
                    pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            }
        }
        BamField(tr("العنوان", "Title"), title) { title = it }
        BamField(tr("المؤلف", "Author"), author) { author = it }
        BamField(tr("الراوي / القارئ", "Narrator"), narrator) { narrator = it }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) { BamField(tr("السلسلة", "Series"), series) { series = it } }
            Column(Modifier.weight(0.45f)) { BamField(tr("رقم", "No."), seriesIndex) { seriesIndex = it } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) { BamField(tr("التصنيف", "Genre"), genre) { genre = it } }
            Column(Modifier.weight(0.6f)) { BamField(tr("السنة", "Year"), year) { year = it } }
        }
        BamField(tr("الوصف", "Description"), description, singleLine = false) { description = it }
        com.bambook.app.ui.BookLockSwitch("a${b.id}")
        PillButton(tr("حفظ", "Save"), Icons.Rounded.Save, Modifier.fillMaxWidth()) {
            container.appScope.launch {
                container.audio.updateBook(
                    b.copy(
                        title = title.trim().ifBlank { b.title }, author = author.trim(), narrator = narrator.trim(),
                        genre = genre.trim(), year = year.trim(), description = description.trim(),
                        series = series.trim(), seriesIndex = if (series.isBlank()) null else seriesIndex.trim().replace(',', '.').toFloatOrNull(),
                    ),
                )
            }
            onBack()
        }
        PillButton(tr("المجلد: رواية واحدة أم أكثر؟", "Folder: one novel or more?"), Icons.Rounded.Folder, Modifier.fillMaxWidth(), dark = false) {
            scope.launch { folder = container.audio.folderOf(b) }
        }
        PillButton(tr("إزالة من المكتبة", "Remove from library"), Icons.Rounded.Delete, Modifier.fillMaxWidth(), dark = false) { confirmDelete = true }
    }
    folder?.let { f ->
        FolderKindDialog(container, LocalStrings.current, f, onDismiss = { folder = null }) { kind ->
            folder = null
            container.appScope.launch { PlayerConnection.release(container.audio.setFolderKind(f, kind)) }
            onFolderChanged()
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("إزالة الكتاب الصوتي؟", "Remove this audiobook?")) },
            text = { Text(tr("لن تُحذف الملفات من الهاتف. سيظهر الكتاب مرة أخرى عند تحديث المجلد.", "The files on your phone are not deleted. The book comes back when you refresh the folder.")) },
            confirmButton = { TextButton({ confirmDelete = false; container.appScope.launch { container.audio.delete(b) }; onBack() }) { Text(tr("إزالة", "Remove")) } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text(tr("إلغاء", "Cancel")) } },
        )
    }
}
