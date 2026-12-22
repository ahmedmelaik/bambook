package com.bambook.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.bambook.app.data.SavedWord
import com.bambook.app.data.Words
import com.bambook.app.ui.components.EmptyState
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.reader.openDictionary
import com.bambook.app.ui.reader.openTranslate
import com.bambook.app.ui.theme.Bam

/** Every word looked up while reading, and cards to practise them. */
@Composable
fun WordsScreen(nav: NavController) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val all by Words.all.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<SavedWord?>(null) }
    var practise by remember { mutableStateOf<List<SavedWord>?>(null) }
    LaunchedEffect(Unit) { Words.load(context) }
    practise?.let { deck -> Practice(deck) { practise = null }; return }

    val due = all.filter { it.due <= System.currentTimeMillis() }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 60.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, s.t("رجوع", "Back")) { nav.popBackStack() }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(s.t("كلماتي", "My words"), style = MaterialTheme.typography.headlineMedium)
                    Text(s.t("الكلمات: ${all.size} • المحفوظة: ${all.count { it.known }}", "Words: ${all.size} • learned: ${all.count { it.known }}"), color = Bam.Muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (all.isEmpty()) item {
            EmptyState(
                Icons.Rounded.Spellcheck, s.t("لا توجد كلمات بعد", "No words yet"),
                s.t("حدد كلمة داخل كتاب ثم اضغط «معنى» أو «ترجمة»، وستُحفظ هنا للمراجعة.", "Select a word in a book and tap Define or Translate. It is kept here to practise."),
            )
        } else item {
            PillButton(
                if (due.isEmpty()) s.t("مراجعة الكل", "Practise all") else s.t("مراجعة اليوم (${due.size})", "Practise today (${due.size})"), Icons.Rounded.School, Modifier.fillMaxWidth(), dark = due.isNotEmpty(),
            ) { practise = due.ifEmpty { all }.shuffled().take(30) }
        }
        items(all, key = { "${it.at}${it.word}" }) { w ->
            Column(Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(22.dp), 4.dp).clickable { open = w }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(w.word, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (w.meaning.isNotBlank()) Text(w.meaning, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
                if (w.sentence.isNotBlank()) Text(
                    w.sentence, color = Bam.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
                Text(
                    w.book + if (w.known) s.t(" • محفوظة ✓", " • learned ✓") else "", color = Bam.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
    open?.let { w -> WordSheet(w) { open = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WordSheet(w: SavedWord, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    var meaning by remember(w.at) { mutableStateOf(w.meaning) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(w.word, style = MaterialTheme.typography.headlineSmall)
            if (w.sentence.isNotBlank()) Text(w.sentence, color = Bam.Muted, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content), modifier = Modifier.fillMaxWidth())
            BamField(s.t("المعنى بكلماتك", "The meaning in your words"), meaning) { meaning = it }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PillButton(s.t("حفظ", "Save"), Icons.Rounded.Check, Modifier.weight(1f)) { Words.update(context, w.copy(meaning = meaning.trim())); onDismiss() }
                RoundButton(Icons.AutoMirrored.Rounded.MenuBook, s.t("معنى", "Define"), size = 48.dp) { openDictionary(context, w.word) }
                RoundButton(Icons.Rounded.Translate, s.t("ترجمة", "Translate"), size = 48.dp) { openTranslate(context, w.word, s.lang) }
                RoundButton(Icons.Rounded.Delete, s.t("حذف", "Delete"), size = 48.dp, tint = Bam.Coral) { Words.delete(context, w); onDismiss() }
            }
        }
    }
}

/** One card after another: the word first, then its sentence and meaning. */
@Composable
private fun Practice(deck: List<SavedWord>, onDone: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    var at by remember { mutableIntStateOf(0) }
    var right by remember { mutableIntStateOf(0) }
    var shown by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(onBack = onDone)
    val w = deck.getOrNull(at)
    fun answer(ok: Boolean) {
        // The meaning may have been written since the deck was made.
        val fresh = Words.all.value.firstOrNull { it.at == w!!.at && it.word == w.word }
        if (fresh != null) Words.update(context, fresh.answered(ok, System.currentTimeMillis()))
        if (ok) right++
        shown = false
        at++
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.Rounded.Close, s.t("إغلاق", "Close"), onClick = onDone)
            Text(if (w == null) s.t("انتهت المراجعة", "All done") else "${at + 1} / ${deck.size}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 14.dp))
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).soft(Tone.CARD, RoundedCornerShape(34.dp), 8.dp).verticalScroll(rememberScrollState()).heightIn(min = 320.dp).padding(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            if (w == null) {
                Text("$right / ${deck.size}", style = MaterialTheme.typography.displayMedium, color = Bam.Coral)
                Text(s.t("كلمات عرفتها. ستعود البقية قريبًا.", "words you knew. The others come back soon."), color = Bam.Muted, textAlign = TextAlign.Center)
            } else {
                Text(w.word, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                if (shown) {
                    if (w.meaning.isNotBlank()) Text(w.meaning, style = MaterialTheme.typography.titleLarge, color = Bam.Coral, textAlign = TextAlign.Center)
                    if (w.sentence.isNotBlank()) Text(w.sentence, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content), textAlign = TextAlign.Center)
                    if (w.book.isNotBlank()) Text(w.book, color = Bam.Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        RoundButton(Icons.AutoMirrored.Rounded.MenuBook, s.t("معنى", "Define"), size = 48.dp) { openDictionary(context, w.word) }
                        RoundButton(Icons.Rounded.Translate, s.t("ترجمة", "Translate"), size = 48.dp) { openTranslate(context, w.word, s.lang) }
                    }
                }
            }
        }
        when {
            w == null -> PillButton(s.t("تم", "Done"), Icons.Rounded.Check, Modifier.fillMaxWidth(), onClick = onDone)
            !shown -> PillButton(s.t("إظهار الجواب", "Show the answer"), Icons.Rounded.Visibility, Modifier.fillMaxWidth()) { shown = true }
            else -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(s.t("لم أعرفها", "I didn't know"), Icons.Rounded.Close, Modifier.weight(1f), dark = false) { answer(false) }
                PillButton(s.t("أعرفها", "I knew it"), Icons.Rounded.Check, Modifier.weight(1f)) { answer(true) }
            }
        }
    }
}
