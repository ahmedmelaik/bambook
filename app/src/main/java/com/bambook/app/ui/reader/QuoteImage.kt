package com.bambook.app.ui.reader

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.bambook.app.formats.HtmlUtil
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** What goes on the picture. */
data class Quote(val text: String, val title: String, val author: String, val cover: String?)

private class Look(val id: String, val ar: String, val en: String, val back: Int, val ink: Int, val accent: Int)

private val LOOKS = listOf(
    Look("cream", "كريمي", "Cream", 0xFFF1EDE6.toInt(), 0xFF1F2321.toInt(), 0xFFE8734F.toInt()),
    Look("green", "أخضر", "Green", 0xFF17352B.toInt(), 0xFFF4EFE4.toInt(), 0xFFE8734F.toInt()),
    Look("coral", "مرجاني", "Coral", 0xFFE8734F.toInt(), 0xFFFFFFFF.toInt(), 0xFF1F2321.toInt()),
    Look("ink", "داكن", "Dark", 0xFF1F2321.toInt(), 0xFFEFEAE0.toInt(), 0xFFF6CF5B.toInt()),
    Look("paper", "ورقي", "Paper", 0xFFEEDFBF.toInt(), 0xFF3B2F22.toInt(), 0xFF9B5B35.toInt()),
)
private val FACES = listOf(Triple("amiri", "Amiri-Regular.ttf", "أميري" to "Amiri"), Triple("kufi", "NotoKufiArabic.ttf", "كوفي" to "Kufi"), Triple("naskh", "NotoNaskhArabic.ttf", "نسخ" to "Naskh"))

/** Draws the quote as a picture, 1080 wide and at least 1350 high. Long quotes get smaller letters, then a taller picture. */
private fun draw(context: Context, q: Quote, look: Look, face: String): Bitmap {
    val w = 1080
    val side = 110
    val font = Typeface.createFromAsset(context.assets, "fonts/$face")
    val name = Typeface.createFromAsset(context.assets, "fonts/NotoKufiArabic.ttf")
    val rtl = HtmlUtil.looksRtl(q.text)
    fun lay(text: String, size: Float, color: Int, f: Typeface, lines: Float = 1f, max: Int = Int.MAX_VALUE) = StaticLayout.Builder
        .obtain(text, 0, text.length, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; typeface = f }, w - side * 2)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL).setTextDirection(if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR).setLineSpacing(0f, lines).setIncludePad(true).setMaxLines(max).setEllipsize(android.text.TextUtils.TruncateAt.END).build()

    var size = 76f
    var body = lay(q.text, size, look.ink, font, 1.15f)
    while (body.height > 760 && size > 38f) { size -= 4f; body = lay(q.text, size, look.ink, font, 1.15f) }
    val title = lay(q.title, 38f, look.ink, name, max = 2)
    val author = if (q.author.isBlank()) null else lay(q.author, 30f, (look.ink and 0xFFFFFF) or 0xB0000000.toInt(), name, max = 1)
    val foot = title.height + (author?.height ?: 0)
    val h = maxOf(1350, 330 + body.height + 110 + foot + 130)

    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    c.drawColor(look.back)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = look.accent }
    // The opening mark, on the side where reading starts.
    p.typeface = Typeface.createFromAsset(context.assets, "fonts/Amiri-Regular.ttf")
    p.textSize = 230f
    val mark = if (rtl) "”" else "“"
    c.drawText(mark, if (rtl) w - side - p.measureText(mark) else side.toFloat(), 300f, p)
    val top = 300f + ((h - 300 - foot - 240 - body.height) / 2f).coerceAtLeast(0f)
    c.save(); c.translate(side.toFloat(), top); body.draw(c); c.restore()

    val base = h - 110f - foot
    c.drawRoundRect(RectF(if (rtl) w - side - 90f else side.toFloat(), base - 46f, if (rtl) (w - side).toFloat() else side + 90f, base - 38f), 4f, 4f, p)
    val cover = q.cover?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
    c.save(); c.translate(side.toFloat(), base); title.draw(c); c.translate(0f, title.height.toFloat()); author?.draw(c); c.restore()
    if (cover != null) {
        // The cover stands opposite the title.
        val ch = 190f
        val cw = (ch * cover.width / cover.height).coerceAtMost(170f)
        val x = if (rtl) side.toFloat() else w - side - cw
        val y = h - 90f - ch
        if (title.lineCount == 1 && maxOf(title.getLineWidth(0), author?.getLineWidth(0) ?: 0f) < w - side * 2 - cw - 40) c.drawBitmap(cover, null, RectF(x, y, x + cw, y + ch), Paint(Paint.FILTER_BITMAP_FLAG))
    }
    return out
}

private fun png(b: Bitmap, f: File) = f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

/** Preview of the quote as a picture: pick the colours and the letters, then share or save it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuoteImageSheet(q: Quote, onText: () -> Unit, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("reader", Context.MODE_PRIVATE) }
    var look by remember { mutableStateOf(LOOKS.firstOrNull { it.id == prefs.getString("quoteLook", null) } ?: LOOKS[1]) }
    var face by remember { mutableStateOf(FACES.firstOrNull { it.first == prefs.getString("quoteFace", null) } ?: FACES[0]) }
    val picture by produceState<Bitmap?>(null, q, look, face) { value = withContext(Dispatchers.Default) { runCatching { draw(context, q, look, face.second) }.getOrNull() } }
    fun share() {
        val b = picture ?: return
        scope.launch {
            val uri = withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(context.cacheDir, "share").apply { mkdirs() }.resolve("Bambook-quote.png")
                    png(b, f)
                    FileProvider.getUriForFile(context, context.packageName + ".files", f)
                }.getOrNull()
            } ?: return@launch
            val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri("Bambook", uri)
            runCatching { context.startActivity(Intent.createChooser(send, null)) }
        }
    }
    fun save() {
        val b = picture ?: return
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val v = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "Bambook-${System.currentTimeMillis()}.png")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Bambook")
                    }
                    val u = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
                    context.contentResolver.openOutputStream(u)!!.use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }.getOrDefault(false)
            }
            Toast.makeText(context, if (ok) s.t("حُفظت في صور هاتفك", "Saved to your pictures") else s.t("تعذّر حفظ الصورة", "Could not save the picture"), Toast.LENGTH_SHORT).show()
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = 300.dp), contentAlignment = Alignment.Center) {
                picture?.let { Image(it.asImageBitmap(), q.text, Modifier.heightIn(max = 420.dp).clip(RoundedCornerShape(22.dp)), contentScale = ContentScale.Fit) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LOOKS.forEach { l ->
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(Color(l.back)).border(if (l.id == look.id) 3.dp else 1.dp, if (l.id == look.id) Bam.Coral else Bam.Stroke, CircleShape)
                            .clickable(onClickLabel = s.t(l.ar, l.en)) { look = l; prefs.edit().putString("quoteLook", l.id).apply() },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FACES.forEach { f -> Chip(s.t(f.third.first, f.third.second), f.first == face.first) { face = f; prefs.edit().putString("quoteFace", f.first).apply() } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PillButton(s.t("مشاركة الصورة", "Share picture"), Icons.Rounded.Share, Modifier.weight(1f)) { share() }
                if (Build.VERSION.SDK_INT >= 29) RoundButton(Icons.Rounded.SaveAlt, s.t("حفظ في الصور", "Save to pictures"), size = 48.dp) { save() }
                RoundButton(Icons.Rounded.TextFields, s.t("مشاركة نصًا", "Share as text"), size = 48.dp, onClick = onText)
            }
        }
    }
}
