package com.bambook.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.bambook.app.AppContainer
import com.bambook.app.data.EnrichItem
import com.bambook.app.data.EnrichScope
import com.bambook.app.data.EnrichSession
import com.bambook.app.data.ItemState
import com.bambook.app.data.MetaField
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.EmptyState
import com.bambook.app.ui.components.GlassCard
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.ProgressLine
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.SectionTitle
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.launch

private fun MetaField.label(s: Strings) = when (this) {
    MetaField.AUTHOR -> s.t("المؤلف", "Author")
    MetaField.DESCRIPTION -> s.t("الوصف", "Description")
    MetaField.GENRE -> s.t("التصنيف", "Genre")
    MetaField.YEAR -> s.t("السنة", "Year")
    MetaField.SERIES -> s.t("السلسلة", "Series")
}

/** Find missing covers and details for the whole library, review the suggestions, then save the ticked ones. */
@Composable
fun EnrichScreen(container: AppContainer, onBack: () -> Unit) {
    val s = LocalStrings.current
    val session = container.enrich
    val st by session.state.collectAsStateWithLifecycle()
    var which by remember { mutableStateOf(EnrichScope.NO_COVER) }
    var counts by remember { mutableStateOf<Map<EnrichScope, Int>>(emptyMap()) }
    var manual by remember { mutableStateOf<EnrichItem?>(null) }
    LaunchedEffect(st.items.isEmpty()) { counts = EnrichScope.entries.associateWith { session.count(it) } }

    manual?.let { item ->
        CoverSearchScreen(item.title, item.author, item.audio, onDismiss = { manual = null }, startWeb = item.state == ItemState.NONE) { pic ->
            container.appScope.launch {
                if (item.audio) container.audio.getBook(item.id)?.let { container.audio.setCover(it, pic) } else container.books.get(item.id)?.let { container.books.setCover(it, pic) }
                // Its details, if any were found, can still be saved.
                session.edit(item.key) { if (it.fills.isEmpty()) it.copy(state = ItemState.SAVED) else it.copy(useCover = false, coverPath = pic.path) }
            }
        }
        return
    }

    val found = st.items.filter { it.state == ItemState.FOUND }
    val none = st.items.filter { it.state == ItemState.NONE }
    val chosen = found.count { it.chosen }
    Column(Modifier.fillMaxSize().background(Bam.Page).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, s.t("رجوع", "Back"), onClick = onBack)
            Text(s.t("أغلفة وبيانات عبر الإنترنت", "Covers and details online"), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            if (st.items.isEmpty()) Box(Modifier.size(42.dp))
            else if (st.running) RoundButton(Icons.Rounded.Stop, s.t("إيقاف", "Stop")) { session.stop() }
            else RoundButton(Icons.Rounded.Refresh, s.t("بحث جديد", "New search")) { session.reset() }
        }
        if (st.items.isEmpty()) {
            Intro(s, which, counts, onWhich = { which = it }) { session.start(which) }
            return@Column
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
            ProgressLine(st.done.toFloat() / st.items.size, Modifier.fillMaxWidth())
            Text(
                s.t("اكتمل البحث عن ${st.done} من ${st.items.size}", "Checked ${st.done} of ${st.items.size}") + (if (st.saved > 0) s.t(" • حُفظ ${st.saved}", " • saved ${st.saved}") else ""),
                color = Bam.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp),
            )
            if (st.offline) Text(s.t("انقطع الاتصال، اضغط على التحديث وحاول مرة أخرى", "The connection dropped, refresh to try again"), color = Bam.Coral, style = MaterialTheme.typography.bodySmall)
        }
        LazyColumn(
            Modifier.weight(1f), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (found.isEmpty() && !st.running) item {
                if (st.saved > 0) EmptyState(Icons.Rounded.Check, s.t("اكتمل الحفظ", "All done"), s.t("حُفظت الأغلفة والبيانات", "Covers and details are saved"))
                else EmptyState(Icons.Rounded.ImageSearch, s.t("لم نجد نتائج", "Nothing found"), s.t("جرّب البحث عن كل كتاب على حدة في صور Google", "Try each book on its own in Google Images"))
            }
            items(found, key = { it.key }) { SuggestionCard(it, s, session) { manual = it } }
            if (none.isNotEmpty()) {
                item(key = "none") { SectionTitle(s.t("كتب بلا نتائج", "Nothing found for")) }
                items(none, key = { it.key }) { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Cover(item.coverPath, item.title, Modifier.size(44.dp, if (item.audio) 44.dp else 62.dp), radius = 10.dp)
                        Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                        RoundButton(Icons.Rounded.Search, s.t("البحث يدويًا", "Search yourself")) { manual = item }
                    }
                }
            }
        }
        if (found.isNotEmpty()) {
            PillButton(
                if (st.saving) s.t("جارٍ الحفظ…", "Saving…") else s.t("حفظ المحدد ($chosen)", "Save selected ($chosen)"), Icons.Rounded.Check,
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), dark = chosen > 0 && !st.saving,
            ) { if (chosen > 0) session.save() }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Intro(s: Strings, which: EnrichScope, counts: Map<EnrichScope, Int>, onWhich: (EnrichScope) -> Unit, onStart: () -> Unit) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text(s.t("سنبحث عن الغلاف والمؤلف والوصف والتصنيف والسنة، وستراجع النتائج قبل الحفظ.", "Looks for the cover, author, description, genre and year. You review before saving."), style = MaterialTheme.typography.bodyLarge)
        Text(
            s.t("تُضاف البيانات إلى الخانات الفارغة فقط، ولن تتغير السلاسل التي أنشأتها.", "Details only go into empty fields. A series you made never changes."),
            color = Bam.Muted, style = MaterialTheme.typography.bodyMedium,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Chip(s.t("بلا غلاف", "No cover"), which == EnrichScope.NO_COVER, count = counts[EnrichScope.NO_COVER]) { onWhich(EnrichScope.NO_COVER) }
            Chip(s.t("بلا مؤلف", "No author"), which == EnrichScope.NO_AUTHOR, count = counts[EnrichScope.NO_AUTHOR]) { onWhich(EnrichScope.NO_AUTHOR) }
            Chip(s.t("كل الكتب", "All books"), which == EnrichScope.ALL, count = counts[EnrichScope.ALL]) { onWhich(EnrichScope.ALL) }
        }
        val n = counts[which] ?: 0
        if (n > 0) {
            PillButton(s.t("ابدأ البحث", "Start"), Icons.Rounded.Search, Modifier.fillMaxWidth(), dark = true, onClick = onStart)
            Text(
                s.t("يستغرق كل كتاب نحو 4 ثوانٍ. يمكنك مغادرة هذه الشاشة، وسيستمر البحث ما دام التطبيق مفتوحًا.", "About 4 seconds per book. You can leave this screen; the search goes on while the app is open."),
                color = Bam.Muted, style = MaterialTheme.typography.bodySmall,
            )
        } else if (counts.isNotEmpty()) Text(s.t("لا توجد كتب مطابقة لهذا الاختيار", "No such books, all good"), color = Bam.Muted, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestionCard(item: EnrichItem, s: Strings, session: EnrichSession, onManual: () -> Unit) {
    val hit = item.hit ?: return
    GlassCard(Modifier.fillMaxWidth(), radius = 26.dp) {
        Column(Modifier.padding(14.dp)) {
            Row {
                val shape = RoundedCornerShape(14.dp)
                val size = Modifier.width(84.dp).height(if (item.audio) 84.dp else 122.dp)
                if (hit.thumb.isNotEmpty()) AsyncImage(hit.thumb, hit.title, contentScale = ContentScale.Crop, modifier = size.clip(shape).background(Bam.CreamDeep))
                else Cover(item.coverPath, item.title, size, radius = 14.dp)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (item.sure) s.t("مطابق", "Match") else s.t("غير مؤكد، يُرجى المراجعة", "Not sure, check it"),
                        color = if (item.sure) Bam.Muted else Bam.Coral, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(vertical = 3.dp),
                    )
                    Text(
                        listOf(hit.title, hit.author, hit.year).filter { it.isNotBlank() }.joinToString(" • "),
                        color = Bam.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    )
                    if (item.fills.isNotEmpty()) {
                        Text(
                            s.t("سيُضاف: ", "Adds: ") + item.fills.joinToString(s.t("، ", ", ")) { if (it == MetaField.SERIES) it.label(s) + " (" + hit.series + ")" else it.label(s) },
                            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    if (item.keepsSeries.isNotBlank()) Text(s.t("سلسلتك دون تغيير: ", "Your series stays: ") + item.keepsSeries, color = Bam.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hit.full.isNotEmpty()) {
                    Chip(s.t("الغلاف", "Cover"), item.useCover, icon = if (item.useCover) Icons.Rounded.Check else null) { session.edit(item.key) { it.copy(useCover = !it.useCover) } }
                }
                if (item.fills.isNotEmpty()) {
                    Chip(s.t("البيانات", "Details"), item.useMeta, icon = if (item.useMeta) Icons.Rounded.Check else null) { session.edit(item.key) { it.copy(useMeta = !it.useMeta) } }
                }
                Chip(s.t("غلاف آخر", "Other cover"), false, icon = Icons.Rounded.Search, onClick = onManual)
            }
        }
    }
}
