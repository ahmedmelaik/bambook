package com.bambook.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.bambook.app.AppContainer
import com.bambook.app.ui.Routes
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.delay

private class Pick(val id: Long, val title: String, val author: String, val cover: String?, val audio: Boolean, val started: Boolean)

/** Picks a book the reader has not finished, with a short shuffle of covers first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RandomPickDialog(container: AppContainer, nav: NavController, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val books by remember { container.books.observeAll() }.collectAsStateWithLifecycle(null)
    val audio by remember { container.audio.observeBooks() }.collectAsStateWithLifecycle(null)
    var kind by remember { mutableStateOf("") }
    var round by remember { mutableIntStateOf(0) }
    var shown by remember { mutableStateOf<Pick?>(null) }
    var rolling by remember { mutableStateOf(true) }
    val all = remember(books, audio) {
        books.orEmpty().filter { it.progress < 0.98f && it.finishedAt == 0L }.map { Pick(it.id, it.title, it.author, it.coverPath, false, it.progress > 0.005f) } +
            audio.orEmpty().filter { it.progress < 0.98f && it.finishedAt == 0L }.map { Pick(it.id, it.title, it.author, it.coverPath, true, it.progress > 0.005f) }
    }
    val pool = when (kind) { "book" -> all.filter { !it.audio }; "audio" -> all.filter { it.audio }; "new" -> all.filter { !it.started }; else -> all }
    LaunchedEffect(round, kind, books != null && audio != null) {
        if (books == null || audio == null) return@LaunchedEffect
        if (pool.isEmpty()) { shown = null; rolling = false; return@LaunchedEffect }
        rolling = true
        val last = shown
        // A few quick covers, slowing down, then the pick.
        if (pool.size > 1) for (wait in listOf(70L, 80L, 95L, 115L, 140L, 175L, 220L)) { shown = pool.random(); delay(wait) }
        shown = pool.filter { it !== last || pool.size == 1 }.random()
        rolling = false
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(32.dp), 8.dp).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(s.t("ماذا عن هذا الكتاب؟", "How about this one?"), style = MaterialTheme.typography.titleLarge)
            // Wraps to a second line when the four do not fit.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(s.t("الكل", "All"), kind == "") { kind = "" }
                Chip(s.t("كتب", "Books"), kind == "book") { kind = "book" }
                Chip(s.t("صوتيات", "Audio"), kind == "audio") { kind = "audio" }
                Chip(s.t("جديد", "New"), kind == "new") { kind = "new" }
            }
            val p = shown
            if (p == null && !rolling) Text(
                s.t("لا توجد كتب غير مكتملة هنا.", "No unfinished books here."), color = Bam.Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 40.dp),
            ) else AnimatedContent(p, transitionSpec = { (fadeIn(tween(90)) + scaleIn(tween(90), 0.94f)) togetherWith fadeOut(tween(60)) }, label = "pick") { x ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Cover(x?.cover, x?.title.orEmpty(), Modifier.size(150.dp, if (x?.audio == true) 150.dp else 218.dp), radius = 18.dp)
                    Text(
                        x?.title.orEmpty(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Text(
                        listOfNotNull(x?.author?.ifBlank { null }, if (x?.audio == true) s.t("كتاب صوتي", "Audiobook") else null).joinToString(" • "),
                        color = Bam.Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 1,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(s.t("كتاب آخر", "Another"), Icons.Rounded.Casino, Modifier.weight(1f), dark = false) { if (!rolling) round++ }
                PillButton(
                    if (p?.audio == true) s.t("استمع", "Listen") else s.t("اقرأه", "Read it"), if (p?.audio == true) Icons.Rounded.Headphones else Icons.AutoMirrored.Rounded.MenuBook,
                    Modifier.weight(1f),
                ) {
                    if (rolling || p == null) return@PillButton
                    onDismiss()
                    nav.navigate(if (p.audio) Routes.player(p.id) else Routes.reader(p.id))
                }
            }
        }
    }
}
