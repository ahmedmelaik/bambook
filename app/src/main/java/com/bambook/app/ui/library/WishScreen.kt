package com.bambook.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.bambook.app.AppContainer
import com.bambook.app.data.CoverHit
import com.bambook.app.data.CoverSearch
import com.bambook.app.data.Wish
import com.bambook.app.data.Wishes
import com.bambook.app.ui.Routes
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.EmptyState
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.launch

/** Books the reader wants to read and does not have yet. */
@Composable
fun WishScreen(container: AppContainer, nav: NavController) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val all by Wishes.all.collectAsStateWithLifecycle()
    val books by remember { container.books.observeAll() }.collectAsStateWithLifecycle(emptyList())
    val audio by remember { container.audio.observeBooks() }.collectAsStateWithLifecycle(emptyList())
    var adding by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Wish?>(null) }
    LaunchedEffect(Unit) { Wishes.load(context) }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 60.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, s.t("رجوع", "Back")) { nav.popBackStack() }
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(s.t("أريد قراءته", "Want to read"), style = MaterialTheme.typography.headlineMedium)
                    Text(s.books(all.size), color = Bam.Muted, style = MaterialTheme.typography.bodyMedium)
                }
                RoundButton(Icons.Rounded.Add, s.t("إضافة كتاب", "Add a book")) { adding = true }
            }
        }
        if (all.isEmpty()) item {
            EmptyState(
                Icons.Rounded.BookmarkAdd, s.t("القائمة فارغة", "Nothing here yet"),
                s.t("أضف كتبًا تريد قراءتها ولم تحصل عليها بعد. حين تضيف ملفها إلى المكتبة ستظهر علامة ✓ بجانبها.", "Add books you want and don't have yet. Once their file is in your library, they get a ✓."),
            ) { PillButton(s.t("إضافة كتاب", "Add a book"), Icons.Rounded.Add) { adding = true } }
        }
        items(all, key = { it.at }) { w ->
            val book = books.firstOrNull { Wishes.same(w, it.title, it.author) }
            val sound = if (book == null) audio.firstOrNull { Wishes.same(w, it.title, it.author) } else null
            val cover by produceState<String?>(Wishes.picture(context, w).takeIf { it.isFile }?.path, w.at) { value = Wishes.cover(context, w) }
            Row(
                Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(22.dp), 4.dp).clickable { open = w }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(cover, w.title, Modifier.size(58.dp, 84.dp), radius = 10.dp)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(w.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (w.author.isNotBlank()) Text(w.author, color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (w.note.isNotBlank()) Text(w.note, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                    if (book != null || sound != null) Text(
                        if (book != null) s.t("✓ في مكتبتك", "✓ In your library") else s.t("✓ في صوتياتك", "✓ In your audiobooks"),
                        color = Bam.Coral, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp),
                    )
                }
                when {
                    book != null -> RoundButton(Icons.AutoMirrored.Rounded.MenuBook, s.t("اقرأه", "Read it"), size = 44.dp) { nav.navigate(Routes.reader(book.id)) }
                    sound != null -> RoundButton(Icons.Rounded.Headphones, s.t("استمع إليه", "Listen"), size = 44.dp) { nav.navigate(Routes.player(sound.id)) }
                }
            }
        }
    }
    if (adding) AddWishSheet { adding = false }
    open?.let { w -> WishSheet(w) { open = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddWishSheet(onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<CoverHit?>(null) }
    var hits by remember { mutableStateOf<List<CoverHit>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    fun find() {
        if (query.isBlank() || busy) return
        busy = true
        failed = false
        scope.launch {
            hits = runCatching { CoverSearch.search(query, false).take(12) }.getOrElse { failed = true; emptyList() }
            busy = false
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(s.t("إضافة كتاب تريد قراءته", "Add a book you want to read"), style = MaterialTheme.typography.headlineSmall)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    query, { query = it }, Modifier.weight(1f), label = { Text(s.t("ابحث عبر الإنترنت بالعنوان", "Search online by title")) }, singleLine = true, shape = RoundedCornerShape(18.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { find() }),
                )
                RoundButton(Icons.Rounded.Search, s.t("بحث", "Search"), size = 48.dp) { find() }
            }
            when {
                busy -> CircularProgressIndicator(color = Bam.Coral, modifier = Modifier.align(Alignment.CenterHorizontally))
                failed -> Text(s.t("تعذّر الوصول إلى الإنترنت. يمكنك كتابة البيانات بنفسك.", "Could not reach the internet. You can type the details yourself."), color = Bam.Coral, style = MaterialTheme.typography.bodySmall)
                hits?.isEmpty() == true -> Text(s.t("لا نتائج. اكتب البيانات بنفسك.", "No results. Type the details yourself."), color = Bam.Muted, style = MaterialTheme.typography.bodySmall)
            }
            hits.orEmpty().forEach { h ->
                val on = picked == h
                Row(
                    Modifier.fillMaxWidth().soft(if (on) Tone.SELECTED else Tone.CARD, RoundedCornerShape(18.dp), 3.dp).clickable {
                        picked = h
                        title = h.title
                        author = h.author
                    }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(h.thumb.ifBlank { h.full }, h.title, Modifier.size(42.dp, 60.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(h.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(listOf(h.author, h.year).filter { it.isNotBlank() }.joinToString(" • "), color = Bam.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                    if (on) androidx.compose.material3.Icon(Icons.Rounded.Check, null, tint = Bam.Coral)
                }
            }
            BamField(s.t("العنوان", "Title"), title) { title = it }
            BamField(s.t("المؤلف", "Author"), author) { author = it }
            BamField(s.t("ملاحظة (من رشّحه لك مثلًا)", "Note (who suggested it, for example)"), note, singleLine = false) { note = it }
            PillButton(s.t("إضافة إلى القائمة", "Add to the list"), Icons.Rounded.Add, Modifier.fillMaxWidth()) {
                if (title.isBlank()) return@PillButton
                val w = Wish(title.trim(), author.trim(), picked?.let { it.full.ifBlank { it.thumb } }.orEmpty(), note.trim())
                Wishes.add(context, w)
                scope.launch { Wishes.cover(context, w) }
                onDismiss()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WishSheet(w: Wish, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    var title by remember { mutableStateOf(w.title) }
    var author by remember { mutableStateOf(w.author) }
    var note by remember { mutableStateOf(w.note) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BamField(s.t("العنوان", "Title"), title) { title = it }
            BamField(s.t("المؤلف", "Author"), author) { author = it }
            BamField(s.t("ملاحظة", "Note"), note, singleLine = false) { note = it }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PillButton(s.t("حفظ", "Save"), Icons.Rounded.Check, Modifier.weight(1f)) {
                    Wishes.update(context, w.copy(title = title.trim().ifBlank { w.title }, author = author.trim(), note = note.trim()))
                    onDismiss()
                }
                RoundButton(Icons.Rounded.Delete, s.t("إزالة من القائمة", "Remove from the list"), size = 48.dp, tint = Bam.Coral) { Wishes.delete(context, w); onDismiss() }
            }
        }
    }
}
