package com.bambook.app.ui.reader

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bambook.app.formats.HtmlUtil
import com.bambook.app.speech.Line
import com.bambook.app.speech.NaturalSpeaker
import com.bambook.app.speech.Sayings
import com.bambook.app.speech.Speech
import com.bambook.app.speech.Style
import com.bambook.app.speech.Synth
import com.bambook.app.speech.Voices
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.library.BamField
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withContext
import java.util.Locale

/** Says a few words outside a book, with the narrator's voice or the phone's. */
class Tryout(private val context: Context, scope: CoroutineScope) {
    private val speaker = NaturalSpeaker(context, scope)
    private var tts: TextToSpeech? = null
    private var ready = false
    private var waiting: String? = null

    fun say(text: String) {
        if (text.isBlank()) return
        if (Speech.state.value.playing) Speech.toggle(context)
        val arabic = HtmlUtil.looksRtl(text)
        val v = Voices.pick(arabic)
        if (v != null) speaker.speak(0, 1, Style.PLAIN, 1f, { listOf(Line(text, v, 1f, 1f, 0.2f, exact = true)) }, {}, {}, { phone(text) }) else phone(text)
    }

    private fun phone(text: String) {
        val t = tts
        if (t != null && ready) {
            t.setLanguage(if (HtmlUtil.looksRtl(text)) Locale("ar") else Locale.ENGLISH)
            t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "try")
            return
        }
        waiting = text
        if (t == null) tts = TextToSpeech(context) { st -> if (st == TextToSpeech.SUCCESS) { ready = true; waiting?.let { phone(it) } } }
    }

    fun close() { speaker.stop(); waiting = null; tts?.shutdown() }
}

@Composable
fun rememberTryout(): Tryout {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val t = remember { Tryout(context, scope) }
    DisposableEffect(Unit) { onDispose { t.close() } }
    return t
}

private val MARKS = listOf("\u064E", "\u064F", "\u0650", "\u0652", "\u0651", "\u064B", "\u064C", "\u064D")

/** How one word is said. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SayingSheet(word: String, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val tryout = rememberTryout()
    var written by remember { mutableStateOf(word) }
    val old = remember { Sayings.of(word) }
    var say by remember { mutableStateOf(TextFieldValue(old ?: word)) }
    var touched by remember { mutableStateOf(old != null) }
    LaunchedEffect(Unit) {
        Voices.load(context)
        Sayings.load(context)
        // Start from the automatic marks, so usually one mark is all there is to change.
        if (old == null && word.isNotBlank() && HtmlUtil.looksRtl(word) && Voices.tashkeel.value) {
            val guess = withContext(Synth.thread) { Synth.withTashkeel(context, word) }
            if (!touched) say = TextFieldValue(guess, TextRange(guess.length))
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(s.t("تصحيح النطق", "Pronunciation"), style = MaterialTheme.typography.headlineSmall)
            Text(
                s.t("اكتب الكلمة كما تُنطق، بالتشكيل أو بحروف أخرى. يُطبَّق ذلك في كل كتبك ولا يغيّر نصها.", "Write the word the way it sounds. It is used in all your books and never changes their text."),
                color = Bam.Muted, style = MaterialTheme.typography.bodySmall,
            )
            BamField(s.t("الكلمة كما في الكتاب", "The word as in the book"), written) { written = it }
            OutlinedTextField(
                say, { say = it; touched = true }, Modifier.fillMaxWidth(), label = { Text(s.t("طريقة نطقها", "How to say it")) }, singleLine = true, shape = RoundedCornerShape(18.dp),
                textStyle = MaterialTheme.typography.headlineSmall,
            )
            if (HtmlUtil.looksRtl(written)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MARKS.forEach { m ->
                    Box(
                        Modifier.weight(1f).soft(Tone.LIGHT, RoundedCornerShape(14.dp), 3.dp).clickable {
                            touched = true
                            val at = say.selection.end
                            say = TextFieldValue(say.text.substring(0, at) + m + say.text.substring(at), TextRange(at + m.length))
                        }.padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("ـ$m", style = MaterialTheme.typography.titleLarge) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PillButton(s.t("حفظ", "Save"), Icons.Rounded.Check, Modifier.weight(1f)) {
                    if (written.isNotBlank() && say.text.isNotBlank()) { Sayings.save(context, written, say.text); onDismiss() }
                }
                RoundButton(Icons.Rounded.PlayArrow, s.t("استماع", "Listen"), size = 48.dp) { tryout.say(say.text) }
                if (old != null) RoundButton(Icons.Rounded.Delete, s.t("حذف", "Delete"), size = 48.dp, tint = Bam.Coral) { Sayings.delete(context, word); onDismiss() }
            }
        }
    }
}

/** All corrected words; part of the voice sheet. */
@Composable
fun SayingList() {
    val s = LocalStrings.current
    val context = LocalContext.current
    val all by Sayings.all.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { Sayings.load(context) }
    open?.let { SayingSheet(it) { open = null } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(s.t("تصحيح النطق", "Pronunciation"), style = MaterialTheme.typography.titleMedium)
                Text(
                    s.t("حدد كلمة داخل الكتاب ثم اضغط «نطق»، أو أضفها هنا.", "Select a word in a book and tap Say, or add it here."), color = Bam.Muted, style = MaterialTheme.typography.bodySmall,
                )
            }
            RoundButton(Icons.Rounded.Add, s.t("إضافة نطق", "Add a pronunciation"), size = 44.dp) { open = "" }
        }
        all.entries.sortedBy { it.key }.forEach { (w, say) ->
            Row(Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(18.dp), 3.dp).clickable { open = w }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(w, Modifier.weight(1f))
                Text(say, color = Bam.Coral)
            }
        }
        Box(Modifier.size(1.dp))
    }
}
