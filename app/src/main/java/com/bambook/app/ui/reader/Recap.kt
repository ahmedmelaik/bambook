package com.bambook.app.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.bambook.app.formats.ChapterText
import com.bambook.app.speech.Dialogue
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam
import java.io.File

/** What the reader saw last: [days] since then (0 when asked by hand), the last sentences, and who speaks in this chapter. */
class Recap(val days: Int, val chapter: String, val lines: List<String>, val people: List<String>)

/** Gone this long, a returning reader is shown a [Recap]. */
const val RECAP_AFTER_MS = 3 * 86_400_000L

/** The sentences just before [share] of chapter [ch]; the chapter before adds some when this one has just begun. */
fun recapOf(files: List<File>, ch: Int, share: Float, title: String, days: Int): Recap? {
    fun lines(i: Int) = ChapterText.withBreaks(files[i].readText()).let { (t, b) -> t.length to ChapterText.sentences(t, b) }
    val (length, here) = lines(ch)
    val at = (share.coerceIn(0f, 1f) * length).toInt()
    var before = here.filter { it.start < at }.takeLast(6)
    var said = here.filter { it.start < at }
    if (before.size < 4 && ch > 0) {
        val prev = lines(ch - 1).second
        before = (prev.takeLast(6 - before.size) + before)
        said = prev + said
    }
    val people = runCatching { Dialogue.people(said).sortedByDescending { it.count }.take(6).map { it.label } }.getOrDefault(emptyList())
    // Very short pieces ("1", "* * *") say nothing.
    val shown = before.map { it.text.trim() }.filter { it.count { c -> c.isLetter() } > 3 }.takeLast(5)
    if (shown.isEmpty()) return null
    return Recap(days, title, shown, people)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecapSheet(r: Recap, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(s.t("أين توقفت؟", "Where were you?"), style = MaterialTheme.typography.headlineSmall)
            Text(
                (if (r.days > 0) s.t("آخر قراءة قبل ${r.days} ${if (r.days in 3..10) "أيام" else "يومًا"} • ", "Last read ${r.days} days ago • ") else "") + r.chapter,
                color = Bam.Muted, style = MaterialTheme.typography.bodyMedium,
            )
            Column(Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(22.dp), 4.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.t("آخر ما قرأته تقريبًا", "About the last thing you read"), color = Bam.Coral, style = MaterialTheme.typography.labelLarge)
                r.lines.forEachIndexed { i, l ->
                    Text(
                        l, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content), modifier = Modifier.fillMaxWidth(),
                        color = if (i == r.lines.lastIndex) Bam.Ink else Bam.Ink.copy(alpha = 0.7f),
                    )
                }
            }
            if (r.people.isNotEmpty()) {
                Text(s.t("من يتحدث في هذا الجزء", "Who speaks in this part"), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { r.people.forEach { Chip(it, false) {} } }
            }
            PillButton(s.t("تابع القراءة", "Read on"), Icons.AutoMirrored.Rounded.MenuBook, Modifier.fillMaxWidth(), onClick = onDismiss)
        }
    }
}
