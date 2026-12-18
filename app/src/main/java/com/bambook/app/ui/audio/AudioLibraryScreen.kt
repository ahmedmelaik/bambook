package com.bambook.app.ui.audio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import android.net.Uri
import com.bambook.app.AppContainer
import com.bambook.app.data.AudioBook
import com.bambook.app.data.SafTree
import com.bambook.app.playback.PlayerConnection
import com.bambook.app.playback.PlayerState
import com.bambook.app.ui.Routes
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.EmptyState
import com.bambook.app.ui.components.GlassCard
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.ProgressLine
import com.bambook.app.ui.components.Waveform
import com.bambook.app.ui.components.formatDuration
import com.bambook.app.ui.theme.Bam
import com.bambook.app.ui.i18n.tr
import kotlinx.coroutines.launch

@Composable
fun AudioLibraryScreen(container: AppContainer, nav: NavController) {
    val books by container.audio.observeBooks().collectAsStateWithLifecycle(emptyList())
    val roots by container.audio.observeRoots().collectAsStateWithLifecycle(emptyList())
    val scanning by container.audio.scanning.collectAsStateWithLifecycle()
    val player by PlayerConnection.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) container.appScope.launch { container.audio.addRoot(uri) }
    }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 190.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text(tr("الكتب الصوتية", "Audiobooks"), style = MaterialTheme.typography.displaySmall)
                Text(tr("اختر فولدر من الموبايل؛ كل فولدر فيه ملفات صوت يصبح كتاباً", "Pick a folder on your phone; every folder with audio files becomes a book"), color = Bam.Muted, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(tr("اختيار فولدر", "Pick folder"), Icons.Rounded.CreateNewFolder, Modifier.weight(1.2f)) { pickFolder.launch(null) }
                    PillButton(tr("تحديث", "Refresh"), Icons.Rounded.Refresh, Modifier.weight(0.8f), dark = false) {
                        container.appScope.launch { container.audio.rescanAll() }
                    }
                }
                if (scanning) {
                    Text(tr("جارٍ البحث عن الكتب الصوتية…", "Looking for audiobooks…"), style = MaterialTheme.typography.bodySmall, color = Bam.Muted, modifier = Modifier.padding(top = 10.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp), color = Bam.Coral, trackColor = Bam.Stroke)
                }
                if (roots.isNotEmpty()) {
                    LazyRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(roots) { r ->
                            Row(
                                Modifier.clip(RoundedCornerShape(50)).background(Bam.Paper).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Folder, null, tint = Bam.Forest, modifier = Modifier.size(16.dp))
                                Text(" " + SafTree.displayName(context, Uri.parse(r.treeUri)), style = MaterialTheme.typography.labelMedium)
                                Box(Modifier.size(28.dp).clip(CircleShape).clickable { container.appScope.launch { container.audio.removeRoot(r) } }, contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Close, tr("إزالة", "Remove"), modifier = Modifier.size(14.dp), tint = Bam.Muted)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (books.isEmpty() && !scanning) {
            item {
                EmptyState(Icons.Rounded.Headphones, tr("لا توجد كتب صوتية بعد", "No audiobooks yet"), tr("اضغط \"اختيار فولدر\" وحدد فولدر الكتب الصوتية على الموبايل. تقدر بعدها تغيّر الصورة والبيانات لكل كتاب.", "Tap \"Pick folder\" and choose your audiobooks folder. You can then change the cover and details of each book."))
            }
        }
        items(books, key = { it.id }) { b ->
            AudioBookCard(
                b, player,
                onOpen = { nav.navigate(Routes.player(b.id)) },
                onEdit = { nav.navigate(Routes.audioEdit(b.id)) },
                onPlay = {
                    if (player.bookId == b.id) PlayerConnection.toggle()
                    else container.appScope.launch { PlayerConnection.play(context, b, container.audio.getTracks(b.id)) }
                },
            )
        }
    }
}

@Composable
private fun AudioBookCard(b: AudioBook, player: PlayerState, onOpen: () -> Unit, onEdit: () -> Unit, onPlay: () -> Unit) {
    val active = player.bookId == b.id
    GlassCard(Modifier.fillMaxWidth(), radius = 22.dp, color = if (active) Bam.Forest else Bam.Glass, onClick = onOpen) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(b.coverPath, b.title, Modifier.size(78.dp), radius = 16.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                val fg = if (active) Color.White else Bam.Ink
                val sub = if (active) Bam.OnDark.copy(alpha = 0.7f) else Bam.Muted
                Text(b.title, style = MaterialTheme.typography.titleLarge, color = fg, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val who = listOf(b.author, b.narrator.takeIf { it.isNotBlank() }?.let { tr("بصوت $it", "Read by $it") }).filterNot { it.isNullOrBlank() }.joinToString(" • ")
                if (who.isNotBlank()) Text(who, style = MaterialTheme.typography.bodySmall, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(formatDuration(b.totalDurationMs), style = MaterialTheme.typography.labelSmall, color = sub, modifier = Modifier.padding(top = 2.dp))
                if (active) Waveform(if (player.durationMs > 0) player.positionMs.toFloat() / player.durationMs else 0f, Modifier.fillMaxWidth().padding(top = 6.dp).height(18.dp))
                else if (b.lastPlayedAt > 0) ProgressLine(b.progress, Modifier.fillMaxWidth().padding(top = 6.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(44.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(Bam.Coral).clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center,
                ) { Icon(if (active && player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White) }
                Box(Modifier.padding(top = 6.dp).size(34.dp).clip(CircleShape).clickable(onClick = onEdit), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Edit, tr("تعديل", "Edit"), tint = if (active) Bam.OnDark else Bam.Muted, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/** Compact player shown above the bottom bar. */
@Composable
fun MiniPlayer(state: PlayerState, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().shadow(12.dp, shape).clip(shape)
            .background(Brush.horizontalGradient(listOf(Bam.Forest, Color(0xFF10271F))))
            .clickable(onClick = onOpen).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(state.artworkPath, state.bookTitle, Modifier.size(44.dp), radius = 12.dp)
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(state.bookTitle, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(state.title, color = Bam.OnDark.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Waveform(if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f, Modifier.size(width = 60.dp, height = 22.dp), bars = 14)
        Box(
            Modifier.padding(start = 8.dp).size(40.dp).clip(CircleShape).background(Bam.Coral).clickable { PlayerConnection.toggle() },
            contentAlignment = Alignment.Center,
        ) { Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White) }
    }
}
