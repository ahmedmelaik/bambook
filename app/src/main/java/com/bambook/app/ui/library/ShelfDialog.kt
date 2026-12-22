package com.bambook.app.ui.library

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bambook.app.data.ShelfList
import com.bambook.app.data.Shelves
import com.bambook.app.ui.components.BamField
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam

/** Puts books ([files] are their file names) on the reader's shelves, or takes them off. A book can stand on several. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShelfDialog(files: Set<String>, onDismiss: () -> Unit, onDone: () -> Unit = onDismiss) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val all by Shelves.all.collectAsStateWithLifecycle()
    // On when every chosen book already stands there.
    val before = remember { all.filter { it.books.containsAll(files) }.map { it.name }.toSet() }
    var chosen by remember { mutableStateOf(before) }
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Bam.Paper,
        title = { Text(s.t("رفوفي", "My shelves")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (all.isNotEmpty()) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    all.forEach { sh ->
                        val on = sh.name in chosen
                        Chip(sh.name, on, icon = if (on) Icons.Rounded.Check else null) { chosen = if (on) chosen - sh.name else chosen + sh.name }
                    }
                }
                BamField(s.t("رف جديد", "New shelf"), name) { name = it.take(ShelfList.MAX_NAME) }
                Text(
                    s.t("مثل: للسفر، مراجع، لأطفالي. يمكن وضع الكتاب على أكثر من رف.", "For example: Travel, Reference, For the kids. A book can stand on several shelves."),
                    color = Bam.Muted, style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton({
                Shelves.place(context, files, on = chosen - before + listOf(name).filter { it.isNotBlank() }, off = before - chosen)
                onDone()
            }) { Text(s.t("حفظ", "Save")) }
        },
        dismissButton = { TextButton(onDismiss) { Text(s.t("إلغاء", "Cancel")) } },
    )
}

/** Gives a shelf another name. [onDone] gets the name it has now. */
@Composable
fun RenameShelfDialog(shelf: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    var name by remember { mutableStateOf(shelf) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Bam.Paper,
        title = { Text(s.t("اسم الرف", "Shelf name")) },
        text = { BamField(s.t("الاسم", "Name"), name) { name = it.take(ShelfList.MAX_NAME) } },
        confirmButton = {
            TextButton({
                if (Shelves.rename(context, shelf, name)) onDone(ShelfList.clean(name))
                else Toast.makeText(context, s.t("اكتب اسمًا لا يحمله رف آخر", "Write a name no other shelf has"), Toast.LENGTH_SHORT).show()
            }) { Text(s.t("حفظ", "Save")) }
        },
        dismissButton = { TextButton(onDismiss) { Text(s.t("إلغاء", "Cancel")) } },
    )
}
