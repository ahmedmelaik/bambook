package com.bambook.app.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bambook.app.formats.TocEntry
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.theme.AppStyle
import com.bambook.app.ui.theme.Bam

/** A top entry of the table of contents and the entries under it, by their places in the flat list. */
internal data class TocGroup(val head: Int, val children: List<Int>)

/** Groups a flat table of contents under its top level. Pure Kotlin. */
internal fun tocGroups(toc: List<TocEntry>): List<TocGroup> {
    if (toc.isEmpty()) return emptyList()
    val top = toc.minOf { it.depth }
    val out = mutableListOf<TocGroup>()
    var head = -1
    val kids = mutableListOf<Int>()
    toc.forEachIndexed { i, t ->
        if (t.depth <= top || head < 0) {
            if (head >= 0) out += TocGroup(head, kids.toList())
            head = i
            kids.clear()
        } else kids += i
    }
    out += TocGroup(head, kids.toList())
    return out
}

private fun chapters(s: Strings, n: Int) = when {
    n == 1 -> s.t("فصل واحد", "1 chapter")
    n == 2 -> s.t("فصلان", "2 chapters")
    n in 3..10 -> s.t("$n فصول", "$n chapters")
    else -> s.t("$n فصلًا", "$n chapters")
}

/** An inset panel in the soft style, a plain tinted one in the others. */
private fun Modifier.sunk(shape: RoundedCornerShape) = if (Bam.style == AppStyle.SOFT) soft(Tone.SELECTED, shape) else clip(shape).background(Bam.CreamDeep)

/** The table of contents as cards that open: top entries show, their chapters open under them. */
@Composable
fun TocTree(toc: List<TocEntry>, current: Int, onToc: (TocEntry) -> Unit) {
    val s = LocalStrings.current
    val groups = remember(toc) { tocGroups(toc) }
    val here = groups.indexOfFirst { g -> current == g.head || current in g.children }
    val open = remember(toc) { mutableStateMapOf<Int, Boolean>().apply { if (here >= 0) put(here, true) } }
    val listState = rememberLazyListState((here - 1).coerceAtLeast(0))
    val top = toc.minOfOrNull { it.depth } ?: 0
    LazyColumn(
        state = listState, modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
    ) {
        itemsIndexed(groups, key = { _, g -> g.head }) { gi, g ->
            val head = toc[g.head]
            val mine = gi == here
            val expanded = open[gi] == true
            val card = RoundedCornerShape(22.dp)
            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).soft(Tone.CARD, card, 4.dp)) {
                Row(
                    Modifier.fillMaxWidth().clickable { if (g.children.isEmpty()) onToc(head) else open[gi] = !expanded }.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(32.dp).soft(if (mine) Tone.CORAL else Tone.LIGHT, CircleShape, 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${gi + 1}", color = if (mine) Tone.CORAL.colors.fg else Bam.Muted, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(
                            head.title.ifBlank { s.part(head.chapterIndex + 1) }, style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            color = if (mine && current == g.head) Bam.Coral else MaterialTheme.colorScheme.onSurface,
                        )
                        if (g.children.isNotEmpty()) Text(chapters(s, g.children.size), color = Bam.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    if (g.children.isNotEmpty()) Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = Bam.Muted)
                }
                AnimatedVisibility(expanded && g.children.isNotEmpty(), enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    val panel = RoundedCornerShape(16.dp)
                    Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 10.dp).sunk(panel).padding(vertical = 4.dp)) {
                        // The top entry is a place too: its start comes first.
                        (listOf(g.head) + g.children).forEach { i ->
                            val t = toc[i]
                            val on = i == current
                            val label = if (i == g.head) s.t("بداية القسم", "Start of the part") else t.title.ifBlank { s.part(t.chapterIndex + 1) }
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 1.dp).clip(RoundedCornerShape(12.dp))
                                    .background(if (on) Bam.CoralSoft else androidx.compose.ui.graphics.Color.Transparent)
                                    .clickable { onToc(t) }
                                    .padding(start = (10 + (t.depth - top - 1).coerceAtLeast(0) * 14).dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(if (on) Bam.Coral else Bam.Muted.copy(alpha = 0.45f)))
                                Text(
                                    label, modifier = Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium,
                                    color = if (on) Bam.Coral else if (i == g.head) Bam.Muted else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
