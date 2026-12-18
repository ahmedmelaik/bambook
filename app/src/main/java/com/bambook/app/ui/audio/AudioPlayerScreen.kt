package com.bambook.app.ui.audio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.bambook.app.AppContainer
import com.bambook.app.playback.PlayerConnection
import com.bambook.app.ui.Routes
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.Waveform
import com.bambook.app.ui.components.formatDuration
import com.bambook.app.ui.theme.Bam
import com.bambook.app.ui.i18n.tr
import kotlinx.coroutines.launch

private val SPEEDS = listOf(0.75f, 1f, 1.1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f)
private val SLEEP = listOf(Triple(0, "إيقاف المؤقت", "Off"), Triple(10, "10 دقائق", "10 min"), Triple(15, "15 دقيقة", "15 min"), Triple(30, "30 دقيقة", "30 min"), Triple(45, "45 دقيقة", "45 min"), Triple(60, "ساعة", "1 hour"))

@Composable
fun AudioPlayerScreen(container: AppContainer, bookId: Long, nav: NavController) {
    val book by container.audio.observeBook(bookId).collectAsStateWithLifecycle(null)
    val tracks by container.audio.observeTracks(bookId).collectAsStateWithLifecycle(emptyList())
    val st by PlayerConnection.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val b = book ?: return
    val loaded = st.bookId == bookId
    var seek by remember { mutableStateOf<Float?>(null) }
    var speedMenu by remember { mutableStateOf(false) }
    var sleepMenu by remember { mutableStateOf(false) }

    val trackIdx = if (loaded) st.trackIndex else b.currentTrack
    val pos = if (loaded) st.positionMs else b.positionMs
    val dur = if (loaded) st.durationMs else tracks.getOrNull(b.currentTrack)?.durationMs ?: 0

    fun playFrom(track: Int?) = container.appScope.launch { PlayerConnection.play(context, b, container.audio.getTracks(b.id), track) }

    LazyColumn(
        Modifier.fillMaxSize().background(Bam.Cream).statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 40.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("رجوع", "Back")) }
                Text(tr("يُشغَّل الآن", "Now playing"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                IconButton({ nav.navigate(Routes.audioEdit(b.id)) }) { Icon(Icons.Rounded.Edit, tr("تعديل", "Edit")) }
            }
        }
        item {
            // Artwork in a glossy frame with orbs, like the hero of the reference design.
            Box(Modifier.fillMaxWidth().height(330.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(Brush.radialGradient(listOf(Bam.ForestTint, Color.Transparent)), radius = size.minDimension * 0.6f)
                    fun orb(c: Offset, r: Float, col: Color) = drawCircle(
                        Brush.radialGradient(listOf(Color.White, col), center = c + Offset(-r * 0.4f, -r * 0.4f), radius = r * 1.6f), r, c,
                    )
                    orb(Offset(size.width * 0.82f, size.height * 0.2f), 9.dp.toPx(), Bam.Coral)
                    orb(Offset(size.width * 0.16f, size.height * 0.7f), 12.dp.toPx(), Bam.Forest)
                    orb(Offset(size.width * 0.86f, size.height * 0.82f), 6.dp.toPx(), Bam.Coral)
                }
                Box(
                    Modifier.size(250.dp).rotate(-4f).shadow(28.dp, RoundedCornerShape(56.dp, 30.dp, 60.dp, 34.dp), spotColor = Bam.Forest)
                        .clip(RoundedCornerShape(56.dp, 30.dp, 60.dp, 34.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF2F7A57), Bam.Coral.copy(alpha = 0.85f))))
                        .padding(6.dp),
                ) { Cover(b.coverPath, b.title, Modifier.fillMaxSize(), radius = 50.dp) }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(b.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val who = listOf(b.author, b.narrator.takeIf { it.isNotBlank() }?.let { tr("بصوت $it", "Read by $it") }).filterNot { it.isNullOrBlank() }.joinToString(" • ")
                if (who.isNotBlank()) Text(who, color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                Text(tracks.getOrNull(trackIdx)?.title ?: "", style = MaterialTheme.typography.labelLarge, color = Bam.Coral, modifier = Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        item {
            // Dark control card
            val shape = RoundedCornerShape(28.dp)
            Column(
                Modifier.fillMaxWidth().padding(20.dp).shadow(16.dp, shape).clip(shape)
                    .background(Brush.verticalGradient(listOf(Bam.Forest, Color(0xFF10271F)))).padding(18.dp),
            ) {
                val progress = seek ?: if (dur > 0) pos.toFloat() / dur else 0f
                Waveform(progress, Modifier.fillMaxWidth().height(36.dp), bars = 42)
                Slider(
                    value = progress.coerceIn(0f, 1f),
                    onValueChange = { seek = it },
                    onValueChangeFinished = { seek?.let { if (loaded) PlayerConnection.seekTo((it * dur).toLong()) }; seek = null },
                    colors = SliderDefaults.colors(thumbColor = Bam.Coral, activeTrackColor = Bam.Coral, inactiveTrackColor = Color.White.copy(alpha = 0.2f)),
                )
                Row {
                    Text(formatDuration(((seek ?: -1f).takeIf { it >= 0 }?.let { (it * dur).toLong() }) ?: pos), color = Bam.OnDark.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    Text("${trackIdx + 1} / ${tracks.size}", color = Bam.OnDark.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                    Text(formatDuration(dur), color = Bam.OnDark.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    CtlButton(Icons.Rounded.SkipPrevious) { if (loaded) PlayerConnection.previous() }
                    CtlButton(Icons.Rounded.Replay10) { if (loaded) PlayerConnection.skip(-15_000) }
                    Box(
                        Modifier.size(70.dp).shadow(12.dp, CircleShape, spotColor = Bam.Coral).clip(CircleShape).background(Bam.Coral)
                            .clickable { if (loaded) PlayerConnection.toggle() else playFrom(null) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(if (loaded && st.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(36.dp)) }
                    CtlButton(Icons.Rounded.Forward30) { if (loaded) PlayerConnection.skip(30_000) }
                    CtlButton(Icons.Rounded.SkipNext) { if (loaded) PlayerConnection.next() }
                }
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        PillChip(Icons.Rounded.Speed, "${if (loaded) st.speed else b.playbackSpeed}x") { speedMenu = true }
                        DropdownMenu(speedMenu, { speedMenu = false }) {
                            SPEEDS.forEach { s ->
                                DropdownMenuItem(text = { Text("${s}x") }, onClick = {
                                    speedMenu = false
                                    PlayerConnection.setSpeed(s)
                                    container.appScope.launch { container.audio.saveSpeed(b.id, s) }
                                })
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        val rem = st.sleepRemainingMs
                        PillChip(Icons.Rounded.Bedtime, if (rem > 0) formatDuration(rem) else tr("مؤقت النوم", "Sleep timer")) { sleepMenu = true }
                        DropdownMenu(sleepMenu, { sleepMenu = false }) {
                            SLEEP.forEach { (m, ar, en) ->
                                DropdownMenuItem(text = { Text(tr(ar, en)) }, onClick = { sleepMenu = false; PlayerConnection.setSleep(m) })
                            }
                        }
                    }
                }
            }
        }
        if (b.description.isNotBlank()) {
            item {
                Text(b.description, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
            }
        }
        item { Text(tr("الفصول", "Chapters"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)) }
        itemsIndexed(tracks, key = { _, t -> t.id }) { i, t ->
            val current = i == trackIdx
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (current) Bam.CoralSoft else Color.Transparent)
                    .clickable { if (loaded) PlayerConnection.play(context, b, tracks, i) else playFrom(i) }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(30.dp).clip(CircleShape).background(if (current) Bam.Coral else Bam.Paper).border(1.dp, Bam.Stroke, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text("${i + 1}", color = if (current) Color.White else Bam.Ink, style = MaterialTheme.typography.labelSmall) }
                Text(
                    t.title, modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(formatDuration(t.durationMs), color = Bam.Muted, style = MaterialTheme.typography.labelSmall)
            }
        }
        item { Box(Modifier.navigationBarsPadding().width(1.dp)) }
    }
}

@Composable
private fun CtlButton(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun PillChip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.1f)).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = Bam.Coral, modifier = Modifier.size(18.dp))
        Text("  $text", color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}
