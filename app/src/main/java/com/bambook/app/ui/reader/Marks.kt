package com.bambook.app.ui.reader

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bambook.app.data.Highlight
import com.bambook.app.formats.HtmlUtil
import com.bambook.app.formats.Wording
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.library.BamField
import com.bambook.app.ui.theme.Bam

/** Marker colours; a highlight stores the index. */
val MARK_COLORS = listOf(Color(0xFFF6CF5B), Color(0xFFF2936F), Color(0xFF86C29A), Color(0xFF8DB7E8))

/** Text the reader just selected; [middle] is its height on the screen, 0 at the top and 1 at the bottom. */
data class Selected(val text: String, val start: Int, val end: Int, val middle: Float)

fun copyText(context: Context, text: String) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Pickbook", text))
}

fun shareText(context: Context, text: String) {
    runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)) }
}

/** Opens the word in the Almaany dictionary, in the browser. */
fun openDictionary(context: Context, text: String) {
    val word = text.trim().split(Regex("\\s+")).take(3).joinToString(" ").trim { !it.isLetterOrDigit() }
    val pair = if (HtmlUtil.looksRtl(word)) "ar/dict/ar-ar" else "en/dict/ar-en"
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.almaany.com/$pair/${Uri.encode(word)}/"))) }
}

/** Google Translate when it is installed (it opens over the book), else its web page. */
fun openTranslate(context: Context, text: String, app: com.bambook.app.ui.i18n.AppLang) {
    val translate = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain").setPackage("com.google.android.apps.translate")
        .putExtra(Intent.EXTRA_PROCESS_TEXT, text).putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
    if (runCatching { context.startActivity(translate) }.isSuccess) return
    val to = Lookup.target(if (HtmlUtil.looksRtl(text)) "ar" else "en", app)
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://translate.google.com/?sl=auto&tl=$to&op=translate&text=${Uri.encode(text.take(1500))}"))) }
}

/** Floating bar for selected text: marker colours on top, what to do with the words below. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectionBar(text: String, onColor: (Int) -> Unit, onNote: () -> Unit, onDone: () -> Unit, onLookUp: () -> Unit, onSay: () -> Unit, onShare: () -> Unit, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(
        modifier.padding(14.dp).soft(Tone.DEEP, RoundedCornerShape(28.dp), 12.dp).pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            MARK_COLORS.forEachIndexed { i, c ->
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(c).clickable(onClickLabel = s.t("تظليل", "Highlight")) { onColor(i) },
                )
            }
        }
        FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally)) {
            BarItem(Icons.Rounded.EditNote, s.t("ملاحظة", "Note"), onNote)
            BarItem(Icons.AutoMirrored.Rounded.MenuBook, s.t("معنى", "Define")) { onLookUp(); Lookup.show(text); onDone() }
            BarItem(Icons.Rounded.Translate, s.t("ترجمة", "Translate")) { onLookUp(); Lookup.show(text); onDone() }
            if (Wording.count(text) in 1..4) BarItem(Icons.Rounded.RecordVoiceOver, s.t("نطق", "Say"), onSay)
            BarItem(Icons.Rounded.ContentCopy, s.t("نسخ", "Copy")) { copyText(context, text); onDone() }
            BarItem(Icons.Rounded.Share, s.t("مشاركة", "Share"), onShare)
        }
    }
}

@Composable
private fun BarItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        Text(label, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
    }
}

/** A highlight opened for its colour and note. Notes on PDF pages have no quote and no colour. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HighlightSheet(h: Highlight, bookTitle: String, author: String, cover: String?, onSave: (Highlight) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var note by remember(h.id) { mutableStateOf(h.note) }
    var color by remember(h.id) { mutableIntStateOf(h.color) }
    var picture by remember { mutableStateOf(false) }
    if (picture) { QuoteImageSheet(Quote(h.quote, bookTitle, author, cover), onText = { shareText(context, h.asText(bookTitle, note)) }) { picture = false }; return }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (h.quote.isNotBlank()) {
                QuoteText(h.copy(color = color), maxLines = 6)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    MARK_COLORS.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(38.dp).clip(CircleShape).background(c).border(if (i == color) 3.dp else 0.dp, if (i == color) Bam.Ink else Color.Transparent, CircleShape).clickable { color = i },
                            contentAlignment = Alignment.Center,
                        ) { if (i == color) Icon(Icons.Rounded.Check, null, tint = Color(0xFF1F2321), modifier = Modifier.size(20.dp)) }
                    }
                }
            } else Text(h.label, style = MaterialTheme.typography.titleMedium)
            BamField(s.t("ملاحظة", "Note"), note, singleLine = false) { note = it }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PillButton(s.t("حفظ", "Save"), Icons.Rounded.Check, Modifier.weight(1f)) { onSave(h.copy(note = note.trim(), color = color)) }
                if (h.quote.isNotBlank()) {
                    RoundButton(Icons.Rounded.ContentCopy, s.t("نسخ", "Copy"), size = 48.dp) { copyText(context, h.quote) }
                    RoundButton(Icons.Rounded.Share, s.t("مشاركة", "Share"), size = 48.dp) { picture = true }
                }
                if (onDelete != null) RoundButton(Icons.Rounded.Delete, s.t("حذف", "Delete"), size = 48.dp, tint = Bam.Coral) { onDelete() }
            }
        }
    }
}

fun Highlight.asText(bookTitle: String, note: String = this.note) =
    listOf(if (quote.isBlank()) "" else "«$quote»", note.trim(), "— $bookTitle" + if (label.isBlank()) "" else "، $label").filter { it.isNotBlank() }.joinToString("\n")

/** The marked words with a stripe in their colour. */
@Composable
fun QuoteText(h: Highlight, maxLines: Int, modifier: Modifier = Modifier) {
    val c = MARK_COLORS.getOrElse(h.color) { MARK_COLORS[0] }
    Text(
        h.quote, maxLines = maxLines, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content), color = Bam.Ink,
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.copy(alpha = if (Bam.palette.dark) 0.22f else 0.3f)).padding(horizontal = 14.dp, vertical = 10.dp),
    )
}
