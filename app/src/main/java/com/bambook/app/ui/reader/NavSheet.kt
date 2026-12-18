package com.bambook.app.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bambook.app.data.Bookmark
import com.bambook.app.formats.TocEntry
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.EmptyState
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam
import java.text.DateFormat
import java.util.Date

/** Bottom sheet with the chapter list and the bookmarks of a book. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NavSheet(
    toc: List<TocEntry>?,
    currentToc: Int,
    bookmarks: List<Bookmark>,
    startOnBookmarks: Boolean,
    onToc: (TocEntry) -> Unit,
    onBookmark: (Bookmark) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit,
    onDismiss: () -> Unit,
) {
    val s = LocalStrings.current
    var tab by remember { mutableIntStateOf(if (startOnBookmarks || toc.isNullOrEmpty()) 1 else 0) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper) {
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!toc.isNullOrEmpty()) Chip(s.t("الفصول (${toc.size})", "Chapters (${toc.size})"), tab == 0) { tab = 0 }
            Chip(s.t("العلامات (${bookmarks.size})", "Bookmarks (${bookmarks.size})"), tab == 1) { tab = 1 }
        }
        if (tab == 0 && toc != null) {
            val listState = rememberLazyListState((currentToc - 3).coerceAtLeast(0))
            LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).navigationBarsPadding().padding(top = 8.dp, bottom = 12.dp)) {
                itemsIndexed(toc) { i, t ->
                    val selected = i == currentToc
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (selected) Bam.CoralSoft else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable { onToc(t) }
                            .padding(start = (12 + t.depth * 16).dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${t.chapterIndex + 1}", color = if (selected) Bam.Coral else Bam.Muted,
                            style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 12.dp),
                        )
                        Text(
                            t.title.ifBlank { s.part(t.chapterIndex + 1) }, modifier = Modifier.weight(1f),
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else {
            if (bookmarks.isEmpty()) {
                EmptyState(
                    Icons.Rounded.Bookmark, s.t("لا توجد علامات", "No bookmarks"),
                    s.t("اضغط على أيقونة العلامة أعلى الشاشة لحفظ مكانك.", "Tap the bookmark icon at the top to save your place."),
                    Modifier.navigationBarsPadding(),
                )
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp).navigationBarsPadding().padding(top = 8.dp, bottom = 12.dp)) {
                itemsIndexed(bookmarks, key = { _, b -> b.id }) { _, b ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onBookmark(b) }.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Bookmark, null, tint = Bam.Coral, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(b.label, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${(b.progress * 100).toInt()}% • " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(b.createdAt)),
                                color = Bam.Muted, style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        Box(Modifier.size(34.dp).clip(CircleShape).clickable { onDeleteBookmark(b) }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Close, s.t("حذف", "Delete"), tint = Bam.Muted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
