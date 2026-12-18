package com.bambook.app.ui.audio

import android.net.Uri
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.bambook.app.AppContainer
import com.bambook.app.data.FolderInfo
import com.bambook.app.data.FolderKind
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.theme.Bam

internal fun FolderKind.label(s: Strings) = when (this) {
    FolderKind.ONE -> s.t("رواية واحدة", "One novel")
    FolderKind.MANY -> s.t("عدة روايات", "Several novels")
    FolderKind.SERIES -> s.t("سلسلة روايات", "A series")
}

private fun FolderKind.hint(s: Strings) = when (this) {
    FolderKind.ONE -> s.t("جميع الملفات داخله فصول من رواية واحدة", "All the files inside are chapters of one novel")
    FolderKind.MANY -> s.t("كل ملف رواية مستقلة، وكل مجلد داخله رواية", "Each file is a novel, and so is each folder inside")
    FolderKind.SERIES -> s.t("مثل عدة روايات، لكنها مجمّعة بالترتيب في سلسلة باسم المجلد", "Like several novels, grouped in order under the folder's name")
}

/** "What is in this folder?": one novel, several, or a series. */
@Composable
internal fun FolderKindDialog(container: AppContainer, s: Strings, folder: Uri, onDismiss: () -> Unit, onChoose: (FolderKind) -> Unit) {
    var info by remember(folder) { mutableStateOf<FolderInfo?>(null) }
    var kind by remember(folder) { mutableStateOf<FolderKind?>(null) }
    LaunchedEffect(folder) { info = runCatching { container.audio.folderInfo(folder) }.getOrNull()?.also { kind = it.kind } }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Bam.Paper,
        title = { Text(s.t("ماذا يحتوي هذا المجلد؟", "What is in this folder?")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                info?.let {
                    Text(
                        it.name + " • " + s.t("الملفات الصوتية: ${it.files} • المجلدات: ${it.folders}", "Audio files: ${it.files} • Folders: ${it.folders}"),
                        color = Bam.Muted, style = MaterialTheme.typography.bodySmall,
                    )
                }
                FolderKind.entries.forEach { k ->
                    val on = k == kind
                    val shape = RoundedCornerShape(20.dp)
                    Row(
                        Modifier.fillMaxWidth().clip(shape).border(if (on) 2.dp else 1.dp, if (on) Bam.Coral else Bam.Stroke, shape).clickable { kind = k }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val icon = when (k) {
                            FolderKind.ONE -> Icons.Rounded.Book
                            FolderKind.MANY -> Icons.Rounded.AutoStories
                            FolderKind.SERIES -> Icons.AutoMirrored.Rounded.LibraryBooks
                        }
                        Icon(icon, null, tint = if (on) Bam.Coral else Bam.Muted, modifier = Modifier.size(24.dp))
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(k.label(s), color = Bam.Ink, style = MaterialTheme.typography.titleSmall)
                            Text(k.hint(s), color = Bam.Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton({ kind?.let(onChoose) }, enabled = kind != null) { Text(s.t("تطبيق", "Apply"), color = Bam.Coral) } },
        dismissButton = { TextButton(onDismiss) { Text(s.t("إلغاء", "Cancel")) } },
    )
}
