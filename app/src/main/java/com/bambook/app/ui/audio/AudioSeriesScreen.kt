package com.bambook.app.ui.audio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import android.net.Uri
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.runtime.LaunchedEffect
import com.bambook.app.data.FolderKind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.bambook.app.AppContainer
import com.bambook.app.data.AudioBook
import com.bambook.app.data.SharedField
import com.bambook.app.data.mostUsed
import com.bambook.app.data.shared
import com.bambook.app.playback.PlayerConnection
import com.bambook.app.ui.Routes
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.CoverFan
import com.bambook.app.ui.components.ProgressLine
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.SwipeCapsule
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.formatHours
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.home.fmtIndex
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.library.BulkEditDialog
import com.bambook.app.ui.library.SeriesDialog
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.launch

/** One audiobook series: covers, overall progress, "continue" button and the books in order. */
@Composable
fun AudioSeriesScreen(container: AppContainer, name: String, nav: NavController) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val all by remember { container.audio.observeBooks() }.collectAsStateWithLifecycle(emptyList())
    val player by PlayerConnection.state.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf(false) }
    var bulkEdit by remember { mutableStateOf(false) }
    val books = remember(all, name) { all.filter { it.series.trim() == name.trim() }.sortedWith(audioSeriesOrder) }
    // Series made by the folder choice can be turned back from here.
    var folder by remember { mutableStateOf<Uri?>(null) }
    var choosing by remember { mutableStateOf(false) }
    LaunchedEffect(books.firstOrNull()?.folderUri) {
        folder = books.firstOrNull()?.let { container.audio.folderOf(it) }?.takeIf { container.audio.kindOf(it) == FolderKind.SERIES }
    }
    val target = books.firstOrNull { it.id == player.bookId && !it.finished } ?: books.resumeTarget()

    fun number(i: Int, b: AudioBook) = b.seriesIndex?.let { fmtIndex(it) } ?: "${i + 1}"
    fun playOrPause(b: AudioBook) {
        if (player.bookId == b.id && player.error == null) PlayerConnection.toggle()
        else container.appScope.launch { PlayerConnection.play(context, b, container.audio.getTracks(b.id), if (b.finished) 0 else null) }
    }

    LazyColumn(
        Modifier.fillMaxSize().background(Bam.Page).statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 60.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, s.t("رجوع", "Back")) { nav.popBackStack() }
                Text(s.t("سلسلة صوتية", "Audio series"), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                if (folder != null) {
                    RoundButton(Icons.Rounded.Folder, s.t("نوع المجلد", "Folder type"), Modifier.padding(end = 10.dp)) { choosing = true }
                }
                RoundButton(Icons.Rounded.EditNote, s.t("تعديل بيانات كتب السلسلة", "Edit details of all books"), Modifier.padding(end = 10.dp)) { bulkEdit = true }
                RoundButton(Icons.Rounded.Edit, s.t("تعديل اسم السلسلة", "Rename series")) { renaming = true }
            }
        }
        if (books.isNotEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CoverFan(books.take(3).map { it.coverPath to it.title }, 1f, Modifier.size(186.dp), radius = 20.dp)
                Text(name, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 12.dp))
                val done = books.count { it.finished }
                Text(
                    listOf(s.books(books.size), formatHours(books.sumOf { it.totalDurationMs }, s), s.t("استمعت إلى $done من ${books.size}", "Heard $done of ${books.size}")).joinToString(" • "),
                    color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                )
                if (target != null) {
                    val no = number(books.indexOf(target), target)
                    val label = when {
                        target.id == player.bookId && player.isPlaying -> s.t("إيقاف الكتاب $no", "Pause book $no")
                        target.finished -> s.t("الاستماع من البداية", "Listen again")
                        target.started -> s.t("متابعة الكتاب $no", "Continue book $no")
                        else -> s.t("بدء الكتاب $no", "Start book $no")
                    }
                    SwipeCapsule(
                        label, if (target.id == player.bookId && player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        Modifier.padding(top = 16.dp),
                    ) { playOrPause(target) }
                }
            }
        }
        itemsIndexed(books, key = { _, b -> b.id }) { i, b ->
            val active = b.id == player.bookId
            val shape = RoundedCornerShape(24.dp)
            val sub = if (active) Bam.OnDark.copy(alpha = 0.7f) else Bam.Muted
            Row(
                Modifier.fillMaxWidth().soft(if (active) Tone.DEEP else Tone.CARD, shape)
                    .clickable { nav.navigate(Routes.player(b.id)) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    number(i, b), color = if (active) Color.White else Bam.Ink, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                    maxLines = 1, modifier = Modifier.widthIn(min = 28.dp).padding(end = 8.dp),
                )
                Cover(b.coverPath, b.title, Modifier.size(56.dp), radius = 14.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(b.title, color = if (active) Color.White else Bam.Ink, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val left = (b.totalDurationMs * (1f - b.progress)).toLong()
                    Text(
                        when {
                            b.finished -> s.t("مكتمل • ", "Finished • ") + formatHours(b.totalDurationMs, s)
                            b.started -> s.t("المتبقي ", "Left: ") + formatHours(left, s)
                            else -> formatHours(b.totalDurationMs, s)
                        },
                        color = sub, style = MaterialTheme.typography.bodySmall,
                    )
                    if (b.started) ProgressLine(b.progress, Modifier.fillMaxWidth().padding(top = 5.dp), track = if (active) Color.White.copy(alpha = 0.2f) else Bam.Stroke, bar = if (active) Bam.CoralOnDark else Bam.Coral)
                }
                if (b.finished && !active) Icon(Icons.Rounded.CheckCircle, s.t("مكتمل", "Finished"), tint = Color(0xFF3F8A60), modifier = Modifier.padding(8.dp).size(26.dp))
                else RoundButton(
                    if (active && player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, s.t("تشغيل", "Play"),
                    tone = if (active) Tone.NIGHT else Tone.LIGHT,
                ) { playOrPause(b) }
            }
        }
    }

    folder?.takeIf { choosing }?.let { f ->
        FolderKindDialog(container, s, f, onDismiss = { choosing = false }) { kind ->
            choosing = false
            container.appScope.launch { PlayerConnection.release(container.audio.setFolderKind(f, kind)) }
            if (kind != FolderKind.SERIES) nav.popBackStack()
        }
    }
    if (bulkEdit) {
        val chosen = books
        BulkEditDialog(
            s, chosen.size, SharedField.entries.associateWith { f -> chosen.map { it.shared(f) } },
            authors = all.map { it.author }.mostUsed(), onDismiss = { bulkEdit = false },
        ) { values ->
            val ids = chosen.map { it.id }
            container.appScope.launch { container.audio.setShared(ids, values) }
            bulkEdit = false
        }
    }
    if (renaming) {
        SeriesDialog(
            s, existing = emptyList(), initial = name, autoDefault = false,
            onDismiss = { renaming = false },
            onConfirm = { newName, auto ->
                val ids = books.map { it.id }
                container.appScope.launch { container.audio.setSeries(ids, newName, auto) }
                renaming = false
                if (newName.trim() != name.trim()) {
                    nav.popBackStack()
                    if (newName.isNotBlank()) nav.navigate(Routes.audioSeries(newName.trim()))
                }
            },
        )
    }
}
