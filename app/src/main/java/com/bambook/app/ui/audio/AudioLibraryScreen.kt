package com.bambook.app.ui.audio

import com.bambook.app.ui.components.sideRoom
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.bambook.app.formats.ComicExtractor
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.CoverFan
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.ScreenHeader
import com.bambook.app.ui.components.SectionTitle
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.bleed
import com.bambook.app.ui.components.formatHours
import com.bambook.app.ui.components.soft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import com.bambook.app.data.AudioRoot
import com.bambook.app.playback.PlayError
import com.bambook.app.ui.i18n.LocalStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.library.BulkEditDialog
import com.bambook.app.ui.library.SeriesDialog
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import android.net.Uri
import com.bambook.app.AppContainer
import com.bambook.app.data.AudioBook
import com.bambook.app.data.Authors
import com.bambook.app.data.SharedField
import com.bambook.app.data.mostUsed
import com.bambook.app.data.shared
import com.bambook.app.data.SafTree
import com.bambook.app.playback.PlayerConnection
import com.bambook.app.playback.PlayerState
import com.bambook.app.ui.Routes
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.EmptyState
import com.bambook.app.ui.components.GlassCard
import com.bambook.app.ui.components.ProgressLine
import com.bambook.app.ui.components.Waveform
import com.bambook.app.ui.theme.Bam
import com.bambook.app.ui.i18n.tr
import kotlinx.coroutines.launch

internal val AudioBook.finished get() = progress >= 0.98f
internal val AudioBook.started get() = progress > 0.005f && !finished

/** Books inside a series: by number, then natural title order. */
internal val audioSeriesOrder = Comparator<AudioBook> { a, b ->
    val ia = a.seriesIndex ?: Float.MAX_VALUE
    val ib = b.seriesIndex ?: Float.MAX_VALUE
    if (ia != ib) ia.compareTo(ib) else ComicExtractor.naturalCompare(a.title, b.title)
}

/** The book to carry on with: the last one left half-way, else the first one not heard yet, else the first. */
internal fun List<AudioBook>.resumeTarget(): AudioBook? =
    filter { it.started }.maxByOrNull { it.lastPlayedAt } ?: firstOrNull { !it.finished } ?: firstOrNull()

/** Books of one author: each series together and in order, then the rest by title. */
private val authorOrder = compareBy<AudioBook>({ it.series.isBlank() }, { it.series.trim().lowercase() }).then(audioSeriesOrder)

