package com.bambook.app.ui.reader

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bambook.app.BambookApp
import com.bambook.app.speech.ExportSection
import com.bambook.app.speech.Line
import com.bambook.app.speech.NaturalSpeaker
import com.bambook.app.speech.Speech
import com.bambook.app.speech.Style
import com.bambook.app.speech.Synth
import com.bambook.app.speech.Voice
import com.bambook.app.speech.VoiceState
import com.bambook.app.speech.Voices
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.launch

private const val SAMPLE_AR = "كان البحر هادئا على غير عادته في تلك الليلة، والمنارة تدير ضوءها ببطء كأنها تعد الثواني."
private const val SAMPLE_EN = "The sea was unusually calm that night, and the lighthouse turned its beam slowly."

/** Download, try and switch the natural voices of "Read to me". */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VoiceSheet(onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val app = (context.applicationContext as BambookApp).container.appScope
    val scope = rememberCoroutineScope()
    val states by Voices.states.collectAsStateWithLifecycle()
    val on by Voices.on.collectAsStateWithLifecycle()
    val tashkeel by Voices.tashkeel.collectAsStateWithLifecycle()
    val style by Voices.style.collectAsStateWithLifecycle()
    val chosen by Voices.chosen.collectAsStateWithLifecycle()
    val slow by Voices.slow.collectAsStateWithLifecycle()
    val speaker = remember { NaturalSpeaker(context.applicationContext, scope) }
    var trying by remember { mutableStateOf<Voice?>(null) }
    /** False in the store edition, which reads with the phone's voice only. */
    val own = Voice.entries.isNotEmpty()
    var casting by remember { mutableStateOf(false) }
    if (casting) Speech.book?.let { b -> CastSheet(b) { casting = false } }
    LaunchedEffect(Unit) { Voices.load(context) }
    DisposableEffect(Unit) {
        onDispose {
            speaker.stop()
            // Keep the models only while a book is being read aloud.
            if (Speech.state.value.bookId <= 0) app.launch { Synth.release() }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(s.t("صوت القراءة", "Reading voice"), style = MaterialTheme.typography.headlineSmall)
            Text(s.t("أسلوب القراءة", "Reading style"), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(s.t("عادي", "Plain"), style == Style.PLAIN) { Voices.setStyle(context, Style.PLAIN) }
                Chip(s.t("سرد", "Story"), style == Style.STORY) { Voices.setStyle(context, Style.STORY) }
                Chip(s.t("محادثة", "Chat"), style == Style.CHAT) { Voices.setStyle(context, Style.CHAT) }
                Chip(s.t("شخصيات", "Characters"), style == Style.CHARACTERS) { Voices.setStyle(context, Style.CHARACTERS) }
            }
            Text(
                when (style) {
                    Style.PLAIN -> s.t("قراءة متوازنة بسرعة معتدلة.", "Even reading at a normal pace.")
                    Style.STORY -> s.t("أهدأ وأبطأ، مع وقفات أطول بين الجمل.", "Calmer and slower, with longer pauses.")
                    Style.CHAT -> s.t("أسرع وأكثر حيوية، مع وقفات قصيرة.", "Faster and livelier, with short pauses.")
                    Style.CHARACTERS -> s.t(
                        "يُقرأ الحوار بأصوات مختلفة. يعرف Pickbook الحوار من علامات التنصيص أو الشرطة، والمتحدث من كلمات مثل «قال» و«قالت»، وقد يخطئ." + if (own) " نزّل صوتًا رجاليًا وآخر نسائيًا لأفضل نتيجة." else "",
                        "Dialogue is read in different voices. Pickbook finds it by quotation marks or dashes, and the speaker by words like \"he said\", so it can be wrong." + if (own) " Download a man's and a woman's voice for the best result." else "",
                    )
                },
                color = Bam.Muted, style = MaterialTheme.typography.bodySmall,
            )
            val book = Speech.book
            if (own && style == Style.CHARACTERS && book != null) PillButton(s.t("شخصيات الكتاب", "Characters of the book"), Icons.Rounded.Groups, dark = false) { casting = true }
            SayingList()
            if (own) Option(
                s.t("أصوات Pickbook الطبيعية", "Pickbook's natural voices"),
                s.t("تعمل على هاتفك بلا إنترنت بعد التنزيل. عند إيقافها يُستخدم صوت الهاتف.", "They run on your phone, offline once downloaded. When off, the phone's voice is used."), on,
            ) { Voices.setOn(context, it) }
            Voice.entries.forEach { v ->
                // [chosen] and [states] are read above, so this follows them.
                val narrator = (chosen[v.arabic]?.takeIf { states[it] == VoiceState.Ready } ?: Voice.entries.firstOrNull { it.arabic == v.arabic && states[it] == VoiceState.Ready }) == v
                VoiceRow(
                    v, states[v] ?: VoiceState.Missing, narrator, trying == v, slow == v,
                    onChoose = { Voices.choose(context, v) },
                    onDownload = { app.launch { Voices.download(context.applicationContext, v) } },
                    onTry = {
                        if (trying == v) { speaker.stop(); trying = null } else {
                            if (Speech.state.value.playing) Speech.toggle(context)
                            trying = v
                            val text = if (v.arabic) SAMPLE_AR else SAMPLE_EN
                            val tone = style
                            speaker.speak(0, 1, tone, Speech.state.value.rate, { listOf(Line(text, v, tone.speed, 1f, tone.gap)) }, {}, { trying = null }, {
                                trying = null
                                Voices.broken = true
                                Toast.makeText(context, s.t("تعذّر تشغيل هذا الصوت على هاتفك، سيُستخدم صوت الهاتف", "This voice cannot run on your phone; the phone's voice is used"), Toast.LENGTH_LONG).show()
                            })
                        }
                    },
                    onDelete = { speaker.stop(); trying = null; app.launch { Voices.delete(context.applicationContext, v) } },
                )
            }
            if (Voice.entries.any { it.arabic }) Option(
                s.t("التشكيل الآلي", "Automatic vowel marks"),
                s.t("يضيف التشكيل قبل النطق ليكون أوضح، وقد يخطئ أحيانًا. لا يغيّر نص الكتاب.", "Adds Arabic vowel marks before speaking. It can make mistakes, and never changes the book's text."), tashkeel,
            ) { Voices.setTashkeel(context, it) }
            ExportSection()
            if (own) Text(
                s.t("مصادر الأصوات: ", "Voice sources: ") + Voice.entries.mapNotNull { v -> v.credit.ifEmpty { null } }.joinToString(" • "),
                color = Bam.Muted, style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun Option(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(sub, color = Bam.Muted, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Bam.Coral))
    }
}

@Composable
private fun VoiceRow(v: Voice, st: VoiceState, narrator: Boolean, playing: Boolean, slow: Boolean, onChoose: () -> Unit, onDownload: () -> Unit, onTry: () -> Unit, onDelete: () -> Unit) {
    val s = LocalStrings.current
    val size = "${v.bytes / 1_000_000}"
    Column(Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(22.dp), 4.dp).clickable(enabled = st == VoiceState.Ready && !narrator, onClick = onChoose).padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(s.t(v.ar, v.en), style = MaterialTheme.typography.titleSmall)
                Text(
                    when (st) {
                        VoiceState.Missing -> s.t("$size م.ب", "$size MB") + if (v.light) s.t(" • للهواتف الأبطأ", " • for slower phones") else ""
                        is VoiceState.Loading -> if (st.unpacking) s.t("جارٍ التجهيز…", "Getting it ready…") else s.t("جارٍ التنزيل ${(st.part * 100).toInt()}%، أبقِ التطبيق مفتوحًا", "Downloading ${(st.part * 100).toInt()}%, keep the app open")
                        VoiceState.Ready -> if (slow) s.t("بطيء على هاتفك، جرّب النسخة الخفيفة", "Slow on your phone, try the light one") else if (narrator) s.t("الراوي ✓", "Narrator ✓") else s.t("جاهز، اضغط ليكون الراوي", "Ready, tap to make it the narrator")
                        VoiceState.Failed -> s.t("تعذّر التنزيل. تحقق من الاتصال والمساحة ثم أعد المحاولة", "Download failed. Check the connection and free space, then try again")
                    },
                    color = if (st == VoiceState.Failed || slow && st == VoiceState.Ready) Bam.Coral else Bam.Muted, style = MaterialTheme.typography.bodySmall,
                )
            }
            when (st) {
                VoiceState.Missing, VoiceState.Failed -> RoundButton(Icons.Rounded.Download, s.t("تنزيل ${v.ar}", "Download ${v.en}"), tone = Tone.HOT, onClick = onDownload)
                VoiceState.Ready -> {
                    RoundButton(if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, s.t("تجربة ${v.ar}", "Try ${v.en}"), onClick = onTry)
                    RoundButton(Icons.Rounded.Delete, s.t("حذف ${v.ar}", "Delete ${v.en}"), tint = Bam.Muted, onClick = onDelete)
                }
                is VoiceState.Loading -> Unit
            }
        }
        if (st is VoiceState.Loading) {
            val m = Modifier.fillMaxWidth().padding(top = 8.dp, end = 6.dp)
            if (st.unpacking) LinearProgressIndicator(m, color = Bam.Coral, trackColor = Bam.Stroke) else LinearProgressIndicator({ st.part }, m, color = Bam.Coral, trackColor = Bam.Stroke)
        }
    }
}
