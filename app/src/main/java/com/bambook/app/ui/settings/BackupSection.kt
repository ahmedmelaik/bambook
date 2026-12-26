package com.bambook.app.ui.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bambook.app.AppContainer
import com.bambook.app.data.Words
import com.bambook.app.playback.AudioFx
import com.bambook.app.speech.Sayings
import com.bambook.app.speech.Voices
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

/** Save everything into one file, or bring it back. */
@Composable
fun BackupSection(container: AppContainer) {
    val s = LocalStrings.current
    val context = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    var savedAt by remember { mutableStateOf(container.backup.lastSaved()) }
    val waiting by container.backup.waiting.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { container.backup.loadWaiting() }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) container.appScope.launch {
            busy = true
            val n = runCatching { container.backup.save(uri) }.getOrNull()
            busy = false
            savedAt = container.backup.lastSaved()
            Toast.makeText(
                context, if (n != null) s.t("حُفظت النسخة (عدد الكتب: $n)", "Backup saved ($n books)") else s.t("تعذّر حفظ النسخة", "Could not save the backup"), Toast.LENGTH_LONG,
            ).show()
        }
    }
    val restore = rememberRestore(container, onBusy = { busy = it })

    Text(s.t("النسخة الاحتياطية", "Backup"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
    Text(
        s.t(
            "ملف واحد يضم تقدّمك وسلاسلك وأغلفتك وعلاماتك وإعداداتك. ملفات الكتب نفسها ليست داخله.",
            "One file with your progress, series, covers, bookmarks and settings. The book files themselves are not inside.",
        ),
        color = Bam.Muted, style = MaterialTheme.typography.bodyMedium,
    )
    if (savedAt > 0) Text(
        s.t("آخر نسخة: ", "Last backup: ") + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(savedAt)), color = Bam.Muted, style = MaterialTheme.typography.bodySmall,
    )
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Bam.Coral, trackColor = Bam.Stroke)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PillButton(s.t("حفظ نسخة", "Save"), Icons.Rounded.SaveAlt, Modifier.weight(1f)) { if (!busy) save.launch("Pickbook-${LocalDate.now()}.zip") }
        PillButton(s.t("استرجاع", "Restore"), Icons.Rounded.Restore, Modifier.weight(1f), dark = false) { if (!busy) restore() }
    }
    if (waiting > 0) Column {
        Text(
            s.t(
                "بيانات بانتظار ملفاتها: $waiting. أضف مجلد الكتب أو الصوتيات وستعود بياناتها تلقائيًا.",
                "Books waiting for their files: $waiting. Add your books or audiobooks folder and their details come back by themselves.",
            ),
            color = Bam.Coral, style = MaterialTheme.typography.bodyMedium,
        )
        TextButton({ container.appScope.launch { container.backup.forgetWaiting() } }) { Text(s.t("عدم الانتظار", "Stop waiting"), color = Bam.Muted) }
    }
}

/** Returns a function that asks for a backup file, confirms, and restores it. */
@Composable
fun rememberRestore(container: AppContainer, onBusy: (Boolean) -> Unit = {}, onDone: () -> Unit = {}): () -> Unit {
    val s = LocalStrings.current
    val context = LocalContext.current
    var chosen by remember { mutableStateOf<Uri?>(null) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> chosen = uri }
    chosen?.let { uri ->
        AlertDialog(
            onDismissRequest = { chosen = null }, containerColor = Bam.Paper,
            title = { Text(s.t("استرجاع هذه النسخة؟", "Restore this backup?")) },
            text = {
                Text(
                    s.t(
                        "ستحل بيانات الكتب والإعدادات المحفوظة محل الحالية. يبقى تقدّم القراءة الأحدث، ولن يُحذف أي كتاب.",
                        "The saved book details and settings replace the current ones. The newer reading progress is kept, and no book is deleted.",
                    ),
                )
            },
            confirmButton = {
                TextButton({
                    chosen = null
                    container.appScope.launch {
                        onBusy(true)
                        val r = runCatching { container.backup.restore(uri) }.getOrNull()
                        AudioFx.load(context)
                        Words.load(context)
                        com.bambook.app.data.Wishes.load(context)
                        com.bambook.app.data.Shelves.load(context)
                        Sayings.load(context)
                        Voices.load(context)
                        onBusy(false)
                        Toast.makeText(
                            context,
                            when {
                                r == null -> s.t("هذا الملف ليس نسخة احتياطية من Pickbook", "This file is not a Pickbook backup")
                                r.waiting == 0 -> s.t("اكتمل الاسترجاع (عدد الكتب: ${r.restored})", "Restored (${r.restored} books)")
                                else -> s.t("استُرجع ${r.restored}، وينتظر ${r.waiting} إضافة ملفاته", "${r.restored} restored, ${r.waiting} waiting for their files")
                            },
                            Toast.LENGTH_LONG,
                        ).show()
                        if (r != null) onDone()
                    }
                }) { Text(s.t("استرجاع", "Restore")) }
            },
            dismissButton = { TextButton({ chosen = null }) { Text(s.t("إلغاء", "Cancel")) } },
        )
    }
    return { open.launch(arrayOf("*/*")) }
}
