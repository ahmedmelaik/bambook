package com.bambook.app.ui.audio

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bambook.app.data.AudioMark
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.formatDuration
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.library.BamField
import com.bambook.app.ui.theme.Bam

/** One saved moment: tap to play from it, pen to change the note or delete. [time] is null when its file is gone. */
@Composable
fun AudioMarkRow(m: AudioMark, time: String?, onPlay: () -> Unit, onEdit: () -> Unit) {
    val s = LocalStrings.current
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 5.dp).soft(Tone.CARD, shape, 3.dp).clickable(onClick = onPlay).padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Bookmark, null, tint = Bam.Coral, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            if (m.note.isNotBlank()) Text(m.note, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(time ?: s.t("الملف غير موجود", "File not found"), m.label.ifBlank { null }).joinToString(" • "),
                color = if (m.note.isBlank()) Bam.Ink else Bam.Muted, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onEdit), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Edit, s.t("تعديل الملاحظة", "Edit the note"), tint = Bam.Muted, modifier = Modifier.size(18.dp))
        }
    }
}

/** Note of a new or existing moment. [onDelete] is null for a new one. */
@Composable
fun MarkDialog(time: String, initial: String, onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (String) -> Unit) {
    val s = LocalStrings.current
    var note by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Bam.Paper,
        title = { Text(s.t("علامة عند $time", "Bookmark at $time")) },
        text = { BamField(s.t("ملاحظة (اختياري)", "Note (optional)"), note, singleLine = false) { note = it } },
        confirmButton = { TextButton({ onSave(note) }) { Text(s.t("حفظ", "Save")) } },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onDelete) { Text(s.t("حذف", "Delete"), color = Bam.Coral) }
                TextButton(onDismiss) { Text(s.t("إلغاء", "Cancel")) }
            }
        },
    )
}

/** Skip silent parts (all books) and raise quiet recordings (this book). */
@Composable
fun SoundDialog(skip: Boolean, onSkip: (Boolean) -> Unit, boost: Int, onBoost: (Int) -> Unit, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Bam.Paper,
        title = { Text(s.t("الصوت", "Sound")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.t("تخطي فترات الصمت", "Skip silence"), style = MaterialTheme.typography.titleSmall)
                        Text(s.t("لكل الكتب الصوتية", "For all audiobooks"), color = Bam.Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(skip, onSkip, colors = SwitchDefaults.colors(checkedTrackColor = Bam.Coral))
                }
                Column {
                    Text(s.t("تقوية الصوت", "Volume boost"), style = MaterialTheme.typography.titleSmall)
                    Text(s.t("لهذا الكتاب فقط، للتسجيلات الضعيفة", "For this book only, for quiet recordings"), color = Bam.Muted, style = MaterialTheme.typography.bodySmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to s.t("بلا تقوية", "Off"), 4 to "+1", 8 to "+2", 12 to "+3").forEach { (db, label) -> Chip(label, boost == db) { onBoost(db) } }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(s.t("تم", "Done")) } },
    )
}

internal fun AudioMark.timeIn(place: Pair<Int, Long>?): String? = place?.let { formatDuration(it.second) }
