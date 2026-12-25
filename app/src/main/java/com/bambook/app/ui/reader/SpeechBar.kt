package com.bambook.app.ui.reader

import android.content.Intent
import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.bambook.app.speech.CHAPTER_END
import com.bambook.app.speech.Speech
import com.bambook.app.speech.Voice
import com.bambook.app.speech.SpeechError
import com.bambook.app.speech.SpeechState
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.tr
import com.bambook.app.ui.theme.Bam

private val SLEEP = listOf(
    Triple(0, "إيقاف المؤقت", "Off"), Triple(10, "10 دقائق", "10 min"), Triple(20, "20 دقيقة", "20 min"), Triple(30, "30 دقيقة", "30 min"), Triple(60, "ساعة", "1 hour"),
    Triple(-1, "نهاية الفصل", "End of chapter"),
)
private val RATES = listOf(0.75f, 1f, 1.15f, 1.3f, 1.5f, 1.75f, 2f)

/** Small control strip while the phone reads the open book aloud. */
@Composable
fun SpeechBar(st: SpeechState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var rates by remember { mutableStateOf(false) }
    var voices by remember { mutableStateOf(false) }
    var sleeping by remember { mutableStateOf(false) }
    if (voices) VoiceSheet { voices = false }
    // Same order in Arabic and English, like the audiobook player.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier.soft(Tone.DEEP, RoundedCornerShape(50), 10.dp).pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Box {
                Text(
                    "${st.rate}x", color = Color.White, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clip(CircleShape).clickable(onClickLabel = tr("السرعة", "Speed")) { rates = true }.padding(horizontal = 12.dp, vertical = 10.dp),
                )
                DropdownMenu(rates, { rates = false }) {
                    RATES.forEach { r -> DropdownMenuItem(text = { Text("${r}x") }, onClick = { rates = false; Speech.setRate(context, r) }) }
                }
            }
            Key(Icons.Rounded.SkipPrevious, tr("الجملة السابقة", "Previous sentence")) { Speech.previous(context) }
            Key(if (st.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (st.playing) tr("إيقاف مؤقت", "Pause") else tr("متابعة", "Play"), Bam.CoralOnDark) { Speech.toggle(context) }
            Key(Icons.Rounded.SkipNext, tr("الجملة التالية", "Next sentence")) { Speech.next(context) }
            Key(Icons.Rounded.RecordVoiceOver, tr("اختيار الصوت", "Choose the voice")) { voices = true }
            Box {
                val on = st.sleepAt != 0L
                Key(Icons.Rounded.Bedtime, tr("مؤقت النوم", "Sleep timer"), if (on) Bam.CoralOnDark else Color.White) { sleeping = true }
                DropdownMenu(sleeping, { sleeping = false }) {
                    if (st.sleepAt > 0) Text(
                        tr("المتبقي: ", "Left: ") + ((st.sleepAt - SystemClock.elapsedRealtime()) / 60_000 + 1).coerceAtLeast(1) + tr(" د", " min"), color = Bam.Coral,
                        style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                    SLEEP.forEach { (m, ar, en) ->
                        if (m != 0 || on) DropdownMenuItem(text = { Text(tr(ar, en), color = if (m < 0 && st.sleepAt == CHAPTER_END) Bam.Coral else Color.Unspecified) }, onClick = { sleeping = false; Speech.setSleep(context, m) })
                    }
                }
            }
            Key(Icons.Rounded.Close, tr("إغلاق القراءة", "Stop reading aloud")) { Speech.stop(context) }
        }
    }
}

@Composable
private fun Key(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    Box(Modifier.size(width = 41.dp, height = 44.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) { Icon(icon, label, tint = tint, modifier = Modifier.size(26.dp)) }
}

/** Shown when the phone has no voice for the book's language. */
@Composable
fun SpeechErrorDialog(error: SpeechError, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    var voices by remember { mutableStateOf(false) }
    if (voices) { VoiceSheet(onDismiss); return }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Bam.Paper,
        title = { Text(if (error == SpeechError.NO_ENGINE) s.t("لا يوجد محرك صوت", "No voice engine") else s.t("لا يوجد صوت لهذه اللغة", "No voice for this language")) },
        text = {
            Text(
                if (Voice.entries.isEmpty()) s.t("ثبّت صوتًا للغة الكتاب من إعدادات هاتفك.", "Install a voice for the book's language in your phone's settings.")
                else s.t(
                    "نزّل صوت Pickbook من زر اختيار الصوت، أو ثبّت صوتًا للغة الكتاب من إعدادات هاتفك.",
                    "Download a Pickbook voice from the voice button, or install one for the book's language in your phone's settings.",
                ),
            )
        },
        confirmButton = {
            TextButton({
                onDismiss()
                runCatching { context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) { Text(s.t("فتح الإعدادات", "Open settings")) }
        },
        dismissButton = if (Voice.entries.isEmpty()) null else ({ TextButton({ voices = true }) { Text(s.t("اختيار الصوت", "Choose the voice")) } }),
    )
}
