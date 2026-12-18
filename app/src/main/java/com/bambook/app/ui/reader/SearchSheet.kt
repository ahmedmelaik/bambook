package com.bambook.app.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.bambook.app.formats.ChapterText
import com.bambook.app.formats.TextMatch
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Keeps the last search of an open book, so the list is still there after looking at one result. */
class BookSearch(val parts: Int, val text: suspend (Int) -> String, val label: (Int) -> String) {
    var query by mutableStateOf("")
    var found by mutableStateOf<List<TextMatch>>(emptyList())
    var done by mutableStateOf(0)
    internal var searched = ""
}

private const val MOST = 300

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchSheet(search: BookSearch, onOpen: (TextMatch) -> Unit, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val focus = remember { FocusRequester() }
    val list = rememberLazyListState()
    LaunchedEffect(search.query) {
        val q = search.query.trim()
        if (q == search.searched) return@LaunchedEffect
        search.found = emptyList()
        search.done = 0
        search.searched = ""
        if (q.length < 2) return@LaunchedEffect
        delay(350)
        for (i in 0 until search.parts) {
            val here = withContext(Dispatchers.IO) { runCatching { ChapterText.find(search.text(i), q, i) }.getOrDefault(emptyList()) }
            if (here.isNotEmpty()) search.found += here
            search.done = i + 1
            if (search.found.size >= MOST) break
        }
        search.searched = q
    }
    LaunchedEffect(Unit) { if (search.query.isEmpty()) runCatching { delay(250); focus.requestFocus() } }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.86f).imePadding().padding(horizontal = 20.dp)) {
            OutlinedTextField(
                search.query, { search.query = it }, modifier = Modifier.fillMaxWidth().focusRequester(focus),
                placeholder = { Text(s.t("ابحث في الكتاب", "Search in the book")) }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (search.query.isNotEmpty()) IconButton({ search.query = "" }) { Icon(Icons.Rounded.Close, s.t("مسح", "Clear")) } },
                singleLine = true, shape = RoundedCornerShape(50), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Bam.Ink, unfocusedBorderColor = Bam.Stroke),
            )
            val q = search.query.trim()
            val busy = q.length >= 2 && search.searched != q
            if (busy) LinearProgressIndicator({ search.done.toFloat() / search.parts.coerceAtLeast(1) }, Modifier.fillMaxWidth().padding(top = 10.dp), color = Bam.Coral, trackColor = Bam.Stroke)
            if (q.length >= 2) Text(
                when {
                    search.found.size >= MOST -> s.t("أول $MOST نتيجة", "First $MOST results")
                    search.found.isEmpty() && !busy -> s.t("لا نتائج", "No results")
                    else -> s.t("النتائج: ${search.found.size}", "Results: ${search.found.size}")
                },
                color = Bam.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 10.dp),
            )
            LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding(), state = list) {
                items(search.found, key = { "${it.chapter}:${it.nth}" }) { m ->
                    Column(Modifier.fillMaxWidth().clickable { onOpen(m) }.padding(vertical = 11.dp)) {
                        Text(
                            buildAnnotatedString {
                                append(m.before)
                                withStyle(SpanStyle(color = Bam.Coral, fontWeight = FontWeight.Bold)) { append(m.hit) }
                                append(m.after)
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content), color = Bam.Ink, modifier = Modifier.fillMaxWidth(),
                        )
                        Text(search.label(m.chapter), color = Bam.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
                    }
                    HorizontalDivider(color = Bam.Stroke)
                }
            }
        }
    }
}
