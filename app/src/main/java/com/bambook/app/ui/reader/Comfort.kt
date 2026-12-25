package com.bambook.app.ui.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bambook.app.playback.PlayerConnection
import com.bambook.app.speech.Speech
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.ThinSlider
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.delay

/** The screen goes dark as usual this long after the last page turn. */
private const val AWAKE_MS = 10 * 60_000L

/** Volume keys arrive at the activity; the open book puts its page turning here. */
object PageKeys {
    var turn: ((next: Boolean) -> Unit)? = null

    /** False when the keys must change the volume: no open book, switched off, or something is playing. */
    fun wanted(context: Context): Boolean {
        val prefs = ReaderPrefs(context)
        if (turn == null || !prefs.volumeKeys) return false
        return !prefs.volumeKeysQuiet || !soundOn()
    }

    /** Read to me, the audiobook player or the book's own narration. */
    fun soundOn() = Speech.state.value.playing || PlayerConnection.state.value.isPlaying || ReadAlong.current?.playing?.value == true
}

@Composable
fun VolumeTurns(turn: (next: Boolean) -> Unit) {
    val now by rememberUpdatedState(turn)
    DisposableEffect(Unit) {
        val mine: (Boolean) -> Unit = { now(it) }
        PageKeys.turn = mine
        onDispose { if (PageKeys.turn === mine) PageKeys.turn = null }
    }
}

private tailrec fun Context.activity(): Activity? = this as? Activity ?: (this as? ContextWrapper)?.baseContext?.activity()

private fun Activity.bright(value: Float) { window.attributes = window.attributes.apply { screenBrightness = if (value < 0) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else value.coerceIn(0.01f, 1f) } }

/** The clock and the other icons of the phone stand on the book's page, so they follow its colour and not the app's. */
@Composable
fun PageBars(dark: Boolean) {
    val view = LocalView.current
    val bars = remember(view) { view.context.activity()?.let { WindowCompat.getInsetsController(it.window, view) } } ?: return
    val app by rememberUpdatedState(Bam.palette.dark)
    fun set(night: Boolean) { bars.isAppearanceLightStatusBars = !night; bars.isAppearanceLightNavigationBars = !night }
    LaunchedEffect(dark, app) {
        set(dark)
        // The app sets its own icons when its mode changes: have the last word.
        withFrameNanos { }
        set(dark)
    }
    DisposableEffect(bars) { onDispose { set(app) } }
}

/** Brightness and a screen that stays on, only while a book is open. */
@Composable
fun ReadingLight(host: ReaderHost) {
    val context = LocalContext.current
    val activity = remember { context.activity() } ?: return
    val prefs = remember { ReaderPrefs(context) }
    DisposableEffect(Unit) {
        activity.bright(prefs.brightness)
        onDispose { activity.bright(-1f); activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            if (prefs.keepOn && SystemClock.elapsedRealtime() - host.touchedAt < AWAKE_MS) activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            delay(3_000)
        }
    }
}

