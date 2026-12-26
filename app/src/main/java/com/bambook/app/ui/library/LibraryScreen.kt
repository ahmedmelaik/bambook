package com.bambook.app.ui.library

import com.bambook.app.ui.components.sideRoom
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Public
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.ui.platform.LocalContext
import com.bambook.app.ui.shareBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.bambook.app.AppContainer
import com.bambook.app.data.Authors
import com.bambook.app.data.Book
import com.bambook.app.data.MetaMatch
import com.bambook.app.data.SharedField
import com.bambook.app.data.Shelves
import com.bambook.app.data.mostUsed
import com.bambook.app.data.shared
import com.bambook.app.formats.BookFormat
import com.bambook.app.formats.ComicExtractor
import com.bambook.app.ui.Routes
import com.bambook.app.ui.openBook
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.ReadAloudBadge
import com.bambook.app.ui.components.narrated
import com.bambook.app.ui.components.EmptyState
import com.bambook.app.ui.components.CoverFan
import com.bambook.app.ui.components.RoundButton
import androidx.compose.material.icons.rounded.Casino
import com.bambook.app.ui.components.ScreenHeader
import com.bambook.app.ui.components.LineCard
import com.bambook.app.ui.components.SectionTitle
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.bleed
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.components.ProgressLine
import com.bambook.app.ui.home.BOOK_MIME_TYPES
import com.bambook.app.ui.home.fmtIndex
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.launch

private fun filters(s: Strings) = listOf(
    "" to s.t("الكل", "All"),
    "series" to s.t("السلاسل", "Series"),
    "author" to s.t("المؤلفون", "Authors"),
    "mine" to s.t("رفوفي", "My shelves"),
    "reading" to s.t("قيد القراءة", "Reading"),
    "ebook" to s.t("كتب إلكترونية", "eBooks"),
    "pdf" to "PDF",
    "comic" to s.t("قصص مصورة", "Comics"),
    "fav" to s.t("المفضلة", "Favorites"),
    "done" to s.t("المكتملة", "Finished"),
)

private fun Book.matches(filter: String): Boolean {
    val f = BookFormat.valueOf(format)
    return when (filter) {
        "pdf" -> f == BookFormat.PDF
        "ebook" -> f.isReflowable || f == BookFormat.KFX
        "comic" -> f.isComic
        "reading" -> progress > 0.005f && progress < 0.98f
        "done" -> progress >= 0.98f
        "fav" -> favorite
        else -> true
    }
}

/** Books inside a series: by number, then natural title order. */
private val seriesOrder = Comparator<Book> { a, b ->
    val ia = a.seriesIndex ?: Float.MAX_VALUE
    val ib = b.seriesIndex ?: Float.MAX_VALUE
    if (ia != ib) ia.compareTo(ib) else ComicExtractor.naturalCompare(a.title, b.title)
}

