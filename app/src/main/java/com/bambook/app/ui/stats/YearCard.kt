package com.bambook.app.ui.stats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.savePicture
import com.bambook.app.ui.sharePicture
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything on the year picture. */
class YearSummary(
    val year: Int, val books: List<Triple<String, String, String?>>, val readMs: Long, val heardMs: Long, val days: Int, val streak: Int, val author: String?, val bestMonth: String?,
)

private const val W = 1080
private const val H = 1350
private const val SIDE = 84f

/** The year as one picture: big numbers, then the covers of the finished books. */
private fun draw(context: Context, y: YearSummary, s: Strings): Bitmap {
    val rtl = s.lang == com.bambook.app.ui.i18n.AppLang.AR
    val kufi = Typeface.createFromAsset(context.assets, "fonts/NotoKufiArabic.ttf")
    val bold = Typeface.create(kufi, Typeface.BOLD)
    val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = LinearGradient(0f, 0f, W.toFloat(), H.toFloat(), 0xFF1D4234.toInt(), 0xFF10261F.toInt(), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
    p.shader = null
    // A soft coral glow behind the year.
    p.shader = android.graphics.RadialGradient(if (rtl) W - 180f else 180f, 170f, 420f, 0x55E8734F, 0x00E8734F, Shader.TileMode.CLAMP)
    c.drawCircle(if (rtl) W - 180f else 180f, 170f, 420f, p)
    p.shader = null

    fun text(t: String, size: Float, color: Int, face: Typeface, x: Float, top: Float, width: Int, lines: Int = 1, center: Boolean = false): Float {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; typeface = face }
        val l = StaticLayout.Builder.obtain(t, 0, t.length, tp, width).setAlignment(if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(if (rtl) android.text.TextDirectionHeuristics.RTL else android.text.TextDirectionHeuristics.LTR)
            .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build()
        c.save(); c.translate(x, top); l.draw(c); c.restore()
        return top + l.height
    }
    val cream = 0xFFF4EFE4.toInt()
    val soft = 0xB3F4EFE4.toInt()
    val coral = 0xFFE8734F.toInt()
    val full = (W - SIDE * 2).toInt()
    var top = text(s.t("عامي في القراءة", "My year in reading"), 44f, soft, kufi, SIDE, 96f, full)
    top = text("${y.year}", 190f, cream, bold, SIDE, top - 10f, full)

    // Four numbers in two rows.
    val facts = listOf(
        "${y.books.size}" to s.t("كتب أكملتها", "books finished"),
        hours(y.readMs + y.heardMs) to s.t("ساعة قراءة واستماع", "hours reading and listening"),
        "${y.days}" to s.t("يومًا قرأت فيها", "days with reading"),
        "${y.streak}" to s.t("أطول سلسلة أيام", "longest streak"),
    )
    val cell = (full - 24) / 2
    top += 30f
    facts.chunked(2).forEach { row ->
        row.forEachIndexed { i, (n, label) ->
            val x = if (rtl) SIDE + (1 - i) * (cell + 24) else SIDE + i * (cell + 24)
            p.color = 0x1FFFFFFF
            c.drawRoundRect(RectF(x, top, x + cell, top + 170f), 34f, 34f, p)
            text(n, 70f, if (i == 0 && row === facts.chunked(2)[0]) coral else cream, bold, x + 30f, top + 18f, cell - 60)
            text(label, 30f, soft, kufi, x + 30f, top + 112f, cell - 60)
        }
        top += 194f
    }
    val lines = listOfNotNull(
        y.author?.let { s.t("أكثر مؤلف: ", "Top author: ") + it },
        y.bestMonth?.let { s.t("أفضل شهر: ", "Best month: ") + it },
    )
    lines.forEach { top = text(it, 34f, cream, kufi, SIDE, top + 6f, full) + 8f }

    // Up to eight covers, the last ones finished first.
    val covers = y.books.take(8)
    if (covers.isNotEmpty()) {
        val gap = 18f
        val n = maxOf(4, covers.size.coerceAtMost(4))
        val cw = (full - gap * (n - 1)) / n
        val ch = cw * 1.45f
        val rows = if (covers.size > 4) 2 else 1
        val room = H - 80f - top - 30f
        val scale = minOf(1f, room / (ch * rows + gap * (rows - 1)))
        val w = cw * scale
        val h = ch * scale
        var y0 = top + 30f
        covers.chunked(4).forEach { row ->
            row.forEachIndexed { i, (title, _, path) ->
                val x = if (rtl) W - SIDE - (i + 1) * w - i * gap else SIDE + i * (w + gap)
                val r = RectF(x, y0, x + w, y0 + h)
                val clip = Path().apply { addRoundRect(r, 18f, 18f, Path.Direction.CW) }
                c.save(); c.clipPath(clip)
                val bmp = path?.let { runCatching { BitmapFactory.decodeFile(it, BitmapFactory.Options().apply { inSampleSize = 2 }) }.getOrNull() }
                if (bmp != null) {
                    // Crop to fill, like the covers in the app.
                    val k = maxOf(w / bmp.width, h / bmp.height)
                    val sw = w / k
                    val sh = h / k
                    val src = android.graphics.Rect(((bmp.width - sw) / 2).toInt(), ((bmp.height - sh) / 2).toInt(), ((bmp.width + sw) / 2).toInt(), ((bmp.height + sh) / 2).toInt())
                    c.drawBitmap(bmp, src, r, Paint(Paint.FILTER_BITMAP_FLAG))
                } else {
                    p.color = 0xFF2C5A48.toInt(); c.drawRect(r, p)
                    text(title, 24f, cream, kufi, x + 14f, y0 + 14f, (w - 28).toInt(), 5)
                }
                c.restore()
            }
            y0 += h + gap
        }
    } else text(s.t("سنة جديدة، كتب جديدة.", "A new year, new books."), 40f, soft, kufi, SIDE, top + 60f, full, center = true)

    p.color = coral
    c.drawRoundRect(RectF(if (rtl) W - SIDE - 70f else SIDE, H - 70f, if (rtl) W - SIDE else SIDE + 70f, H - 62f), 4f, 4f, p)
    text("Pickbook", 30f, soft, bold, SIDE, H - 56f, full)
    return out
}

private fun hours(ms: Long): String = (ms / 3_600_000.0).let { if (it < 10) String.format(java.util.Locale.US, "%.1f", it).removeSuffix(".0") else it.toLong().toString() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YearCardSheet(y: YearSummary, onText: () -> Unit, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picture by produceState<Bitmap?>(null, y) { value = withContext(Dispatchers.Default) { runCatching { draw(context, y, s) }.getOrNull() } }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = 300.dp), contentAlignment = Alignment.Center) {
                picture?.let { Image(it.asImageBitmap(), s.t("صورة عامك في القراءة", "Your year in reading"), Modifier.heightIn(max = 440.dp).clip(RoundedCornerShape(22.dp)), contentScale = ContentScale.Fit) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PillButton(s.t("مشاركة الصورة", "Share picture"), Icons.Rounded.Share, Modifier.weight(1f)) { picture?.let { b -> scope.launch { sharePicture(context, b, "Pickbook-${y.year}") } } }
                if (android.os.Build.VERSION.SDK_INT >= 29) RoundButton(Icons.Rounded.SaveAlt, s.t("حفظ في الصور", "Save to pictures"), size = 48.dp) {
                    picture?.let { b ->
                        scope.launch {
                            val ok = savePicture(context, b)
                            Toast.makeText(context, if (ok) s.t("حُفظت في صور هاتفك", "Saved to your pictures") else s.t("تعذّر حفظ الصورة", "Could not save the picture"), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                RoundButton(Icons.Rounded.TextFields, s.t("مشاركة نصًا", "Share as text"), size = 48.dp, onClick = onText)
            }
        }
    }
}
