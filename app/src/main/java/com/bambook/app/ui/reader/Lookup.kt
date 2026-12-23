package com.bambook.app.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.bambook.app.formats.HtmlUtil
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import com.bambook.app.ui.theme.Bam

/** Meaning and translation of selected words, over the book, without leaving it. */
object Lookup {
    val text = MutableStateFlow<String?>(null)
    fun show(t: String) { text.value = t.trim().take(1500).ifBlank { null } }

    /** One sense: its part of speech and its definition. */
    data class Sense(val kind: String, val text: String)

    /** Definitions from Wiktionary; for Arabic it also tries the word without diacritics and "ال" and its prefixes. */
    suspend fun define(word: String): List<Sense> {
        val plain = word.replace(Regex("[\u064B-\u0652\u0640]"), "")
        val tries = linkedSetOf(word, plain)
        if (HtmlUtil.looksRtl(plain)) listOf("وال", "فال", "بال", "كال", "لل", "ال", "و", "ف", "ب").forEach { p ->
            if (plain.startsWith(p) && plain.length - p.length >= 2) tries += plain.removePrefix(p)
        }
        for (w in tries) {
            val found = defineOne(w)
            if (found.isNotEmpty()) return found
        }
        return emptyList()
    }

    /** Definitions from Wiktionary (written in English, for Arabic words too). Needs the internet. */
    private suspend fun defineOne(word: String): List<Sense> = withContext(Dispatchers.IO) {
        val c = URL("https://en.wiktionary.org/api/rest_v1/page/definition/" + URLEncoder.encode(word.replace(' ', '_'), "UTF-8").replace("+", "%20"))
            .openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "Pickbook/1.0 (Android ebook reader; +https://github.com/ahmedmelaik/bambook)")
        try {
            if (c.responseCode == 404) return@withContext emptyList()
            val json = JSONObject(c.inputStream.bufferedReader().readText())
            val lang = if (HtmlUtil.looksRtl(word)) "ar" else "en"
            val keys = listOf(lang) + json.keys().asSequence().filter { it != lang }.toList()
            val out = mutableListOf<Sense>()
            for (k in keys) {
                val arr = json.optJSONArray(k) ?: continue
                for (i in 0 until arr.length()) {
                    val e = arr.getJSONObject(i)
                    val defs = e.optJSONArray("definitions") ?: continue
                    for (j in 0 until defs.length()) {
                        val d = HtmlUtil.stripTags(defs.getJSONObject(j).optString("definition")).trim()
                        if (d.isNotBlank()) out += Sense(e.optString("partOfSpeech"), d)
                        if (out.size >= 6) return@withContext out
                    }
                }
                if (out.isNotEmpty()) break
            }
            out
        } finally { c.disconnect() }
    }

    /** Translates on the phone; the first time per language it downloads the language file. */
    suspend fun translate(text: String, onDownloading: () -> Unit): String {
        val rtl = HtmlUtil.looksRtl(text)
        val opts = TranslatorOptions.Builder()
            .setSourceLanguage(if (rtl) TranslateLanguage.ARABIC else TranslateLanguage.ENGLISH)
            .setTargetLanguage(if (rtl) TranslateLanguage.ENGLISH else TranslateLanguage.ARABIC).build()
        val tr = Translation.getClient(opts)
        try {
            val models = com.google.mlkit.common.model.RemoteModelManager.getInstance()
            val target = com.google.mlkit.nl.translate.TranslateRemoteModel.Builder(if (rtl) TranslateLanguage.ENGLISH else TranslateLanguage.ARABIC).build()
            val source = com.google.mlkit.nl.translate.TranslateRemoteModel.Builder(if (rtl) TranslateLanguage.ARABIC else TranslateLanguage.ENGLISH).build()
            if (!models.isModelDownloaded(target).await() || !models.isModelDownloaded(source).await()) onDownloading()
            tr.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
            return tr.translate(text).await()
        } finally { tr.close() }
    }
}

