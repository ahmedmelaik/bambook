package com.bambook.app.ui.reader

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bambook.app.formats.HtmlUtil
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam

/** A footnote of the book: its words, and the place they come from. */
data class BookNote(val text: String, val uri: Uri)

/** The note over the page, so the reader keeps their place. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteSheet(note: BookNote, onGo: (() -> Unit)?, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 22.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.AutoMirrored.Rounded.Notes, null, tint = Bam.Coral, modifier = Modifier.size(22.dp))
                Text(s.t("هامش", "Note"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (onGo != null) TextButton(onGo) { Text(s.t("اذهب إلى موضعه", "Go to its place"), color = Bam.Coral) }
            }
            SelectionContainer(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(
                    note.text, color = Bam.Ink, modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 30.sp, textDirection = if (HtmlUtil.looksRtl(note.text)) TextDirection.Rtl else TextDirection.Ltr),
                )
            }
        }
    }
}
