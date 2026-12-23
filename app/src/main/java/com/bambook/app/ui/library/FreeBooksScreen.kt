package com.bambook.app.ui.library

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.bambook.app.AppContainer
import com.bambook.app.data.Catalog
import com.bambook.app.data.FreeBooks
import com.bambook.app.formats.Opds
import com.bambook.app.formats.OpdsEntry
import com.bambook.app.ui.Routes
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.launch

private fun entryKey(e: OpdsEntry) = e.title + "\u0000" + e.author + "\u0000" + (e.shelf ?: e.downloads.firstOrNull()?.href.orEmpty())

/** One open page of a catalog. */
private data class Page(val cat: Catalog, val url: String, val title: String)

/** Free books from public-domain and open-access catalogs (OPDS), and the reader's own catalogs. */
@Composable
fun FreeBooksScreen(container: AppContainer, nav: NavController) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mine by FreeBooks.mine.collectAsStateWithLifecycle()
    val books by remember { container.books.observeAll() }.collectAsStateWithLifecycle(emptyList())
    LaunchedEffect(Unit) { FreeBooks.load(context) }

    val stack = remember { mutableStateListOf<Page>() }
    val entries = remember { mutableStateListOf<OpdsEntry>() }
    var next by remember { mutableStateOf<String?>(null) }
    var searchLink by remember { mutableStateOf<String?>(null) }
    var searchTemplate by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<OpdsEntry?>(null) }
    var adding by remember { mutableStateOf(false) }
    var member by remember { mutableStateOf(false) }
    var seEmail by remember { mutableStateOf(FreeBooks.standardEmail(context)) }
    val busy = remember { mutableStateMapOf<String, Boolean>() }
    val got = remember { mutableStateMapOf<String, Long>() }

    fun load(page: Page, more: Boolean = false) {
        loading = true
        failed = null
        scope.launch {
            runCatching { FreeBooks.page(context, if (more) next!! else page.url, page.cat) }
                .onSuccess { f ->
                    if (!more) entries.clear()
                    // A later page can repeat a book (Wikisource gives the same work for several of its chapters):
                    // the list needs each one once, or it closes the app.
                    val seen = entries.map { entryKey(it) }.toHashSet()
                    entries += f.entries.filter { seen.add(entryKey(it)) }
                    next = f.next
                    if (!more) {
                        searchLink = page.cat.search ?: f.search.takeIf { page.cat.canSearch }
                        searchTemplate = page.cat.search != null || f.searchIsTemplate
                    }
                }
                .onFailure { e ->
                    failed = when ((e as? FreeBooks.Status)?.code) {
                        401, 403 -> s.t("يحتاج هذا الفهرس إلى تسجيل دخول صحيح.", "This catalog needs a correct sign-in.")
                        else -> s.t("تعذّر فتح الفهرس. تحقّق من الاتصال بالإنترنت.", "Could not open the catalog. Check your internet connection.")
                    }
                }
            loading = false
        }
    }
    fun go(page: Page) { stack += page; query = ""; load(page) }
    fun back() {
        if (stack.isEmpty()) { nav.popBackStack(); return }
        stack.removeAt(stack.lastIndex)
        stack.lastOrNull()?.let { load(it) } ?: run { entries.clear(); next = null; failed = null }
    }
    fun search() {
        val page = stack.lastOrNull() ?: return
        if (query.isBlank()) return
        scope.launch {
            val f = com.bambook.app.formats.OpdsFeed("", emptyList(), null, searchLink, searchTemplate)
            val url = FreeBooks.searchUrl(context, f, page.url, page.cat, query)
            if (url == null) failed = s.t("تعذّر البحث في هذا الفهرس.", "Could not search this catalog.")
            else go(Page(page.cat, url, "«${query.trim()}»"))
        }
    }
    fun owned(e: OpdsEntry): Long? = got[e.title + e.author] ?: books.firstOrNull { it.title.equals(e.title, true) }?.id
    fun download(e: OpdsEntry) {
        val link = Opds.best(e.downloads) ?: return
        val key = e.title + e.author
        if (busy[key] == true) return
        busy[key] = true
        scope.launch {
            runCatching {
                val file = FreeBooks.download(context, link, e.title, stack.lastOrNull()?.cat)
                container.books.importUris(listOf(Uri.fromFile(file))).firstOrNull()
            }.onSuccess { id -> if (id != null) got[key] = id else failed = s.t("لا يستطيع Pickbook فتح هذا الملف.", "Pickbook can't open this file.") }
                .onFailure { failed = s.t("تعذّر تنزيل الكتاب.", "Could not download the book.") }
            busy.remove(key)
        }
    }
    BackHandler(stack.isNotEmpty()) { back() }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().imePadding(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 60.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, s.t("رجوع", "Back")) { back() }
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(
                        stack.lastOrNull()?.title ?: s.t("كتب مجانية", "Free books"), style = MaterialTheme.typography.headlineMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stack.lastOrNull()?.cat?.name ?: s.t("من مكتبات الملكية العامة والوصول المفتوح", "From public-domain and open-access libraries"),
                        color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (stack.isEmpty()) RoundButton(Icons.Rounded.Add, s.t("إضافة فهرس", "Add a catalog")) { adding = true }
            }
        }
        if (stack.isEmpty()) {
            item {
                Text(
                    s.t(
                        "هذه الكتب في الملكية العامة أو منشورة بوصول مفتوح. قد يختلف وضع حقوق النشر من بلد إلى آخر.",
                        "These books are in the public domain or published as open access. Copyright can differ from country to country.",
                    ),
                    color = Bam.Muted, style = MaterialTheme.typography.bodySmall,
                )
            }
            items(FreeBooks.builtIn, key = { it.url }) { c ->
                val cat = if (c.note == "standard" && seEmail.isNotBlank()) FreeBooks.standardFull(context) else c
                CatalogRow(cat.name, about(s, cat), Icons.Rounded.Public, { go(Page(cat, cat.url, cat.name)) }) {
                    if (c.note == "standard") RoundButton(Icons.Rounded.VolunteerActivism, s.t("عضوية Standard Ebooks", "Standard Ebooks membership"), size = 40.dp) { member = true }
                }
            }
            if (mine.isNotEmpty()) item { Text(s.t("فهارسك", "Your catalogs"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp)) }
            items(mine, key = { "m" + it.url }) { c ->
                CatalogRow(c.name, c.url, Icons.Rounded.Folder, { go(Page(c, c.url, c.name)) }) {
                    RoundButton(Icons.Rounded.Delete, s.t("حذف الفهرس", "Remove the catalog"), size = 40.dp) { FreeBooks.remove(context, c) }
                }
            }
        } else {
            if (searchLink != null) item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        query, { query = it }, Modifier.weight(1f), placeholder = { Text(s.t("ابحث بالعنوان أو المؤلف", "Search title or author")) },
                        singleLine = true, shape = RoundedCornerShape(50),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { search() }),
                    )
                    RoundButton(Icons.Rounded.Search, s.t("بحث", "Search"), size = 48.dp) { search() }
                }
            }
            failed?.let { m -> item { Text(m, color = Bam.Coral, style = MaterialTheme.typography.bodyMedium) } }
            if (!loading && failed == null && entries.isEmpty()) item {
                Text(s.t("لا كتب هنا.", "No books here."), color = Bam.Muted)
            }
            items(entries, key = { entryKey(it) }) { e ->
                val page = stack.last()
                if (e.shelf != null && (e.thumb != null || e.author.isNotBlank())) {
                    // A book listed as a link to its own page, as in Gutenberg's search results.
                    Row(
                        Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(22.dp), 4.dp).clickable { go(Page(page.cat, e.shelf, e.title)) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Thumb(e)
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (e.author.isNotBlank()) Text(e.author, color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Bam.Muted)
                    }
                } else if (e.shelf != null) {
                    CatalogRow(e.title, e.summary.take(120), Icons.Rounded.Folder, { go(Page(page.cat, e.shelf, e.title)) }) {}
                } else {
                    val key = e.title + e.author
                    val have = owned(e)
                    Row(
                        Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(22.dp), 4.dp).clickable { open = e }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Thumb(e)
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (e.author.isNotBlank()) Text(e.author, color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Opds.best(e.downloads)?.let { Text(Opds.extension(it.type).uppercase(), color = Bam.Muted, style = MaterialTheme.typography.labelSmall) }
                        }
                        when {
                            busy[key] == true -> CircularProgressIndicator(Modifier.size(28.dp), color = Bam.Coral, strokeWidth = 3.dp)
                            have != null -> RoundButton(Icons.AutoMirrored.Rounded.MenuBook, s.t("اقرأه", "Read it"), size = 44.dp, tone = Tone.SELECTED) { nav.navigate(Routes.reader(have)) }
                            Opds.best(e.downloads) != null -> RoundButton(Icons.Rounded.Download, s.t("تنزيل إلى المكتبة", "Download to the library"), size = 44.dp) { download(e) }
                        }
                    }
                }
            }
            if (loading) item { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Bam.Coral) } }
            else if (next != null) item {
                PillButton(s.t("عرض المزيد", "Show more"), null, Modifier.fillMaxWidth(), dark = false) { load(stack.last(), more = true) }
            }
        }
    }

    open?.let { e ->
        BookSheet(
            e, s, busy[e.title + e.author] == true, owned(e),
            onDownload = { download(e) }, onRead = { id -> open = null; nav.navigate(Routes.reader(id)) },
        ) { open = null }
    }
    if (adding) AddCatalogSheet { adding = false }
    if (member) MemberSheet { member = false; seEmail = FreeBooks.standardEmail(context) }
}