/** The sheet, shown wherever [Lookup.show] is called. Lives once at the root of the app. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LookupHost() {
    val text by Lookup.text.collectAsState()
    val t = text ?: return
    val s = LocalStrings.current
    val context = LocalContext.current
    val word = remember(t) { t.split(Regex("\\s+")).take(3).joinToString(" ").trim { !it.isLetterOrDigit() } }
    val short = remember(t) { t.split(Regex("\\s+")).size <= 3 }
    var translation by remember(t) { mutableStateOf<String?>(null) }
    var downloading by remember(t) { mutableStateOf(false) }
    var trFailed by remember(t) { mutableStateOf(false) }
    var senses by remember(t) { mutableStateOf<List<Lookup.Sense>?>(null) }
    var defFailed by remember(t) { mutableStateOf(false) }
    LaunchedEffect(t) {
        runCatching { Lookup.translate(t) { downloading = true } }.onSuccess { translation = it }.onFailure { trFailed = true }
        downloading = false
    }
    LaunchedEffect(t) { if (short) runCatching { Lookup.define(word) }.onSuccess { senses = it }.onFailure { defFailed = true } }
    val rtl = HtmlUtil.looksRtl(t)
    ModalBottomSheet(onDismissRequest = { Lookup.text.value = null }, containerColor = Bam.Paper) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 620.dp).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                t.take(300), style = (if (short) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyLarge).copy(textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr),
                fontWeight = if (short) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.fillMaxWidth(),
            )
            Section(Icons.Rounded.Translate, s.t("الترجمة", "Translation")) {
                when {
                    translation != null -> Text(translation!!, style = MaterialTheme.typography.titleMedium.copy(textDirection = if (rtl) TextDirection.Ltr else TextDirection.Rtl), modifier = Modifier.fillMaxWidth())
                    trFailed -> Text(s.t("تعذّرت الترجمة. تحتاج أول مرة إلى الإنترنت لتنزيل ملف اللغة.", "Could not translate. The first time needs the internet to download the language file."), color = Bam.Muted)
                    else -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = Bam.Coral, strokeWidth = 2.dp)
                        Text(
                            if (downloading) s.t("تنزيل ملف اللغة مرة واحدة (نحو ٣٠ م.ب)، ثم تعمل الترجمة بلا إنترنت…", "Downloading the language file once (about 30 MB); then it works offline…")
                            else s.t("تترجم…", "Translating…"),
                            color = Bam.Muted, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            if (short) Section(Icons.AutoMirrored.Rounded.MenuBook, s.t("المعنى", "Meaning")) {
                val list = senses
                when {
                    list != null && list.isNotEmpty() -> list.forEach { d ->
                        Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                            if (d.kind.isNotBlank()) Text(d.kind, color = Bam.Coral, style = MaterialTheme.typography.labelMedium)
                            Text(d.text, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr), modifier = Modifier.fillMaxWidth())
                        }
                    }
                    list != null || defFailed -> Text(
                        if (defFailed) s.t("يحتاج المعنى إلى الإنترنت.", "The meaning needs the internet.") else s.t("لا يوجد معنى في ويكاموس.", "No meaning in Wiktionary."),
                        color = Bam.Muted,
                    )
                    else -> CircularProgressIndicator(Modifier.size(20.dp), color = Bam.Coral, strokeWidth = 2.dp)
                }
                if (list?.isNotEmpty() == true) Text(s.t("المعاني من ويكاموس، بالإنجليزية.", "Meanings from Wiktionary."), color = Bam.Muted, style = MaterialTheme.typography.labelSmall)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(s.t("المعاني", "Almaany"), Icons.Rounded.OpenInNew, dark = false) { openDictionary(context, t) }
                PillButton("Google Translate", Icons.Rounded.OpenInNew, dark = false) { openTranslate(context, t) }
            }
        }
    }
}

@Composable
private fun Section(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(22.dp), 4.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = Bam.Coral, modifier = Modifier.size(20.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        content()
    }
}
