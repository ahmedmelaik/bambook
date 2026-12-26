package com.bambook.app.ui.library

import com.bambook.app.ui.components.isLow
import com.bambook.app.ui.components.sideRoom
import com.bambook.app.ui.components.Chip
import com.bambook.app.data.Shelves
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Add
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import com.bambook.app.formats.BookFormat
import com.bambook.app.ui.Routes
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.rememberCoverColor
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.shareBook
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** A book's own page: its cover on its colour, how far you are, its marks, and the button to go on reading. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookScreen(container: AppContainer, nav: NavController, id: Long) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val book by remember(id) { container.books.observe(id) }.collectAsStateWithLifecycle(null)
    val b = book ?: return
    val marks by remember(id) { container.books.observeBookmarks(id) }.collectAsStateWithLifecycle(emptyList())
    val highs by remember(id) { container.books.observeHighlights(id) }.collectAsStateWithLifecycle(emptyList())
    val audio by remember(b.audioId) { if (b.audioId > 0) container.audio.observeBook(b.audioId) else flowOf(null) }.collectAsStateWithLifecycle(null)
    val color = rememberCoverColor(b.coverPath, b.title)
    var more by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val read = b.progress > 0.001f

    Box(Modifier.fillMaxSize().background(Bam.Page)) {
        // The cover's colour fades into the page.
        Box(Modifier.fillMaxWidth().height(if (isLow()) 190.dp else 470.dp).background(Brush.verticalGradient(listOf(color, color.copy(alpha = 0.55f), Color.Transparent))))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = sideRoom()).padding(bottom = 120.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, s.t("رجوع", "Back")) { nav.popBackStack() }
                Box(Modifier.weight(1f))
                RoundButton(Icons.Rounded.Share, s.t("مشاركة", "Share")) {
                    scope.launch { shareBook(context, b, s.t("مشاركة الكتاب", "Share the book"), s.t("تعذّرت المشاركة.", "Could not share.")) }
                }
                Box(Modifier.size(10.dp))
                RoundButton(Icons.Rounded.Edit, s.t("تعديل البيانات", "Edit details")) { nav.navigate(Routes.bookEdit(b.id)) }
            }
            val low = isLow()
            val cover: @Composable () -> Unit = {
                Cover(
                    b.coverPath, b.title, author = b.author,
                    modifier = Modifier.padding(top = 8.dp).size(if (low) 104.dp else 160.dp, if (low) 153.dp else 236.dp).shadow(22.dp, RoundedCornerShape(16.dp), spotColor = Color.Black),
                    radius = 16.dp,
                )
            }
            val names: @Composable () -> Unit = {
                Text(
                    b.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp),
                )
                val kind = runCatching { BookFormat.valueOf(b.format).label }.getOrDefault(b.format)
                Text(
                    listOf(b.author, kind, b.year).filter { it.isNotBlank() }.joinToString(" · "),
                    color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                if (b.series.isNotBlank()) Text(
                    s.t("من سلسلة «${b.series}»", "From the series “${b.series}”") + (b.seriesIndex?.let { " · ${fmt(it)}" } ?: ""),
                    color = if (Bam.palette.dark) Bam.Ink else color.copy(alpha = 1f), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp),
                )
            }
            // A low window: the names stand next to the cover, above the button.
            if (low) Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                cover()
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { names() }
            } else {
                cover()
                names()
            }

            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Fact("${(b.progress * 100).toInt()}٪".let { if (s.isAr) it else "${(b.progress * 100).toInt()}%" }, s.t("قرأت", "Read"), color, Modifier.weight(1f))
                Fact(if (b.lastOpenedAt > 0) ago(s, b.lastOpenedAt) else "—", s.t("آخر قراءة", "Last read"), color, Modifier.weight(1f))
                Fact(if (b.finishedAt > 0) ago(s, b.finishedAt) else ago(s, b.addedAt), if (b.finishedAt > 0) s.t("أنهيته", "Finished") else s.t("أضفته", "Added"), color, Modifier.weight(1f))
            }
            Box(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp).height(8.dp).clip(CircleShape).background(Bam.Stroke)) {
                Box(Modifier.fillMaxWidth(b.progress.coerceIn(0f, 1f)).height(8.dp).clip(CircleShape).background(color))
            }

            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Count(Icons.Rounded.Bookmark, "${marks.size}", s.t("علامات", "Bookmarks"), color, Modifier.weight(1f)) { nav.navigate(Routes.reader(b.id)) }
                Count(Icons.Rounded.EditNote, "${highs.count { it.note.isNotBlank() }}", s.t("ملاحظات", "Notes"), color, Modifier.weight(1f)) { nav.navigate(Routes.reader(b.id)) }
                Count(Icons.Rounded.FormatQuote, "${highs.size}", s.t("تظليلات", "Highlights"), color, Modifier.weight(1f)) { nav.navigate(Routes.QUOTES) }
            }

            // The shelves this book stands on, and the way to put it on another.
            LaunchedEffect(Unit) { Shelves.load(context) }
            val shelves by Shelves.all.collectAsStateWithLifecycle()
            var shelving by remember { mutableStateOf(false) }
            FlowRow(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                shelves.filter { b.fileName in it.books }.forEach { Chip(it.name, false, icon = Icons.Rounded.CollectionsBookmark) { shelving = true } }
                Chip(s.t("إضافة إلى رف", "Add to a shelf"), false, icon = Icons.Rounded.Add) { shelving = true }
            }
            if (shelving) ShelfDialog(setOf(b.fileName), onDismiss = { shelving = false })

            if (b.description.isNotBlank()) Text(
                b.description, style = MaterialTheme.typography.bodyMedium, color = Bam.Ink.copy(alpha = 0.85f),
                maxLines = if (more) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 18.dp).clickable { more = !more },
            )
            audio?.let { a ->
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp).soft(Tone.CARD, RoundedCornerShape(20.dp), 4.dp)
                        .clickable { nav.navigate(Routes.player(a.id)) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(a.coverPath, a.title, Modifier.size(46.dp), radius = 12.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(s.t("النسخة الصوتية", "The audiobook"), color = Bam.Muted, style = MaterialTheme.typography.labelMedium)
                        Text(a.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Rounded.Headphones, null, tint = color)
                }
            }
        }

        // The main button stays at the bottom, in the cover's colour.
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = sideRoom()).padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.weight(1f).height(56.dp).shadow(14.dp, CircleShape, spotColor = color).clip(CircleShape).background(color)
                    .clickable { nav.navigate(Routes.reader(b.id)) },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Rounded.MenuBook, null, tint = Color.White)
                Text(
                    if (read) s.t("متابعة القراءة", "Continue reading") else s.t("ابدأ القراءة", "Start reading"),
                    color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 10.dp),
                )
            }
            if (audio != null) RoundButton(Icons.Rounded.Headphones, s.t("استمع", "Listen"), size = 56.dp) { nav.navigate(Routes.player(audio!!.id)) }
        }
    }
}

