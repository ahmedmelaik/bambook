package com.bambook.app.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bambook.app.speech.Cast
import com.bambook.app.speech.Dialogue
import com.bambook.app.speech.Person
import com.bambook.app.speech.Role
import com.bambook.app.speech.Speech
import com.bambook.app.speech.SpeechBook
import com.bambook.app.speech.Voice
import com.bambook.app.speech.VoiceState
import com.bambook.app.speech.Voices
import com.bambook.app.speech.Who
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.library.BamField
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Who speaks in [book], with which voice, and who says the current sentence. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CastSheet(book: SpeechBook, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val st by Speech.state.collectAsStateWithLifecycle()
    val states by Voices.states.collectAsStateWithLifecycle()
    var cast by remember { mutableStateOf(Cast.load(context, book.file)) }
    var found by remember { mutableStateOf<List<Person>?>(null) }
    var name by remember { mutableStateOf("") }
    fun keep(c: Cast) { cast = c; Cast.save(context, book.file, c) }

    LaunchedEffect(Unit) {
        // Pausing keeps the sentence below from running away.
        if (st.playing) Speech.toggle(context)
        found = withContext(Dispatchers.Default) {
            (0 until book.chapters).flatMap { c -> runCatching { Dialogue.people(book.sentences(c)) }.getOrDefault(emptyList()) }.groupBy { it.key }
                .map { (k, all) -> Person(k, all.first().label, all.groupBy { it.who }.maxBy { (_, v) -> v.sumOf { it.count } }.key, all.sumOf { it.count }) }
                .sortedByDescending { it.count }.take(40)
        }
    }
    val people = found.orEmpty().filter { it.count > 1 || it.key in cast.roles || found.orEmpty().size < 8 }
    val shown = people + cast.roles.filterKeys { k -> people.none { it.key == k } }.map { (k, r) -> Person(k, r.label, r.who, 0) }
    val line = st.sentence

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(s.t("شخصيات الكتاب", "Characters"), style = MaterialTheme.typography.headlineSmall)
            if (line != null) {
                Text(s.t("من يقول هذه الجملة؟", "Who says this sentence?"), style = MaterialTheme.typography.titleMedium)
                Text(line.text, color = Bam.Muted, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content), maxLines = 4, modifier = Modifier.fillMaxWidth())
                val place = Cast.place(st.chapter, line)
                val fix = cast.fixes[place]
                fun set(v: String?) = keep(cast.copy(fixes = if (v == null) cast.fixes - place else cast.fixes + (place to v)))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(s.t("تلقائي", "Automatic"), fix == null) { set(null) }
                    Chip(s.t("الراوي", "Narrator"), fix == Cast.NARRATOR) { set(Cast.NARRATOR) }
                    Chip(s.t("رجل", "A man"), fix == Cast.MAN) { set(Cast.MAN) }
                    Chip(s.t("امرأة", "A woman"), fix == Cast.WOMAN) { set(Cast.WOMAN) }
                    shown.forEach { p ->
                        Chip(p.label, fix == p.key) {
                            // The name must be known to the book, so its gender and voice are found again.
                            val c = if (p.key in cast.roles) cast else cast.copy(roles = cast.roles + (p.key to Role(p.label, p.who, null, 0)))
                            keep(c.copy(fixes = c.fixes + (place to p.key)))
                        }
                    }
                }
            }
            Text(s.t("أصوات الشخصيات", "Voices of the characters"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
            if (found == null) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Bam.Coral, trackColor = Bam.Stroke)
            else if (shown.isEmpty()) Text(
                s.t("لم يعثر Pickbook على أسماء متحدثين. أضف اسمًا كما يظهر في الكتاب.", "Pickbook found no speakers' names. Add a name as it appears in the book."), color = Bam.Muted, style = MaterialTheme.typography.bodyMedium,
            )
            shown.forEach { p ->
                val role = cast.roles[p.key] ?: Role(p.label, p.who, null, 0)
                fun set(r: Role) = keep(cast.copy(roles = cast.roles + (p.key to r)))
                val arabic = Voices.isArabic(p.label, true)
                Column(Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(22.dp), 4.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (p.count > 0) Text(s.t("مرات الحديث: ${p.count}", "Speaks ${p.count} times"), color = Bam.Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip(s.t("تلقائي", "Automatic"), role.voice == null && role.tone == 0) { set(role.copy(voice = null, tone = 0)) }
                        Voice.entries.filter { it.arabic == arabic && states[it] == VoiceState.Ready }.forEach { v ->
                            val label = s.t(v.ar, v.en).substringBefore(" •")
                            Chip(label, role.voice == v && role.tone == 0) { set(role.copy(voice = v, tone = 0)) }
                            if (v.shift) {
                                Chip(s.t("$label أعمق", "$label deeper"), role.voice == v && role.tone < 0) { set(role.copy(voice = v, tone = -1)) }
                                Chip(s.t("$label أعلى", "$label higher"), role.voice == v && role.tone > 0) { set(role.copy(voice = v, tone = 1)) }
                            }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) { BamField(s.t("إضافة اسم شخصية", "Add a character's name"), name) { name = it } }
                RoundButton(Icons.Rounded.PersonAdd, s.t("إضافة", "Add"), size = 48.dp) {
                    val k = Dialogue.key(name)
                    if (k.isNotEmpty()) { keep(cast.copy(roles = cast.roles + (k to Role(name.trim(), Who.SOMEONE, null, 0)))); name = "" }
                }
            }
        }
    }
}
