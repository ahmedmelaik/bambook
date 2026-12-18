package com.bambook.app.ui.reader

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.bambook.app.formats.Sentence
import com.bambook.app.speech.NaturalSpeaker
import com.bambook.app.speech.Speech
import com.bambook.app.speech.Synth
import com.bambook.app.speech.Voice
import com.bambook.app.speech.VoiceState
import com.bambook.app.speech.Voices
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.launch

private const val SAMPLE_AR = "كان البحر هادئا على غير عادته في تلك الليلة، والمنارة تدير ضوءها ببطء كأنها تعد الثواني."
private const val SAMPLE_EN = "The sea was unusually calm that night, and the lighthouse turned its beam slowly."

/** Download, try and switch the natural voices of "Read to me". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceSheet(onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val app = (context.applicationContext as BambookApp).container.appScope
    val scope = rememberCoroutineScope()
    val states by Voices.states.collectAsStateWithLifecycle()
    val on by Voices.on.collectAsStateWithLifecycle()
    val tashkeel by Voices.tashkeel.collectAsStateWithLifecycle()
    val slow by Voices.slow.collectAsStateWithLifecycle()
    val speaker = remember { NaturalSpeaker(context.applicationContext, scope) }
    var trying by remember { mutableStateOf<Voice?>(null) }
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
            Option(
                s.t("أصوات Bambook الطبيعية", "Bambook's natural voices"),
                s.t("تعمل على هاتفك بلا إنترنت بعد التنزيل. عند إيقافها يُستخدم صوت الهاتف.", "They run on your phone, offline once downloaded. When off, the phone's voice is used."), on,
            ) { Voices.setOn(context, it) }
            Voice.entries.forEach { v ->
                VoiceRow(
                    v, states[v] ?: VoiceState.Missing, trying == v, slow == v,
                    onDownload = { app.launch { Voices.download(context.applicationContext, v) } },
                    onTry = {
                        if (trying == v) { speaker.stop(); trying = null } else {
                            if (Speech.state.value.playing) Speech.toggle(context)
                            trying = v
                            val text = if (v.arabic) SAMPLE_AR else SAMPLE_EN
                            speaker.speak(listOf(Sentence(0, text.length, text)), 0, 1, { v }, Speech.state.value.rate, {}, { trying = null }, {
                                trying = null
                                Voices.broken = true
                                Toast.makeText(context, s.t("تعذّر تشغيل هذا الصوت على هاتفك، سيُستخدم صوت الهاتف", "This voice cannot run on your phone; the phone's voice is used"), Toast.LENGTH_LONG).show()
                            })
                        }
                    },
                    onDelete = { speaker.stop(); trying = null; app.launch { Voices.delete(context.applicationContext, v) } },
                )
            }
            Option(
                s.t("التشكيل الآلي", "Automatic vowel marks"),
                s.t("يضيف التشكيل قبل النطق ليكون أوضح، وقد يخطئ أحيانًا. لا يغيّر نص الكتاب.", "Adds Arabic vowel marks before speaking. It can make mistakes, and never changes the book's text."), tashkeel,
            ) { Voices.setTashkeel(context, it) }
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
private fun VoiceRow(v: Voice, st: VoiceState, playing: Boolean, slow: Boolean, onDownload: () -> Unit, onTry: () -> Unit, onDelete: () -> Unit) {
    val s = LocalStrings.current
    val size = "${v.bytes / 1_000_000}"
    Column(Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(22.dp), 4.dp).padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(s.t(v.ar, v.en), style = MaterialTheme.typography.titleSmall)
                Text(
                    when (st) {
                        VoiceState.Missing -> s.t("$size م.ب", "$size MB") + if (v == Voice.RYAN_LIGHT) s.t(" • للهواتف الأبطأ", " • for slower phones") else ""
                        is VoiceState.Loading -> if (st.unpacking) s.t("جارٍ التجهيز…", "Getting it ready…") else s.t("جارٍ التنزيل ${(st.part * 100).toInt()}%، أبقِ التطبيق مفتوحًا", "Downloading ${(st.part * 100).toInt()}%, keep the app open")
                        VoiceState.Ready -> if (slow) s.t("بطيء على هاتفك، جرّب النسخة الخفيفة", "Slow on your phone, try the light one") else s.t("جاهز", "Ready")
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
