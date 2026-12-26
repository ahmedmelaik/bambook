package com.bambook.app.ui.audio

import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.LazyListScope
import com.bambook.app.ui.components.sideRoom
import com.bambook.app.ui.components.isWide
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.GraphicEq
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.bambook.app.AppContainer
import com.bambook.app.data.AudioMark
import com.bambook.app.playback.AudioFx
import com.bambook.app.playback.PlayerConnection
import com.bambook.app.ui.Routes
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.LitDial
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.ThinSlider
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.theme.AppStyle
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.home.fmtIndex
import com.bambook.app.ui.components.formatDuration
import com.bambook.app.ui.theme.Bam
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.tr
import kotlinx.coroutines.launch

private val SPEEDS = listOf(0.75f, 1f, 1.1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f)
private val SLEEP = listOf(Triple(0, "إيقاف المؤقت", "Off"), Triple(10, "10 دقائق", "10 min"), Triple(15, "15 دقيقة", "15 min"), Triple(30, "30 دقيقة", "30 min"), Triple(45, "45 دقيقة", "45 min"), Triple(60, "ساعة", "1 hour"))

@Composable
fun AudioPlayerScreen(container: AppContainer, bookId: Long, nav: NavController) {
    val book by remember(bookId) { container.audio.observeBook(bookId) }.collectAsStateWithLifecycle(null)
    val tracks by remember(bookId) { container.audio.observeTracks(bookId) }.collectAsStateWithLifecycle(emptyList())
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

    // Whole-book progress for the ring; the slider below works on the current chapter.
    val total = tracks.sumOf { it.durationMs }
    val overall = if (total > 0) (tracks.take(trackIdx).sumOf { it.durationMs } + pos).toFloat() / total else b.progress

    fun playFrom(track: Int?, ms: Long = 0) = container.appScope.launch { container.audio.getBook(b.id)?.let { PlayerConnection.play(context, it, container.audio.getTracks(it.id), track, ms) } }

    val marks by remember(bookId) { container.audio.observeMarks(bookId) }.collectAsStateWithLifecycle(emptyList())
    val skipSilence by AudioFx.skipSilence.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { AudioFx.load(context) }
    var newMark by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    var editMark by remember { mutableStateOf<AudioMark?>(null) }
    var sound by remember { mutableStateOf(false) }
    val linked by remember(bookId) { container.books.observeLinked(bookId) }.collectAsStateWithLifecycle(null)
    var opening by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    newMark?.let { (t, ms) ->
        MarkDialog(formatDuration(ms), "", { newMark = null }, null) { note ->
            newMark = null
            container.appScope.launch { container.audio.addMark(b.id, t, ms, note) }
        }
    }
    editMark?.let { m ->
        MarkDialog(
            m.timeIn(container.audio.placeOf(m, tracks)).orEmpty(), m.note, { editMark = null },
            onDelete = { editMark = null; container.appScope.launch { container.audio.deleteMark(m) } },
        ) { note ->
            editMark = null
            container.appScope.launch { container.audio.updateMark(m.copy(note = note.trim())) }
        }
    }
    if (sound) SoundDialog(
        skipSilence, { AudioFx.setSkipSilence(context, it) }, b.boostDb,
        { db -> if (loaded) AudioFx.boostDb.value = db; container.appScope.launch { container.audio.saveBoost(b.id, db) } }, { sound = false },
    )

    // The cover's colour glows behind the top of the player.
    val tint = com.bambook.app.ui.components.rememberCoverColor(b.coverPath, b.title)
    Box(
        Modifier.fillMaxSize().background(Bam.Page)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to tint.copy(alpha = 0.55f), 0.5f to tint.copy(alpha = 0.12f), 1f to Color.Transparent)),
    )
    // On its side the phone shows the cover next to the buttons, not above them.
    val wide = isWide()
    val dial: @Composable (Dp) -> Unit = { size -> LitDial(overall, Modifier.size(size)) { d -> Cover(b.coverPath, b.title, Modifier.size(d * 0.71f), radius = d / 2) } }
    val list: LazyListScope.() -> Unit = {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, tr("رجوع", "Back")) { nav.popBackStack() }
                Text(
                    if (loaded && st.isPlaying) tr("قيد التشغيل", "Now playing") else tr("كتاب صوتي", "Audiobook"),
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                )
                RoundButton(Icons.Rounded.Edit, tr("تعديل", "Edit")) { nav.navigate(Routes.audioEdit(b.id)) }
            }
        }
        if (!wide) item {
            Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) { dial(292.dp) }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(b.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val who = listOf(b.author, b.narrator.takeIf { it.isNotBlank() }?.let { tr("بصوت $it", "Read by $it") }).filterNot { it.isNullOrBlank() }.joinToString(" • ")
                if (who.isNotBlank()) Text(who, color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                Text(tracks.getOrNull(trackIdx)?.title ?: "", style = MaterialTheme.typography.labelLarge, color = Bam.Coral, modifier = Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (b.series.isNotBlank()) {
                    Box(Modifier.padding(top = 10.dp)) {
                        Chip(b.series + (b.seriesIndex?.let { " • #" + fmtIndex(it) } ?: ""), false, icon = Icons.AutoMirrored.Rounded.LibraryBooks) {
                            nav.navigate(Routes.audioSeries(b.series.trim())) { launchSingleTop = true }
                        }
                    }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp)) {
                val progress = seek ?: if (dur > 0) pos.toFloat() / dur else 0f
                ThinSlider(
                    progress, onChange = { seek = it },
                    onDone = { seek?.let { if (loaded) PlayerConnection.seekTo((it * dur).toLong()) }; seek = null },
                    bar = if (Bam.style == AppStyle.SOFT) Bam.Coral else Tone.INK.colors.bg,
                )
                Row {
                    Text(formatDuration(seek?.let { (it * dur).toLong() } ?: pos), color = Bam.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    Text(tr("الفصل ${trackIdx + 1} من ${tracks.size}", "Chapter ${trackIdx + 1} of ${tracks.size}"), color = Bam.Muted, style = MaterialTheme.typography.labelMedium)
                    Text(formatDuration(dur), color = Bam.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                }
                if (loaded) st.error?.let { e -> PlayErrorCard(container, LocalStrings.current, e, Modifier.padding(top = 14.dp)) { playFrom(null) } }
                // Transport controls keep the same order in Arabic and English.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        RoundButton(Icons.Rounded.SkipPrevious, tr("الفصل السابق", "Previous chapter"), size = 48.dp) { if (loaded) PlayerConnection.previous() }
                        RoundButton(Icons.Rounded.Replay10, tr("رجوع 10 ثوانٍ", "Back 10 seconds"), size = 48.dp) { if (loaded) PlayerConnection.skip(-10_000) }
                        RoundButton(
                            if (loaded && st.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tr("تشغيل", "Play"), tone = Tone.HOT, size = 76.dp,
                        ) { if (loaded && st.error == null) PlayerConnection.toggle() else playFrom(null) }
                        RoundButton(Icons.Rounded.Forward30, tr("تقديم 30 ثانية", "Forward 30 seconds"), size = 48.dp) { if (loaded) PlayerConnection.skip(30_000) }
                        RoundButton(Icons.Rounded.SkipNext, tr("الفصل التالي", "Next chapter"), size = 48.dp) { if (loaded) PlayerConnection.next() }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        PillChip(Icons.Rounded.Speed, "${if (loaded) st.speed else b.playbackSpeed}x", Tone.LIGHT) { speedMenu = true }
                        DropdownMenu(speedMenu, { speedMenu = false }) {
                            SPEEDS.forEach { s ->
                                DropdownMenuItem(text = { Text("${s}x") }, onClick = {
                                    speedMenu = false
                                    if (loaded) PlayerConnection.setSpeed(s)
                                    container.appScope.launch { container.audio.saveSpeed(b.id, s) }
                                })
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        val rem = st.sleepRemainingMs
                        PillChip(
                            Icons.Rounded.Bedtime, if (rem > 0) tr("المتبقي ", "Left ") + formatDuration(rem) else tr("مؤقت النوم", "Sleep timer"),
                            if (rem > 0) Tone.SELECTED else Tone.LIGHT,
                        ) { sleepMenu = true }
                        DropdownMenu(sleepMenu, { sleepMenu = false }) {
                            SLEEP.forEach { (m, ar, en) ->
                                DropdownMenuItem(text = { Text(tr(ar, en)) }, onClick = { sleepMenu = false; PlayerConnection.setSleep(m) })
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { PillChip(Icons.Rounded.BookmarkAdd, tr("أضف علامة", "Bookmark"), Tone.LIGHT) { newMark = trackIdx to pos } }
                Box(Modifier.weight(1f)) {
                    val on = skipSilence || b.boostDb > 0
                    PillChip(Icons.Rounded.GraphicEq, tr("الصوت", "Sound"), if (on) Tone.SELECTED else Tone.LIGHT) { sound = true }
                }
            }
        }
        linked?.let { e ->
            item {
                Box(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 14.dp)) {
                    PillChip(Icons.AutoMirrored.Rounded.MenuBook, if (opening) tr("جارٍ فتح الكتاب…", "Opening the book…") else tr("متابعة القراءة من هنا", "Read on from here"), Tone.LIGHT) {
                        if (opening) return@PillChip
                        opening = true
                        scope.launch {
                            runCatching { container.books.linkTo(e, tracks).let { l -> l.toText(trackIdx, pos).let { (part, share) -> container.books.saveSpoken(e.id, part, l.size, share) } } }
                            if (loaded && st.isPlaying) PlayerConnection.toggle()
                            opening = false
                            nav.navigate(Routes.reader(e.id)) { popUpTo(Routes.PLAYER) { inclusive = true } }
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
        if (marks.isNotEmpty()) item { Text(tr("العلامات", "Bookmarks"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)) }
        val places = marks.map { it to container.audio.placeOf(it, tracks) }.sortedWith(compareBy({ it.second?.first ?: Int.MAX_VALUE }, { it.second?.second ?: 0L }))
        items(places, key = { "m${it.first.id}" }) { (m, place) ->
            AudioMarkRow(m, m.timeIn(place), onPlay = { place?.let { (t, ms) -> playFrom(t, ms) } }, onEdit = { editMark = m })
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
    val around = PaddingValues(top = 10.dp, bottom = 40.dp)
    if (wide) Row(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = sideRoom(1000.dp))) {
        BoxWithConstraints(Modifier.weight(0.8f).fillMaxHeight().padding(16.dp), contentAlignment = Alignment.Center) { dial(minOf(maxWidth, maxHeight, 360.dp)) }
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = around, content = list)
    } else LazyColumn(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = sideRoom()), contentPadding = around, content = list)
}

@Composable
private fun PillChip(icon: ImageVector, text: String, tone: Tone, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().soft(tone, RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = tone.colors.fg, modifier = Modifier.size(18.dp))
        Text("  $text", color = tone.colors.fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}