private fun fmt(f: Float) = if (f % 1f == 0f) f.toInt().toString() else f.toString()

/** "Today", "3 days ago", "2 months ago". */
private fun ago(s: Strings, at: Long): String {
    val days = ((System.currentTimeMillis() - at) / 86_400_000L).toInt()
    return when {
        days <= 0 -> s.t("اليوم", "Today")
        days == 1 -> s.t("أمس", "Yesterday")
        days < 30 -> s.t("منذ $days يومًا".let { if (days in 3..10) "منذ $days أيام" else if (days == 2) "منذ يومين" else it }, "$days days ago")
        days < 365 -> (days / 30).let { m -> s.t(if (m == 1) "منذ شهر" else if (m == 2) "منذ شهرين" else if (m in 3..10) "منذ $m أشهر" else "منذ $m شهرًا", "$m mo ago") }
        else -> (days / 365).let { y -> s.t(if (y == 1) "منذ سنة" else if (y == 2) "منذ سنتين" else "منذ $y سنوات", "$y y ago") }
    }
}

@Composable
private fun Fact(value: String, label: String, color: Color, modifier: Modifier) {
    Column(modifier.soft(Tone.CARD, RoundedCornerShape(20.dp), 4.dp).padding(vertical = 12.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if (Bam.palette.dark) Bam.Ink else color, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Bam.Muted, maxLines = 1)
    }
}

@Composable
private fun Count(icon: androidx.compose.ui.graphics.vector.ImageVector, n: String, label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.soft(Tone.CARD, RoundedCornerShape(18.dp), 4.dp).clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (Bam.palette.dark) Bam.Coral else color, modifier = Modifier.size(22.dp))
        Text("$n $label", style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}
