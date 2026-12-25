package com.bambook.app.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import com.bambook.app.AppContainer
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.theme.Bam
import com.bambook.app.ui.i18n.tr
import kotlinx.coroutines.launch

@Composable
fun BookEditScreen(container: AppContainer, id: Long, onBack: () -> Unit) {
    val book by remember(id) { container.books.observe(id) }.collectAsStateWithLifecycle(null)
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var series by remember { mutableStateOf("") }
    var seriesIndex by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(book) {
        val b = book
        if (b != null && !loaded) {
            title = b.title; author = b.author; series = b.series; genre = b.genre; year = b.year; description = b.description
            seriesIndex = b.seriesIndex?.let { com.bambook.app.ui.home.fmtIndex(it) }.orEmpty(); loaded = true
        }
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val b = book
        if (uri != null && b != null) container.appScope.launch { container.books.setCover(b, uri) }
    }
    var searching by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf(false) }
    val audio by remember { container.audio.observeBooks() }.collectAsStateWithLifecycle(emptyList())
    val b = book ?: return
    if (searching) {
        CoverSearchScreen(title, author, square = false, onDismiss = { searching = false }) { pic ->
            container.appScope.launch { container.books.setCover(b, pic) }
        }
        return
    }
    EditScaffold(tr("تعديل الكتاب", "Edit book"), onBack) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(b.coverPath, b.title, author = b.author, modifier = Modifier.size(110.dp, 156.dp), radius = 18.dp)
            Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(tr("بحث عبر الإنترنت", "Search online"), Icons.Rounded.ImageSearch, dark = true) { searching = true }
                PillButton(tr("من الهاتف", "From phone"), Icons.Rounded.Image, dark = false) {
                    pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                PillButton(tr("من الملف", "From file"), Icons.Rounded.Refresh, dark = false) {
                    container.appScope.launch {
                        container.books.update(b.copy(coverPath = null))
                        container.books.refreshMetadata(b.id)
                    }
                }
            }
        }
        BamField(tr("العنوان", "Title"), title) { title = it }
        BamField(tr("المؤلف", "Author"), author) { author = it }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) { BamField(tr("السلسلة", "Series"), series) { series = it } }
            Column(Modifier.weight(0.45f)) { BamField(tr("رقم", "No."), seriesIndex) { seriesIndex = it } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) { BamField(tr("التصنيف", "Genre"), genre) { genre = it } }
            Column(Modifier.weight(0.6f)) { BamField(tr("السنة", "Year"), year) { year = it } }
        }
        BamField(tr("الوصف", "Description"), description, singleLine = false) { description = it }
        val mate = audio.firstOrNull { it.id == b.audioId }
        PillButton(
            if (mate == null) tr("ربط بنسخة صوتية", "Link an audiobook") else tr("النسخة الصوتية: ", "Audiobook: ") + mate.title,
            Icons.Rounded.Headphones, Modifier.fillMaxWidth(), dark = false,
        ) { linking = true }
        if (linking) LinkDialog(b, audio, onDismiss = { linking = false }) { id ->
            linking = false
            container.appScope.launch { container.books.setAudio(b.id, id) }
        }
        com.bambook.app.ui.BookLockSwitch("b${b.id}")
        Text(tr("الملف: ", "File: ") + b.fileName, color = Bam.Muted, style = MaterialTheme.typography.bodySmall)
        PillButton(tr("حفظ", "Save"), Icons.Rounded.Save, Modifier.fillMaxWidth()) {
            container.appScope.launch {
                container.books.update(
                    b.copy(
                        title = title.trim().ifBlank { b.title }, author = author.trim(), series = series.trim(),
                        genre = genre.trim(), year = year.trim(), description = description.trim(),
                        seriesIndex = seriesIndex.trim().replace(',', '.').toFloatOrNull(),
                    ),
                )
            }
            onBack()
        }
    }
}

@Composable
fun EditScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("رجوع", "Back")) }
            Text(title, style = MaterialTheme.typography.headlineSmall)
        }
        content()
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
fun BamField(label: String, value: String, singleLine: Boolean = true, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange,
        label = { Text(label) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 4,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Bam.Paper, unfocusedContainerColor = Bam.Paper,
            focusedBorderColor = Bam.Accent, unfocusedBorderColor = Bam.Stroke, focusedLabelColor = Bam.Accent,
        ),
    )
}