private fun about(s: Strings, c: Catalog) = when (c.note) {
    "gutenberg" -> s.t("أكثر من ٧٠ ألف كتاب كلاسيكي، أغلبها بالإنجليزية", "Over 70,000 classics, mostly in English")
    "standard" -> if (c.user.isNotBlank()) s.t("الفهرس الكامل لعضويتك", "The full catalog for your membership")
    else s.t("أحدث الإصدارات بتنسيق أنيق. البحث والفهرس الكامل للأعضاء.", "The newest releases, beautifully made. Search and the full catalog are for members.")
    "wikisource" -> s.t("نصوص عربية حرة من ويكي مصدر: أدب وشعر وتراث", "Free Arabic texts from Wikisource: literature, poetry and heritage")
    "unglue" -> s.t("كتب مجانية برخص مفتوحة مثل المشاع الإبداعي", "Free books under open licences such as Creative Commons")
    else -> c.url
}

@Composable
private fun CatalogRow(title: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, end: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(22.dp), 4.dp).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Bam.Coral, modifier = Modifier.size(26.dp))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) Text(sub, color = Bam.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        end()
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Bam.Muted)
    }
}

@Composable
private fun Thumb(e: OpdsEntry, big: Boolean = false) {
    val m = if (big) Modifier.size(96.dp, 140.dp) else Modifier.size(52.dp, 76.dp)
    Box(m.clip(RoundedCornerShape(if (big) 14.dp else 9.dp)).soft(Tone.LIGHT, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
        val pic = (if (big) e.cover ?: e.thumb else e.thumb ?: e.cover)
        if (pic != null) AsyncImage(pic, e.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Box(Modifier.fillMaxSize().background(com.bambook.app.ui.components.placeholderBrush(e.title))) {
            com.bambook.app.ui.components.MadeCover(e.title, e.author, Modifier.fillMaxSize())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookSheet(e: OpdsEntry, s: Strings, busy: Boolean, have: Long?, onDownload: () -> Unit, onRead: (Long) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row {
                Thumb(e, big = true)
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(e.title, style = MaterialTheme.typography.headlineSmall)
                    if (e.author.isNotBlank()) Text(e.author, color = Bam.Muted, style = MaterialTheme.typography.bodyLarge)
                    val kind = Opds.best(e.downloads)?.let { Opds.extension(it.type).uppercase() }
                    Text(listOfNotNull(kind, e.language.uppercase().ifBlank { null }).joinToString(" • "), color = Bam.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                }
            }
            if (e.summary.isNotBlank()) Text(e.summary, style = MaterialTheme.typography.bodyMedium)
            when {
                busy -> CircularProgressIndicator(color = Bam.Coral, modifier = Modifier.align(Alignment.CenterHorizontally))
                have != null -> PillButton(s.t("اقرأه الآن", "Read it now"), Icons.AutoMirrored.Rounded.MenuBook, Modifier.fillMaxWidth()) { onRead(have) }
                Opds.best(e.downloads) != null -> PillButton(s.t("تنزيل إلى المكتبة", "Download to the library"), Icons.Rounded.Download, Modifier.fillMaxWidth()) { onDownload() }
                else -> Text(s.t("لا يوجد ملف بصيغة يقرؤها Pickbook.", "There is no file in a format Pickbook reads."), color = Bam.Muted)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddCatalogSheet(onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(s.t("إضافة فهرس OPDS", "Add an OPDS catalog"), style = MaterialTheme.typography.headlineSmall)
            Text(
                s.t("مثل خادم Calibre في بيتك أو مكتبة تقدّم فهرس OPDS.", "Such as the Calibre server at home, or a library that offers an OPDS catalog."),
                color = Bam.Muted, style = MaterialTheme.typography.bodyMedium,
            )
            BamField(s.t("الاسم", "Name"), name) { name = it }
            OutlinedTextField(
                url, { url = it.trim() }, Modifier.fillMaxWidth(), label = { Text(s.t("الرابط", "Address")) }, singleLine = true, shape = RoundedCornerShape(18.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            BamField(s.t("اسم المستخدم (اختياري)", "User name (optional)"), user) { user = it }
            OutlinedTextField(
                pass, { pass = it }, Modifier.fillMaxWidth(), label = { Text(s.t("كلمة المرور (اختيارية)", "Password (optional)")) }, singleLine = true, shape = RoundedCornerShape(18.dp),
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            PillButton(s.t("إضافة", "Add"), Icons.Rounded.Add, Modifier.fillMaxWidth()) {
                val link = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
                if (url.isBlank()) return@PillButton
                FreeBooks.add(context, Catalog(name.trim().ifBlank { Uri.parse(link).host ?: link }, link, user = user.trim()), pass)
                onDismiss()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MemberSheet(onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    var email by remember { mutableStateOf(FreeBooks.standardEmail(context)) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper) {
        Column(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(s.t("عضوية Standard Ebooks", "Standard Ebooks membership"), style = MaterialTheme.typography.headlineSmall)
            Text(
                s.t(
                    "أحدث الإصدارات متاحة للجميع. الفهرس الكامل لأعضاء Patrons Circle: اكتب البريد الذي تبرّعت به، بلا كلمة مرور.",
                    "New releases are open to everyone. The full catalog is for Patrons Circle members: enter the email you donated with, no password.",
                ),
                color = Bam.Muted, style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedTextField(
                email, { email = it }, Modifier.fillMaxWidth(), label = { Text(s.t("البريد الإلكتروني", "Email")) }, singleLine = true, shape = RoundedCornerShape(18.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            )
            PillButton(s.t("حفظ", "Save"), Icons.Rounded.Key, Modifier.fillMaxWidth()) {
                FreeBooks.setStandardEmail(context, email)
                onDismiss()
            }
        }
    }
}