/** Brightness, screen and volume keys; part of the reading settings. */
@Composable
fun ComfortOptions() {
    val s = LocalStrings.current
    val context = LocalContext.current
    val prefs = remember { ReaderPrefs(context) }
    var light by remember { mutableFloatStateOf(prefs.brightness) }
    var keepOn by remember { mutableStateOf(prefs.keepOn) }
    var keys by remember { mutableStateOf(prefs.volumeKeys) }
    var quiet by remember { mutableStateOf(prefs.volumeKeysQuiet) }
    var spread by remember { mutableStateOf(prefs.spread) }
    var warm by remember { mutableStateOf(prefs.warm) }
    var from by remember { mutableIntStateOf(prefs.warmFrom) }
    var strength by remember { mutableFloatStateOf(prefs.warmStrength) }
    fun set(v: Float) { light = v; prefs.brightness = v; context.activity()?.bright(v) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.t("إضاءة القراءة", "Reading brightness"), Modifier.weight(1f))
            Text(if (light < 0) s.t("مثل الهاتف", "Same as the phone") else "${(light * 100).toInt()}%", color = Bam.Muted, style = MaterialTheme.typography.bodySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ThinSlider(if (light < 0) 0.5f else light, { set(it.coerceAtLeast(0.01f)) }, {}, Modifier.weight(1f))
            RoundButton(Icons.Rounded.BrightnessAuto, s.t("إضاءة الهاتف", "Phone brightness"), size = 44.dp, tone = if (light < 0) Tone.SELECTED else Tone.LIGHT) { set(-1f) }
        }
        Toggle(s.t("إبقاء الشاشة مضاءة أثناء القراءة", "Keep the screen on while reading"), keepOn) { keepOn = it; prefs.keepOn = it }
        Toggle(s.t("تقليب الصفحات بأزرار الصوت", "Turn pages with the volume keys"), keys) { keys = it; prefs.volumeKeys = it }
        if (keys) Toggle(s.t("إيقافه حين يعمل صوت في الكتاب، لضبط الصوت", "Off while the book plays sound, to set the volume"), quiet) { quiet = it; prefs.volumeKeysQuiet = it }
        Toggle(s.t("صفحتان متجاورتان في الوضع الأفقي", "Two pages side by side in landscape"), spread) { spread = it; prefs.spread = it }
        TurnPicker()
        Toggle(s.t("إضاءة دافئة ليلًا", "Warm light at night"), warm) { warm = it; prefs.warm = it }
        if (warm) {
            Text(s.t("تبدأ من الساعة، وتنتهي في السادسة صباحًا:", "Starts at, and ends at 6 in the morning:"), color = Bam.Muted, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(18, 19, 20, 21, 22).forEach { h -> Chip(s.t("${h - 12} م", "${h - 12} pm"), from == h) { from = h; prefs.warmFrom = h } }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(s.t("الدرجة", "Strength"))
                ThinSlider(strength, { strength = it; prefs.warmStrength = it }, {}, Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp))
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Bam.Coral))
    }
}

/** The same options for PDF files and comics, which have no text settings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComfortSheet(onDismiss: () -> Unit) {
    val s = LocalStrings.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(s.t("راحة القراءة", "Reading comfort"), style = MaterialTheme.typography.headlineSmall)
            ComfortOptions()
        }
    }
}

/** The volume key options again, in the app settings. */
@Composable
fun VolumeKeysSection() {
    val s = LocalStrings.current
    val context = LocalContext.current
    val prefs = remember { ReaderPrefs(context) }
    var keys by remember { mutableStateOf(prefs.volumeKeys) }
    var quiet by remember { mutableStateOf(prefs.volumeKeysQuiet) }
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(s.t("أزرار الصوت", "Volume keys"), style = MaterialTheme.typography.titleLarge)
        Text(
            s.t("في الكتب النصية، يقلّب زر رفع الصوت إلى الصفحة السابقة وزر خفضه إلى التالية.", "In text books, volume up goes to the previous page and volume down to the next."),
            color = Bam.Muted, style = MaterialTheme.typography.bodyMedium,
        )
        Toggle(s.t("تقليب الصفحات بأزرار الصوت", "Turn pages with the volume keys"), keys) { keys = it; prefs.volumeKeys = it }
        if (keys) Toggle(s.t("إيقافه حين يعمل صوت في الكتاب، لضبط الصوت", "Off while the book plays sound, to set the volume"), quiet) { quiet = it; prefs.volumeKeysQuiet = it }
    }
}


/** How pages turn: slide, a paper page, a fade, or at once. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TurnPicker() {
    val s = LocalStrings.current
    val context = LocalContext.current
    val settings = remember { (context.applicationContext as com.bambook.app.BambookApp).container.settings }
    val turn by settings.turn.collectAsState()
    Text(s.t("حركة تقليب الصفحات", "Page turn"), color = Bam.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("slide" to s.t("انزلاق", "Slide"), "page" to s.t("ورقة", "Paper"), "fade" to s.t("تلاشٍ", "Fade"), "none" to s.t("بلا حركة", "None")).forEach { (id, label) ->
            com.bambook.app.ui.components.Chip(label, turn == id) { settings.setTurn(id) }
        }
    }
}