/** Books of one author: each series together and in order, then the rest by title. */
private val authorOrder = compareBy<Book>({ it.series.isBlank() }, { it.series.trim().lowercase() }).then(seriesOrder)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(container: AppContainer, nav: NavController, initialFilter: String) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val books by remember { container.books.observeAll() }.collectAsStateWithLifecycle(emptyList())
    val importing by container.books.importing.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(initialFilter) }
    var openSeries by rememberSaveable { mutableStateOf<String?>(null) }
    var openAuthor by rememberSaveable { mutableStateOf<String?>(null) }
    /** A shelf the reader made, by its name. */
    var openShelf by rememberSaveable { mutableStateOf<String?>(null) }
    val myShelves by Shelves.all.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { Shelves.load(context) }
    var shelfDialog by remember { mutableStateOf(false) }
    var groupMenu by remember { mutableStateOf(false) }
    var renameShelf by remember { mutableStateOf(false) }
    var deleteShelf by remember { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var bulkLink by remember { mutableStateOf(false) }
    var seriesDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val selecting = selected.isNotEmpty()
    var bulkEdit by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    if (picking) com.bambook.app.ui.home.RandomPickDialog(container, nav) { picking = false }

    BackHandler(selecting) { selected = emptySet() }
    val opened = openSeries != null || openAuthor != null || openShelf != null
    fun closeGroup() { openSeries = null; openAuthor = null; openShelf = null }
    BackHandler(!selecting && opened) { closeGroup() }
    BackHandler(!selecting && !opened && searching) { searching = false; query = "" }

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) container.appScope.launch { container.books.importUris(uris) }
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) container.appScope.launch { container.books.importFolder(uri) }
    }

    val q = query.trim()
    fun Book.matchesQuery() = q.isEmpty() || title.contains(q, true) || author.contains(q, true) || series.contains(q, true)

    val seriesGroups: List<Pair<String, List<Book>>> = books.filter { it.series.isNotBlank() }
        .groupBy { it.series.trim() }
        .filter { (name, list) -> q.isEmpty() || name.contains(q, true) || list.any { it.matchesQuery() } }
        .map { (k, v) -> k to v.sortedWith(seriesOrder) }
        .sortedBy { it.first.lowercase() }

    val allAuthors = remember(books) { Authors.group(books) { it.author } }
    val authorGroups = if (q.isEmpty()) allAuthors else allAuthors.filter { g -> MetaMatch.normal(g.name).contains(MetaMatch.normal(q)) || g.books.any { it.matchesQuery() } }
    val author = allAuthors.firstOrNull { it.key == openAuthor }
    // Editing the name can empty the open author; go back to the list then.
    LaunchedEffect(books, openAuthor) { if (books.isNotEmpty() && openAuthor != null && author == null) openAuthor = null }

    val shelfGroups = remember(myShelves, books) { myShelves.map { sh -> sh.name to books.filter { it.fileName in sh.books } } }

    val seriesCount = books.map { it.series.trim() }.filter { it.isNotEmpty() }.distinct().size

    val shown: List<Book> = when {
        openSeries != null -> books.filter { it.series.trim() == openSeries }.sortedWith(seriesOrder)
        openAuthor != null -> author?.books.orEmpty().sortedWith(authorOrder)
        openShelf != null -> shelfGroups.firstOrNull { it.first == openShelf }?.second.orEmpty()
        filter == "series" || filter == "author" || filter == "mine" -> emptyList()
        else -> books.filter { it.matches(filter) && it.matchesQuery() }
    }
    // "All" without a search shows shelves first, then every book.
    val shelves = !opened && filter.isEmpty() && q.isEmpty() && books.isNotEmpty()
    val wood by container.settings.shelves.collectAsStateWithLifecycle()
    val showSeriesGrid = !opened && filter == "series"
    val showAuthorGrid = !opened && filter == "author" && authorGroups.isNotEmpty()

    fun toggle(b: Book) { selected = if (b.id in selected) selected - b.id else selected + b.id }

    val side = sideRoom(1000.dp)
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp + side, end = 20.dp + side, top = if (selecting) 80.dp else 12.dp, bottom = 190.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    if (opened) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton({ closeGroup() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, s.t("رجوع", "Back")) }
                            Column(Modifier.weight(1f)) {
                                Text(openSeries ?: openShelf ?: author?.name.orEmpty().ifEmpty { s.t("مؤلف غير معروف", "Unknown author") }, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text((if (openSeries != null) s.t("سلسلة", "Series") else if (openShelf != null) s.t("رف", "Shelf") else s.t("مؤلف", "Author")) + " • " + s.books(shown.size), color = Bam.Muted, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (openShelf != null) {
                                IconButton({ renameShelf = true }) { Icon(Icons.Rounded.Edit, s.t("تغيير اسم الرف", "Rename the shelf")) }
                                IconButton({ deleteShelf = true }) { Icon(Icons.Rounded.Delete, s.t("حذف الرف", "Delete the shelf")) }
                            }
                        }
                        return@Column
                    }
                    ScreenHeader(s.t("المكتبة", "Library"), s.books(books.size)) {
                        RoundButton(
                            if (wood) Icons.Rounded.GridView else Icons.Rounded.ViewDay,
                            if (wood) s.t("عرض شبكي", "Grid view") else s.t("عرض الرفوف", "Shelf view"),
                        ) { container.settings.setShelves(!wood) }
                        RoundButton(Icons.Rounded.Casino, s.t("كتاب عشوائي", "A random book")) { picking = true }
                        RoundButton(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, s.t("بحث", "Search")) {
                            searching = !searching
                            if (!searching) query = ""
                        }
                        Box {
                            RoundButton(Icons.Rounded.Add, s.t("إضافة كتب", "Add books")) { addMenu = true }
                            DropdownMenu(addMenu, onDismissRequest = { addMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(s.t("إضافة ملفات كتب", "Add book files")) }, leadingIcon = { Icon(Icons.Rounded.Add, null) },
                                    onClick = { addMenu = false; pickFiles.launch(BOOK_MIME_TYPES) },
                                )
                                DropdownMenuItem(
                                    text = { Text(s.t("استيراد مجلد كتب", "Import a books folder")) }, leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null) },
                                    onClick = { addMenu = false; pickFolder.launch(null) },
                                )
                                DropdownMenuItem(
                                    text = { Text(s.t("كتب مجانية", "Free books")) }, leadingIcon = { Icon(Icons.Rounded.Public, null) },
                                    onClick = { addMenu = false; nav.navigate(Routes.FREE) },
                                )
                                DropdownMenuItem(
                                    text = { Text(s.t("أغلفة وبيانات عبر الإنترنت", "Covers and details online")) }, leadingIcon = { Icon(Icons.Rounded.ImageSearch, null) },
                                    onClick = { addMenu = false; nav.navigate(Routes.ENRICH) },
                                )
                            }
                        }
                    }
                    if (importing != null) {
                        Text(s.t("جارٍ استيراد: $importing", "Importing: $importing"), style = MaterialTheme.typography.bodySmall, color = Bam.Muted, modifier = Modifier.padding(top = 10.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp), color = Bam.Coral, trackColor = Bam.Stroke)
                    }
                    AnimatedVisibility(searching) {
                        OutlinedTextField(
                            query, { query = it },
                            modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                            placeholder = { Text(s.t("ابحث بالعنوان أو المؤلف أو السلسلة", "Search title, author or series")) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null) },
                            trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Rounded.Close, null) } },
                            singleLine = true,
                            shape = RoundedCornerShape(50),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Bam.Paper, unfocusedContainerColor = Bam.Paper,
                                focusedBorderColor = Bam.Accent, unfocusedBorderColor = Bam.Stroke,
                            ),
                        )
                    }
                    LazyRow(
                        Modifier.bleed(20.dp).padding(top = 8.dp), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(filters(s)) { (key, label) ->
                            val n = when (key) {
                                "series" -> seriesCount
                                "author" -> allAuthors.count { it.name.isNotEmpty() }
                                "mine" -> myShelves.size
                                else -> books.count { it.matches(key) }
                            }
                            Chip(label, filter == key, count = n) { filter = key }
                        }
                    }
                    if (!selecting && books.isNotEmpty()) {
                        Text(
                            s.t("اضغط مطولًا على كتاب لتحديد عدة كتب وإضافتها إلى سلسلة أو رف", "Long-press a book to select several and add them to a series or a shelf"),
                            color = Bam.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }

            if (shelves) {
                val reading = books.filter { it.matches("reading") }
                if (reading.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Shelf(s.t("متابعة القراءة", "Continue reading"), s.books(reading.size), onAction = { filter = "reading" }) {
                        items(reading.take(12), key = { it.id }) { b ->
                            BookTile(
                                b, s, selected = b.id in selected, selecting = selecting, showIndex = false, modifier = Modifier.width(132.dp),
                                onClick = { if (selecting) toggle(b) else nav.openBook(container, b.id) }, onLongClick = { toggle(b) },
                            )
                        }
                    }
                }
                if (seriesGroups.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Shelf(s.t("السلاسل", "Series"), s.t("الكل", "All"), onAction = { filter = "series" }) {
                        items(seriesGroups.take(12), key = { it.first }) { (name, list) ->
                            SeriesTile(name, list, s, Modifier.width(128.dp)) { openSeries = name }
                        }
                    }
                }
                if (shelfGroups.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Shelf(s.t("رفوفي", "My shelves"), s.t("الكل", "All"), onAction = { filter = "mine" }) {
                        items(shelfGroups.take(12), key = { "m:" + it.first }) { (name, list) ->
                            SeriesTile(name, list, s, Modifier.width(128.dp)) { openShelf = name }
                        }
                    }
                }
                if (books.size > 6) item(span = { GridItemSpan(maxLineSpan) }) {
                    Shelf(s.t("أحدث الكتب", "Recently added"), null, onAction = {}) {
                        items(books.sortedByDescending { it.addedAt }.take(12), key = { it.id }) { b ->
                            BookTile(
                                b, s, selected = b.id in selected, selecting = selecting, showIndex = false, modifier = Modifier.width(110.dp),
                                onClick = { if (selecting) toggle(b) else nav.openBook(container, b.id) }, onLongClick = { toggle(b) },
                            )
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    LineCard(Icons.Rounded.Public, s.t("كتب مجانية", "Free books"), s.t("كلاسيكيات وكتب مفتوحة", "Classics and open books")) { nav.navigate(Routes.FREE) }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(s.t("كل الكتب", "All books")) }
            }
            if (showSeriesGrid) {
                if (seriesGroups.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        Icons.AutoMirrored.Rounded.LibraryBooks, s.t("لا توجد سلاسل بعد", "No series yet"),
                        s.t("حدد الكتب بالضغط المطول ثم اختر \"إضافة إلى سلسلة\". تظهر السلاسل الموجودة في ملفات EPUB تلقائيًا.",
                            "Long-press books and choose \"Add to series\". Series stored inside EPUB files appear automatically."),
                    )
                }
                items(seriesGroups, key = { "s:" + it.first }) { (name, list) ->
                    SeriesTile(name, list, s) { openSeries = name }
                }
            } else if (!opened && filter == "mine") {
                if (shelfGroups.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        Icons.Rounded.CollectionsBookmark, s.t("لا توجد رفوف بعد", "No shelves yet"),
                        s.t("حدد الكتب بالضغط المطول ثم اختر «إضافة إلى رف»، وسمِّ الرف كما تحب.", "Long-press books, choose “Add to a shelf”, and name the shelf as you like."),
                    )
                }
                items(shelfGroups.filter { (n, l) -> q.isEmpty() || n.contains(q, true) || l.any { it.matchesQuery() } }, key = { "m:" + it.first }) { (name, list) ->
                    SeriesTile(name, list, s) { openShelf = name }
                }
            } else if (showAuthorGrid) {
                items(authorGroups, key = { "a:" + it.key }) { g ->
                    SeriesTile(g.name.ifEmpty { s.t("مؤلف غير معروف", "Unknown author") }, g.books, s) { openAuthor = g.key }
                }
            } else {
                if (shown.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState(
                            Icons.Rounded.AutoStories,
                            if (books.isEmpty()) s.t("المكتبة فارغة", "Your library is empty") else if (openShelf != null) s.t("الرف فارغ", "The shelf is empty") else s.t("لا نتائج", "No results"),
                            if (books.isEmpty()) s.t("أضف كتبًا بصيغة PDF أو EPUB أو AZW3 أو MOBI أو FB2 أو قصصًا مصورة CBR/CBZ", "Add PDF, EPUB, AZW3, MOBI, FB2 books or CBR/CBZ comics")
                            else if (openShelf != null) s.t("أضف إليه كتبًا من المكتبة بالضغط المطول.", "Long-press books in the library to add them.")
                            else s.t("جرّب تصفية أو بحثًا مختلفًا", "Try another filter or search"),
                        )
                    }
                }
                if (wood) {
                    // Wooden shelves: three books stand on each plank.
                    items(shown.chunked(3), key = { "w:" + it.first().id }, span = { GridItemSpan(maxLineSpan) }) { row ->
                        WoodShelf {
                            row.forEach { b ->
                                BookTile(
                                    b, s, selected = b.id in selected, selecting = selecting, showIndex = openSeries != null, modifier = Modifier.weight(1f),
                                    onClick = { if (selecting) toggle(b) else nav.openBook(container, b.id) }, onLongClick = { toggle(b) },
                                )
                            }
                            repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                } else items(shown, key = { it.id }) { b ->
                    BookTile(
                        b, s, selected = b.id in selected, selecting = selecting,
                        showIndex = openSeries != null,
                        onClick = { if (selecting) toggle(b) else nav.openBook(container, b.id) },
                        onLongClick = { toggle(b) },
                    )
                }
            }
        }

        // ---- selection action bar
        AnimatedVisibility(
            selecting, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                Modifier.statusBarsPadding().padding(12.dp).fillMaxWidth().soft(Tone.DEEP, RoundedCornerShape(50), 10.dp).padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton({ selected = emptySet() }) { Icon(Icons.Rounded.Close, null, tint = Bam.OnDark) }
                // Only the number: seven buttons leave no room for words on a phone.
                val told = s.t("المحدد: ${selected.size}", "${selected.size} selected")
                Text("${selected.size}", color = Bam.OnDark, style = MaterialTheme.typography.titleMedium, maxLines = 1, modifier = Modifier.weight(1f).semantics { contentDescription = told })
                IconButton({ selected = shown.map { it.id }.toSet() }) { Icon(Icons.Rounded.SelectAll, s.t("تحديد الكل", "Select all"), tint = Bam.OnDark) }
                if (com.bambook.app.Edition.PERSONAL && selected.size > 1) IconButton({ bulkLink = true }) {
                    Icon(Icons.Rounded.Headphones, s.t("ربط بالنسخ الصوتية", "Link to audiobooks"), tint = Bam.OnDark)
                }
                Box {
                    IconButton({ groupMenu = true }) { Icon(Icons.AutoMirrored.Rounded.LibraryBooks, s.t("إضافة إلى سلسلة أو رف", "Add to a series or shelf"), tint = Bam.Coral) }
                    DropdownMenu(groupMenu, onDismissRequest = { groupMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(s.t("إضافة إلى رف", "Add to a shelf")) }, leadingIcon = { Icon(Icons.Rounded.CollectionsBookmark, null) },
                            onClick = { groupMenu = false; shelfDialog = true },
                        )
                        DropdownMenuItem(
                            text = { Text(s.t("إضافة إلى سلسلة", "Add to series")) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.LibraryBooks, null) },
                            onClick = { groupMenu = false; seriesDialog = true },
                        )
                    }
                }
                IconButton({
                    val ids = selected
                    container.appScope.launch { ids.forEach { id -> books.firstOrNull { it.id == id }?.let { container.books.update(it.copy(favorite = !it.favorite)) } } }
                    selected = emptySet()
                }) { Icon(Icons.Rounded.Favorite, s.t("المفضلة", "Favorite"), tint = Bam.OnDark) }
                if (selected.size == 1) {
                    IconButton({
                        val b = books.firstOrNull { it.id == selected.first() }
                        if (b != null) container.appScope.launch {
                            shareBook(context, b, s.t("مشاركة الكتاب", "Share book"), s.t("تعذر تجهيز الملف للمشاركة", "Could not prepare the file"))
                        }
                    }) { Icon(Icons.Rounded.Share, s.t("مشاركة", "Share"), tint = Bam.OnDark) }
                }
                IconButton({
                    if (selected.size > 1) bulkEdit = true
                    else selected.firstOrNull()?.let { id -> selected = emptySet(); nav.navigate(Routes.bookEdit(id)) }
                }) { Icon(Icons.Rounded.Edit, s.t("تعديل", "Edit"), tint = Bam.OnDark) }
                IconButton({ confirmDelete = true }) { Icon(Icons.Rounded.Delete, s.t("حذف", "Delete"), tint = Bam.OnDark) }
            }
        }
    }

    if (shelfDialog) ShelfDialog(books.filter { it.id in selected }.map { it.fileName }.toSet(), onDismiss = { shelfDialog = false }) { shelfDialog = false; selected = emptySet() }
    openShelf?.let { name ->
        if (renameShelf) RenameShelfDialog(name, onDismiss = { renameShelf = false }) { renameShelf = false; openShelf = it }
        if (deleteShelf) AlertDialog(
            onDismissRequest = { deleteShelf = false }, containerColor = Bam.Paper,
            title = { Text(s.t("حذف رف «$name»؟", "Delete the shelf “$name”?")) },
            text = { Text(s.t("ستبقى الكتب نفسها في المكتبة.", "The books themselves stay in the library.")) },
            confirmButton = { TextButton({ deleteShelf = false; openShelf = null; Shelves.delete(context, name) }) { Text(s.t("حذف", "Delete")) } },
            dismissButton = { TextButton({ deleteShelf = false }) { Text(s.t("إلغاء", "Cancel")) } },
        )
    }

    if (seriesDialog) {
        SeriesDialog(
            s, existing = seriesGroups.map { it.first }.ifEmpty { books.map { it.series }.filter { it.isNotBlank() }.distinct() },
            initial = openSeries ?: books.firstOrNull { it.id in selected && it.series.isNotBlank() }?.series.orEmpty(),
            onDismiss = { seriesDialog = false },
            onConfirm = { name, auto ->
                val ids = selected
                container.appScope.launch { container.books.setSeries(ids, name, auto) }
                seriesDialog = false; selected = emptySet()
            },
        )
    }

    if (bulkLink) {
        val audio by remember { container.audio.observeBooks() }.collectAsStateWithLifecycle(emptyList())
        BulkLinkDialog(books.filter { it.id in selected }, audio, onDismiss = { bulkLink = false }) { plan ->
            container.appScope.launch {
                // Unlinks first, so an audiobook moved to another book is free to take.
                plan.entries.sortedBy { it.value > 0 }.forEach { (id, a) -> container.books.setAudio(id, a) }
            }
            bulkLink = false; selected = emptySet()
        }
    }

    if (bulkEdit) {
        val chosen = books.filter { it.id in selected }
        BulkEditDialog(
            s, chosen.size, listOf(SharedField.AUTHOR, SharedField.GENRE, SharedField.YEAR).associateWith { f -> chosen.map { it.shared(f) } },
            authors = books.map { it.author }.mostUsed(), onDismiss = { bulkEdit = false },
        ) { values ->
            val ids = selected
            container.appScope.launch { container.books.setShared(ids, values) }
            bulkEdit = false; selected = emptySet()
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(s.t("حذف الكتب المحددة (${selected.size})؟", "Delete ${selected.size} books?")) },
            text = { Text(s.t("ستُحذف من المكتبة فقط، وستبقى الملفات الأصلية على الهاتف.", "They are removed from the library only; the files stay on your phone.")) },
            confirmButton = {
                TextButton({
                    val ids = selected
                    container.appScope.launch { ids.forEach { id -> books.firstOrNull { it.id == id }?.let { container.books.delete(it) } } }
                    confirmDelete = false; selected = emptySet()
                }) { Text(s.t("حذف", "Delete")) }
            },
            dismissButton = { TextButton({ confirmDelete = false }) { Text(s.t("إلغاء", "Cancel")) } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookTile(b: Book, s: Strings, selected: Boolean, selecting: Boolean, showIndex: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Box {
            Cover(
                b.coverPath, b.title,
                Modifier.fillMaxWidth().aspectRatio(0.68f).then(if (selected) Modifier.border(3.dp, Bam.Coral, RoundedCornerShape(16.dp)) else Modifier),
                radius = 16.dp, author = b.author,
            )
            if (selecting) {
                Box(
                    Modifier.padding(6.dp).size(26.dp).clip(CircleShape).background(if (selected) Bam.Coral else Color.White.copy(alpha = 0.85f))
                        .border(1.5.dp, if (selected) Bam.Coral else Bam.Stroke, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (selected) Icon(Icons.Rounded.CheckCircle, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
            }
            val idx = b.seriesIndex
            if (idx != null && (showIndex || b.series.isNotBlank())) {
                Text(
                    "#${fmtIndex(idx)}", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(8.dp))
                        .background(Bam.Coral).padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
            if (b.audioId > 0 && !selecting) Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape).background(Bam.Coral), contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Headphones, s.t("له نسخة صوتية", "Has an audiobook"), tint = Color.White, modifier = Modifier.size(16.dp)) }
            if (narrated(b.id) && !selecting) ReadAloudBadge(Modifier.align(Alignment.TopEnd).padding(end = 6.dp, top = if (b.audioId > 0) 36.dp else 6.dp))
            if (b.favorite) Icon(Icons.Rounded.Favorite, null, tint = Bam.Coral, modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(18.dp))
        }
        Text(b.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        val sub = if (!showIndex && b.series.isNotBlank()) b.series else b.author
        // The format stands here and not on the cover, where it hid the title.
        Row {
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Bam.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(BookFormat.valueOf(b.format).label, style = MaterialTheme.typography.bodySmall, color = Bam.Muted, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
        }
        if (b.progress > 0f) ProgressLine(b.progress, Modifier.fillMaxWidth().padding(top = 5.dp))
    }
}

/** Horizontal row of tiles that runs to the screen edges, with a title above it. */
@Composable
private fun Shelf(title: String, action: String?, onAction: () -> Unit, content: LazyListScope.() -> Unit) {
    Column {
        SectionTitle(title, action = action, onAction = onAction)
        LazyRow(
            Modifier.bleed(20.dp).padding(top = 8.dp), contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), content = content,
        )
    }
}

/** Fanned stack of the first covers in a series. */
@Composable
private fun SeriesTile(name: String, books: List<Book>, s: Strings, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(onClick = onClick)) {
        CoverFan(books.take(3).map { it.coverPath to it.title }, 0.68f, Modifier.fillMaxWidth(), badge = s.books(books.size))
        Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        val read = books.count { it.progress >= 0.98f }
        Text(s.t("قرأت $read من ${books.size}", "Read $read of ${books.size}"), style = MaterialTheme.typography.bodySmall, color = Bam.Muted)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SeriesDialog(s: Strings, existing: List<String>, initial: String, autoDefault: Boolean = true, onDismiss: () -> Unit, onConfirm: (String, Boolean) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    var auto by remember { mutableStateOf(autoDefault) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Bam.Paper,
        title = { Text(s.t("إضافة إلى سلسلة", "Add to series")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BamField(s.t("اسم السلسلة", "Series name"), name) { name = it }
                if (existing.isNotEmpty()) {
                    Text(s.t("سلاسل موجودة", "Existing series"), color = Bam.Muted, style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        existing.take(12).forEach { e -> Chip(e, e == name) { name = e } }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { auto = !auto }) {
                    Checkbox(auto, { auto = it }, colors = CheckboxDefaults.colors(checkedColor = Bam.Coral))
                    Text(s.t("ترقيم الكتب تلقائيًا من الرقم الموجود في الاسم", "Number books from the number in their name"), style = MaterialTheme.typography.bodyMedium)
                }
                Text(s.t("اترك الاسم فارغًا لإزالة الكتب من السلسلة.", "Leave the name empty to remove books from their series."), color = Bam.Muted, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton({ onConfirm(name, auto && name.isNotBlank()) }) { Text(s.t("حفظ", "Save")) } },
        dismissButton = { TextButton(onDismiss) { Text(s.t("إلغاء", "Cancel")) } },
    )
}


/** A wooden plank with the books of one row standing on it. */
@Composable
private fun WoodShelf(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom, content = content)
        Box(
            Modifier.fillMaxWidth().height(14.dp).shadow(8.dp, RoundedCornerShape(4.dp), spotColor = Color(0xFF6B4A2A))
                .clip(RoundedCornerShape(4.dp))
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFD2AE84), Color(0xFFA27A52), Color(0xFF8A6440)))),
        )
        Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(5.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0x556B4A2A), Color.Transparent))))
    }
}
