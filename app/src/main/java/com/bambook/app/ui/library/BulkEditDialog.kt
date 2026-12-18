package com.bambook.app.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import com.bambook.app.data.SharedField
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.theme.Bam

/**
 * One form for details that several books share. [current] holds the value of each field in every chosen book.
 * Only the fields the reader changed are handed to [onSave].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BulkEditDialog(
    s: Strings,
    count: Int,
    current: Map<SharedField, List<String>>,
    authors: List<String>,
    onDismiss: () -> Unit,
    onSave: (Map<SharedField, String>) -> Unit,
) {
    val common = remember { current.mapValues { (_, all) -> all.map { it.trim() }.distinct().singleOrNull() } }
    val typed = remember { mutableStateMapOf<SharedField, String>().apply { common.forEach { (f, v) -> put(f, v.orEmpty()) } } }
    val changed = typed.filter { (f, v) -> v.trim() != common[f].orEmpty() }.mapValues { it.value.trim() }

    var typing by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Bam.Paper,
        title = { Text(s.t("تعديل بيانات الكتب ($count)", "Edit details ($count books)")) },
        text = {
            // Short enough while typing to keep the buttons above the keyboard. A dialog does not report the keyboard reliably.
            Column(Modifier.onFocusChanged { typing = it.hasFocus }.then(if (typing) Modifier.heightIn(max = 250.dp) else Modifier).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    s.t("تُحفظ الخانات التي تغيّرها فقط، وتبقى البقية كما هي في كل كتاب.", "Only the fields you change are saved. The rest stay as they are in each book."),
                    color = Bam.Muted, style = MaterialTheme.typography.bodySmall,
                )
                current.keys.forEach { f ->
                    val name = when (f) {
                        SharedField.AUTHOR -> s.t("المؤلف", "Author")
                        SharedField.NARRATOR -> s.t("الراوي / القارئ", "Narrator")
                        SharedField.GENRE -> s.t("التصنيف", "Genre")
                        SharedField.YEAR -> s.t("السنة", "Year")
                    }
                    val value = typed[f].orEmpty()
                    BamField(if (common[f] == null) name + s.t(" (قيم مختلفة)", " (different values)") else name, value) { typed[f] = it }
                    if (f == SharedField.AUTHOR) {
                        val offers = authors.filter { it != value && it.contains(value.trim(), ignoreCase = true) }.take(6)
                        if (offers.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            offers.forEach { a -> Chip(a, false) { typed[f] = a } }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton({ onSave(changed) }, enabled = changed.isNotEmpty()) { Text(s.t("حفظ", "Save")) } },
        dismissButton = { TextButton(onDismiss) { Text(s.t("إلغاء", "Cancel")) } },
    )
}