@Composable
fun AudioLibraryScreen(container: AppContainer, nav: NavController) {
    val s = LocalStrings.current
    val books by remember { container.audio.observeBooks() }.collectAsStateWithLifecycle(emptyList())
    val roots by remember { container.audio.observeRoots() }.collectAsStateWithLifecycle(emptyList())
    val scanning by container.audio.scanning.collectAsStateWithLifecycle()
    val player by PlayerConnection.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var filter by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var bulkEdit by remember { mutableStateOf(false) }
    var seriesDialog by remember { mutableStateOf(false) }
    val selecting = selected.isNotEmpty()
    var openAuthor by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(selecting) { selected = emptySet() }
    BackHandler(!selecting && openAuthor != null) { openAuthor = null }
    val authors = remember(books) { Authors.group(books) { it.author } }
    val author = authors.firstOrNull { it.key == openAuthor }
    // Editing the name can empty the open author; go back to the list then.
    LaunchedEffect(books, openAuthor) { if (books.isNotEmpty() && openAuthor != null && author == null) openAuthor = null }
    val unknown = s.t("مؤلف غير معروف", "Unknown author")

    var lostAccess by remember { mutableStateOf(false) }
    LaunchedEffect(books, roots) { lostAccess = withContext(Dispatchers.IO) { container.audio.lostAccess(books) } }
    var removing by remember { mutableStateOf<Pair<AudioRoot, Int>?>(null) }

    var picked by remember { mutableStateOf<Uri?>(null) }
    var kindFor by remember { mutableStateOf<Uri?>(null) }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            // Picking a folder again because its access was lost is only a repair: nothing to ask.
            if (lostAccess && roots.any { it.treeUri == uri.toString() }) container.appScope.launch { container.audio.addRoot(uri) } else picked = uri
        }
    }
    val scope = rememberCoroutineScope()
    val groups = remember(books) {
        books.filter { it.series.isNotBlank() }.groupBy { it.series.trim() }
            .map { (name, list) -> name to list.sortedWith(audioSeriesOrder) }
            .sortedByDescending { (_, list) -> list.maxOf { it.lastPlayedAt } }
    }
    val shownGroups = if (openAuthor == null && (filter.isEmpty() || filter == "series")) groups else emptyList()
    val shownAuthors = if (openAuthor == null && filter == "author") authors else emptyList()
    val singles = if (openAuthor != null) author?.books.orEmpty().sortedWith(authorOrder) else when (filter) {
        "" -> books.filter { it.series.isBlank() }
        "reading" -> books.filter { it.started }
        "done" -> books.filter { it.finished }
        else -> emptyList()
    }

    fun toggleSelected(b: AudioBook) { selected = if (b.id in selected) selected - b.id else selected + b.id }
    fun playOrPause(b: AudioBook) {
        if (player.bookId == b.id && player.error == null) PlayerConnection.toggle()
        else container.appScope.launch { PlayerConnection.play(context, b, container.audio.getTracks(b.id), if (b.finished) 0 else null) }
    }

    val side = sideRoom()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp + side, end = 20.dp + side, top = if (selecting) 80.dp else 12.dp, bottom = 260.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (openAuthor != null) item(key = "author") {
                Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, s.t("رجوع", "Back")) { openAuthor = null }
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(author?.name.orEmpty().ifEmpty { unknown }, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(s.t("مؤلف", "Author") + " • " + s.books(singles.size), color = Bam.Muted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else item(key = "head") {
                Column {
                    ScreenHeader(
                        s.t("الكتب الصوتية", "Audiobooks"),
                        s.books(books.size) + if (groups.isNotEmpty()) " • " + s.t("السلاسل: ${groups.size}", "Series: ${groups.size}") else "",
                    ) {
                        RoundButton(Icons.Rounded.Refresh, s.t("تحديث", "Refresh")) { container.appScope.launch { container.audio.rescanAll() } }
                        RoundButton(Icons.Rounded.CreateNewFolder, s.t("اختيار مجلد", "Pick folder")) { pickFolder.launch(null) }
                    }
                    if (scanning) {
                        Text(s.t("جارٍ البحث عن الكتب الصوتية…", "Looking for audiobooks…"), style = MaterialTheme.typography.bodySmall, color = Bam.Muted, modifier = Modifier.padding(top = 10.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp), color = Bam.Coral, trackColor = Bam.Stroke)
                    }
                    if (lostAccess) PlayErrorCard(container, s, PlayError.ACCESS, Modifier.padding(top = 14.dp))
                    if (books.isNotEmpty()) {
                        val chips = listOf(
                            Triple("", s.t("الكل", "All"), books.size),
                            Triple("series", s.t("السلاسل", "Series"), groups.size),
                            Triple("author", s.t("المؤلفون", "Authors"), authors.count { it.name.isNotEmpty() }),
                            Triple("reading", s.t("قيد الاستماع", "Listening"), books.count { it.started }),
                            Triple("done", s.t("المكتملة", "Finished"), books.count { it.finished }),
                        )
                        LazyRow(
                            Modifier.bleed(20.dp).padding(top = 8.dp), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(chips) { (key, label, n) -> Chip(label, filter == key, count = n) { filter = key } }
                        }
                    }
                    if (roots.isNotEmpty()) {
                        LazyRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                Row(
                                    Modifier.clip(RoundedCornerShape(50)).background(Bam.CreamDeep).clickable { nav.navigate(Routes.ENRICH) }.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.ImageSearch, null, tint = Bam.Coral, modifier = Modifier.size(16.dp))
                                    Text(" " + s.t("أغلفة وبيانات", "Covers, details"), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            items(roots) { r ->
                                val folder = SafTree.rootUri(Uri.parse(r.treeUri))
                                val kind = remember(books, r) { container.audio.kindOf(folder) }
                                Row(
                                    Modifier.clip(RoundedCornerShape(50)).background(Bam.CreamDeep).clickable { kindFor = folder }.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Folder, null, tint = Bam.Muted, modifier = Modifier.size(16.dp))
                                    Text(" " + SafTree.displayName(context, Uri.parse(r.treeUri)) + (kind?.let { " • " + it.label(s) } ?: ""), style = MaterialTheme.typography.labelMedium)
                                    Box(Modifier.size(44.dp).clip(CircleShape).clickable { scope.launch { removing = r to container.audio.booksOf(r).size } }, contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Close, s.t("إزالة", "Remove"), modifier = Modifier.size(14.dp), tint = Bam.Muted)
                                    }
                                }
                            }
                        }
                    }
                    if (!selecting && books.isNotEmpty() && groups.isEmpty()) {
                        Text(
                            s.t("اضغط على اسم المجلد لتحديد ما إذا كان رواية واحدة أم أكثر، واضغط مطولًا على كتاب لإضافته إلى سلسلة.", "Tap the folder's name to say if it is one novel or more. Long-press a book to make a series."),
                            color = Bam.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
            if (books.isEmpty() && !scanning) {
                item {
                    EmptyState(Icons.Rounded.Headphones, s.t("لا توجد كتب صوتية بعد", "No audiobooks yet"), s.t("اضغط على زر المجلد في الأعلى واختر مجلد الكتب الصوتية على هاتفك. سنسألك إن كان رواية واحدة أم أكثر، ويمكنك تغيير غلاف كل كتاب وبياناته.", "Tap the folder button above and choose your audiobooks folder. We ask whether it is one novel or more, and you can change each book's cover and details."))
                }
            } else if (shownGroups.isEmpty() && shownAuthors.isEmpty() && singles.isEmpty() && !scanning) {
                item {
                    if (filter == "series") EmptyState(Icons.AutoMirrored.Rounded.LibraryBooks, s.t("لا توجد سلاسل بعد", "No series yet"), s.t("ارجع إلى الكل، وحدد الكتب بالضغط المطول، ثم اختر \"إضافة إلى سلسلة\".", "Go to All, long-press the books, then choose \"Add to series\"."))
                    else EmptyState(Icons.Rounded.Headphones, s.t("لا توجد كتب هنا", "Nothing here yet"), s.t("جرّب تصفية أخرى", "Try another filter"))
                }
            }
            if (shownGroups.isNotEmpty()) {
                if (filter.isEmpty()) item(key = "t1") { SectionTitle(s.t("السلاسل", "Series")) }
                items(shownGroups, key = { "s:" + it.first }) { (name, list) ->
                    val target = list.firstOrNull { it.id == player.bookId } ?: list.resumeTarget()
                    AudioSeriesCard(
                        name, list, s, playing = player.isPlaying && target?.id == player.bookId,
                        onOpen = { nav.navigate(Routes.audioSeries(name)) }, onPlay = { target?.let { playOrPause(it) } },
                    )
                }
                if (filter.isEmpty() && singles.isNotEmpty()) item(key = "t2") { SectionTitle(s.t("كتب منفردة", "Single books"), Modifier.padding(top = 8.dp)) }
            }
            items(shownAuthors, key = { "a:" + it.key }) { g ->
                AudioAuthorCard(g.name.ifEmpty { unknown }, g.books, s) { openAuthor = g.key }
            }
            items(singles, key = { it.id }) { b ->
                AudioBookCard(
                    b, player, s, selected = b.id in selected, selecting = selecting,
                    onOpen = { if (selecting) toggleSelected(b) else nav.navigate(Routes.player(b.id)) },
                    onLongClick = { toggleSelected(b) },
                    onPlay = { if (selecting) toggleSelected(b) else playOrPause(b) },
                )
            }
        }

        // ---- selection action bar
        AnimatedVisibility(
            selecting, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                Modifier.statusBarsPadding().padding(12.dp).fillMaxWidth().soft(Tone.DEEP, RoundedCornerShape(50), 12.dp).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RoundButton(Icons.Rounded.Close, s.t("إلغاء", "Cancel"), tone = Tone.NIGHT) { selected = emptySet() }
                Text("${selected.size}", color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, modifier = Modifier.weight(1f))
                RoundButton(Icons.Rounded.Edit, s.t("تعديل", "Edit"), tone = Tone.NIGHT) {
                    if (selected.size > 1) bulkEdit = true
                    else selected.firstOrNull()?.let { id -> selected = emptySet(); nav.navigate(Routes.audioEdit(id)) }
                }
                if (selected.size == 1) {
                    RoundButton(Icons.Rounded.Folder, s.t("نوع المجلد", "Folder type"), tone = Tone.NIGHT) {
                        val b = books.firstOrNull { it.id == selected.first() }
                        selected = emptySet()
                        if (b != null) scope.launch { kindFor = container.audio.folderOf(b) }
                    }
                }
                RoundButton(Icons.Rounded.SelectAll, s.t("تحديد الكل", "Select all"), tone = Tone.NIGHT) { selected = singles.map { it.id }.toSet() }
                Chip(s.t("إضافة إلى سلسلة", "Add to series"), false, tone = Tone.CORAL) { seriesDialog = true }
            }
        }
    }

    picked?.let { uri ->
        FolderKindDialog(container, s, SafTree.rootUri(uri), onDismiss = { picked = null }) { kind ->
            picked = null
            container.appScope.launch { PlayerConnection.release(container.audio.addRoot(uri, kind)) }
        }
    }
    kindFor?.let { folder ->
        FolderKindDialog(container, s, folder, onDismiss = { kindFor = null }) { kind ->
            kindFor = null
            container.appScope.launch { PlayerConnection.release(container.audio.setFolderKind(folder, kind)) }
        }
    }

    removing?.let { (root, n) ->
        AlertDialog(
            onDismissRequest = { removing = null }, containerColor = Bam.Paper,
            title = { Text(s.t("إزالة هذا المجلد؟", "Remove this folder?")) },
            text = {
                Text(s.t("ستُزال كتبه (${s.books(n)}) من التطبيق مع موضع توقفك فيها. لن تُحذف الملفات من الهاتف.", "Its books (${s.books(n)}) and your positions in them leave the app. The files stay on the phone."))
            },
            confirmButton = { TextButton({ removing = null; container.appScope.launch { container.audio.removeRoot(root) } }) { Text(s.t("إزالة", "Remove"), color = Bam.Coral) } },
            dismissButton = { TextButton({ removing = null }) { Text(s.t("إلغاء", "Cancel")) } },
        )
    }

    if (bulkEdit) {
        val chosen = books.filter { it.id in selected }
        BulkEditDialog(
            s, chosen.size, SharedField.entries.associateWith { f -> chosen.map { it.shared(f) } },
            authors = books.map { it.author }.mostUsed(), onDismiss = { bulkEdit = false },
        ) { values ->
            val ids = selected
            container.appScope.launch { container.audio.setShared(ids, values) }
            bulkEdit = false; selected = emptySet()
        }
    }

    if (seriesDialog) {
        SeriesDialog(
            s, existing = groups.map { it.first }, initial = books.firstOrNull { it.id in selected && it.series.isNotBlank() }?.series.orEmpty(),
            onDismiss = { seriesDialog = false },
            onConfirm = { name, auto ->
                val ids = selected
                container.appScope.launch { container.audio.setSeries(ids, name, auto) }
                seriesDialog = false; selected = emptySet()
            },
        )
    }
}

