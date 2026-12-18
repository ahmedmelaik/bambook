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
import com.bambook.app.AppContainer
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.library.BamField
import com.bambook.app.ui.library.EditScaffold
import kotlinx.coroutines.launch

@Composable
fun AudioEditScreen(container: AppContainer, id: Long, onBack: () -> Unit) {
    val book by container.audio.observeBook(id).collectAsStateWithLifecycle(null)
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var narrator by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(book) {
        val b = book
        if (b != null && !loaded) {
            title = b.title; author = b.author; narrator = b.narrator; genre = b.genre; year = b.year; description = b.description
            loaded = true
        }
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val b = book
        if (uri != null && b != null) container.appScope.launch { container.audio.setCover(b, uri) }
    }
    val b = book ?: return
    EditScaffold("بيانات الكتاب الصوتي", onBack) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(b.coverPath, b.title, Modifier.size(140.dp), radius = 26.dp)
            Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("اختيار صورة", Icons.Rounded.Image, dark = true) {
                    pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            }
        }
        BamField("العنوان", title) { title = it }
        BamField("المؤلف", author) { author = it }
        BamField("الراوي / القارئ", narrator) { narrator = it }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) { BamField("التصنيف", genre) { genre = it } }
            Column(Modifier.weight(0.6f)) { BamField("السنة", year) { year = it } }
        }
        BamField("الوصف", description, singleLine = false) { description = it }
        PillButton("حفظ", Icons.Rounded.Save, Modifier.fillMaxWidth()) {
            container.appScope.launch {
                container.audio.updateBook(
                    b.copy(
                        title = title.trim().ifBlank { b.title }, author = author.trim(), narrator = narrator.trim(),
                        genre = genre.trim(), year = year.trim(), description = description.trim(),
                    ),
                )
            }
            onBack()
        }
        PillButton("إزالة من المكتبة", Icons.Rounded.Delete, Modifier.fillMaxWidth(), dark = false) { confirmDelete = true }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("إزالة الكتاب الصوتي؟") },
            text = { Text("الملفات على الموبايل لن تُحذف. سيظهر الكتاب مرة أخرى عند تحديث الفولدر.") },
            confirmButton = { TextButton({ confirmDelete = false; container.appScope.launch { container.audio.delete(b) }; onBack() }) { Text("إزالة") } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("إلغاء") } },
        )
    }
}