@Composable
private fun AudioAuthorCard(name: String, list: List<AudioBook>, s: Strings, onOpen: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), radius = 26.dp, onClick = onOpen) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            CoverFan(list.take(3).map { it.coverPath to it.title }, 1f, Modifier.size(84.dp))
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(s.books(list.size) + " • " + formatHours(list.sumOf { it.totalDurationMs }, s), style = MaterialTheme.typography.bodySmall, color = Bam.Muted, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

@Composable
private fun AudioSeriesCard(name: String, list: List<AudioBook>, s: Strings, playing: Boolean, onOpen: () -> Unit, onPlay: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), radius = 26.dp, onClick = onOpen) {
        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            CoverFan(list.take(3).map { it.coverPath to it.title }, 1f, Modifier.padding(top = 6.dp).size(106.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(s.books(list.size) + " • " + formatHours(list.sumOf { it.totalDurationMs }, s), style = MaterialTheme.typography.bodySmall, color = Bam.Muted, maxLines = 1)
                val done = list.count { it.finished }
                Text(s.t("استمعت إلى $done من ${list.size}", "Heard $done of ${list.size}"), style = MaterialTheme.typography.bodySmall, color = Bam.Muted)
                ProgressLine(seriesProgress(list), Modifier.fillMaxWidth().padding(top = 6.dp))
            }
            RoundButton(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, s.t("تشغيل", "Play"), tone = Tone.HOT, onClick = onPlay)
        }
    }
}

/** Share of the whole series already heard, weighted by length. */
internal fun seriesProgress(list: List<AudioBook>): Float {
    val total = list.sumOf { it.totalDurationMs }
    if (total <= 0) return if (list.isEmpty()) 0f else list.map { it.progress }.average().toFloat()
    return (list.sumOf { it.totalDurationMs * it.progress.toDouble() } / total).toFloat()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AudioBookCard(
    b: AudioBook, player: PlayerState, s: Strings, selected: Boolean, selecting: Boolean,
    onOpen: () -> Unit, onLongClick: () -> Unit, onPlay: () -> Unit,
) {
    val active = player.bookId == b.id
    val shape = RoundedCornerShape(26.dp)
    Row(
        Modifier.fillMaxWidth().soft(if (active) Tone.DEEP else Tone.CARD, shape)
            .then(if (selected) Modifier.border(2.dp, Bam.Coral, shape) else Modifier)
            .combinedClickable(onClick = onOpen, onLongClick = onLongClick).padding(11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(b.coverPath, b.title, Modifier.size(70.dp), radius = 16.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            val sub = if (active) Bam.OnDark.copy(alpha = 0.7f) else Bam.Muted
            Text(b.title, style = MaterialTheme.typography.titleMedium, color = if (active) Color.White else Bam.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val who = listOf(b.author, b.narrator.takeIf { it.isNotBlank() }?.let { s.t("بصوت $it", "Read by $it") }).filterNot { it.isNullOrBlank() }.joinToString(" • ")
            if (who.isNotBlank()) Text(who, style = MaterialTheme.typography.bodySmall, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(formatHours(b.totalDurationMs, s), style = MaterialTheme.typography.labelSmall, color = sub, modifier = Modifier.padding(top = 2.dp))
            if (active) Waveform(if (player.durationMs > 0) player.positionMs.toFloat() / player.durationMs else 0f, Modifier.fillMaxWidth().padding(top = 6.dp).height(18.dp))
            else if (b.progress > 0.005f) ProgressLine(b.progress, Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        if (selecting) {
            Icon(
                if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
                tint = if (selected) Bam.Coral else Bam.Muted, modifier = Modifier.padding(8.dp).size(26.dp),
            )
        } else {
            RoundButton(
                if (active && player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, s.t("تشغيل", "Play"),
                tone = if (active) Tone.NIGHT else Tone.LIGHT, onClick = onPlay,
            )
        }
    }
}

/** Compact player shown above the bottom bar. */
@Composable
fun MiniPlayer(state: PlayerState, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth().soft(Tone.DEEP, shape, 10.dp)
            .clickable(onClick = onOpen).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(state.artworkPath, state.bookTitle, Modifier.size(44.dp), radius = 12.dp)
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(state.bookTitle, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(state.title, color = Bam.OnDark.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Waveform(if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f, Modifier.size(width = 60.dp, height = 22.dp), bars = 14)
        RoundButton(
            if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tr("تشغيل", "Play"),
            Modifier.padding(start = 8.dp), tone = Tone.NIGHT,
        ) { PlayerConnection.toggle() }
    }
}
