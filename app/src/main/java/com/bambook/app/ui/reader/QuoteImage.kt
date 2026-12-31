package com.bambook.app.ui.reader

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.Image
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import java.io.File
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bambook.app.formats.HtmlUtil
import com.bambook.app.ui.savePicture
import com.bambook.app.ui.sharePicture
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.isLow
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What goes on the picture. */
data class Quote(val text: String, val title: String, val author: String, val cover: String?)

private class Look(val id: String, val ar: String, val en: String, val back: Int, val ink: Int, val accent: Int)

private val LOOKS = listOf(
    Look("cream", "كريمي", "Cream", 0xFFF1EDE6.toInt(), 0xFF1F2321.toInt(), 0xFFE8734F.toInt()),
    Look("green", "أخضر", "Green", 0xFF17352B.toInt(), 0xFFF4EFE4.toInt(), 0xFFE8734F.toInt()),
    Look("coral", "مرجاني", "Coral", 0xFFE8734F.toInt(), 0xFFFFFFFF.toInt(), 0xFF1F2321.toInt()),
    Look("ink", "داكن", "Dark", 0xFF1F2321.toInt(), 0xFFEFEAE0.toInt(), 0xFFF6CF5B.toInt()),
    Look("paper", "ورقي", "Paper", 0xFFEEDFBF.toInt(), 0xFF3B2F22.toInt(), 0xFF9B5B35.toInt()),
    Look("violet", "بنفسجي", "Violet", 0xFF3B2A63.toInt(), 0xFFF3EEFC.toInt(), 0xFFFFB070.toInt()),
    Look("teal", "تركوازي", "Teal", 0xFF1F4E52.toInt(), 0xFFEAF6F3.toInt(), 0xFF9FF3E0.toInt()),
)
private val FACES = listOf(Triple("amiri", "Amiri-Regular.ttf", "أميري" to "Amiri"), Triple("kufi", "NotoKufiArabic.ttf", "كوفي" to "Kufi"), Triple("naskh", "NotoNaskhArabic.ttf", "نسخ" to "Naskh"))

/** The designs: the colour ones use [Look]; the others carry their own colours. */
private enum class Design(val ar: String, val en: String, val coloured: Boolean) {
    CLASSIC("كلاسيكي", "Classic", true),
    COVER("الغلاف خلفية", "Cover behind", false),
    AURORA("فجر", "Aurora", false),
    LOTUS("لوتس", "Lotus", false),
    PAGE("صفحة من الكتاب", "Book page", false),
    FRAME("إطار زخرفي", "Ornate frame", true),
    BIG("علامة كبيرة", "Big mark", true),
    PHOTO("صورة من هاتفك", "Your photo", false),
}

/** What lies behind the words, so that they stand out. */
private enum class Plate(val ar: String, val en: String) {
    NONE("بلا", "Nothing"),
    BOX("مربع تظليل", "Box"),
    LINES("خلف كل سطر", "Behind each line"),
}

/** Colours for the words and for what lies behind them. */
private class Dye(val id: String, val ar: String, val en: String, val rgb: Int)

private val DYES = listOf(
    Dye("white", "أبيض", "White", 0xFFFFFFFF.toInt()),
    Dye("black", "أسود", "Black", 0xFF141614.toInt()),
    Dye("cream", "كريمي", "Cream", 0xFFF1E6CF.toInt()),
    Dye("yellow", "أصفر", "Yellow", 0xFFF6CF5B.toInt()),
    Dye("coral", "مرجاني", "Coral", 0xFFE8734F.toInt()),
    Dye("red", "أحمر", "Red", 0xFFA3262B.toInt()),
    Dye("green", "أخضر", "Green", 0xFF17352B.toInt()),
    Dye("blue", "أزرق", "Blue", 0xFF1D3F72.toInt()),
    Dye("violet", "بنفسجي", "Violet", 0xFF3B2A63.toInt()),
)

private fun isLight(c: Int) = androidx.core.graphics.ColorUtils.calculateLuminance(c or 0xFF000000.toInt()) > 0.4

/** White on a dark colour, black on a light one. */
private fun against(c: Int) = if (isLight(c)) DYES[1].rgb else DYES[0].rgb

private enum class Shape(val ar: String, val en: String, val w: Int, val h: Int) {
    SQUARE("مربع", "Square", 1080, 1080),
    POST("منشور ٤:٥", "Post 4:5", 1080, 1350),
    STORY("قصة ٩:١٦", "Story 9:16", 1080, 1920),
    WIDE("عريض", "Wide", 1920, 1080),
}

/** Everything the reader can change on the picture. */
private data class Opts(
    val design: Design = Design.CLASSIC, val look: Look = LOOKS[1], val face: String = "Amiri-Regular.ttf", val shape: Shape = Shape.POST,
    val cover: Boolean = true, val credit: Boolean = true, val logo: Boolean = true, val center: Boolean = false, val scale: Float = 1f,
    /** A colour taken from the book's cover, used instead of [look]'s background. */
    val coverTint: Int? = null,
    val plate: Plate = Plate.NONE,
    /** null: the design's own colour, or one that stands out from the other. */
    val ink: Dye? = null, val plateDye: Dye? = null,
    /** The picture shows a little through the plate. */
    val sheer: Boolean = true,
)

private fun argb(a: Int, c: Int) = (a shl 24) or (c and 0xFFFFFF)

/** Draws the quote as a picture in the chosen design, shape and options. Long quotes get smaller letters. */
private fun draw(context: Context, q: Quote, o: Opts, photo: Bitmap?): Bitmap {
    val w = o.shape.w
    val h = o.shape.h
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    val rtl = HtmlUtil.looksRtl(q.text)
    val font = Typeface.createFromAsset(context.assets, "fonts/${o.face}")
    val kufi = Typeface.createFromAsset(context.assets, "fonts/NotoKufiArabic.ttf")
    val amiri = Typeface.createFromAsset(context.assets, "fonts/Amiri-Regular.ttf")
    val coverBmp = q.cover?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // ---- background and colours
    var ink = o.look.ink
    var accent = o.look.accent
    val back = if (o.design.coloured) (o.coverTint ?: o.look.back) else 0
    if (o.design.coloured && o.coverTint != null) { ink = 0xFFFFFFFF.toInt(); accent = 0xFFF6CF5B.toInt() }
    when (o.design) {
        Design.CLASSIC, Design.BIG -> c.drawColor(back)
        Design.FRAME -> {
            c.drawColor(back)
            // A band of diamonds all round, then a plain panel inside it.
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 3f; paint.color = accent
            val m = 40f; val step = 34f; val band = 62f
            var x = m
            while (x < w - m) {
                for (y in listOf(m, h - m - band)) diamond(c, x, y, step, band, paint)
                x += step
            }
            var y = m + band
            while (y < h - m - band) {
                for (xx in listOf(m, w - m - band)) diamond(c, xx, y, band, step, paint)
                y += step
            }
            paint.style = Paint.Style.FILL; paint.color = back
            c.drawRoundRect(RectF(m + band, m + band, w - m - band, h - m - band), 18f, 18f, paint)
            paint.style = Paint.Style.STROKE; paint.color = argb(0x80, accent); paint.strokeWidth = 2f
            c.drawRoundRect(RectF(m + band + 10, m + band + 10, w - m - band - 10, h - m - band - 10), 14f, 14f, paint)
            paint.style = Paint.Style.FILL
        }
        Design.COVER -> {
            ink = 0xFFFFFFFF.toInt(); accent = 0xFFFFFFFF.toInt()
            if (coverBmp != null) {
                // Blur by shrinking hard and stretching back.
                // Two steps through a middle size make the stretch smooth instead of blocky.
                val small = Bitmap.createScaledBitmap(coverBmp, 10, (10f * coverBmp.height / coverBmp.width).toInt().coerceAtLeast(10), true)
                val tiny = Bitmap.createScaledBitmap(small, 90, (90f * small.height / small.width).toInt().coerceAtLeast(90), true)
                val scale = maxOf(w.toFloat() / tiny.width, h.toFloat() / tiny.height)
                val dw = tiny.width * scale; val dh = tiny.height * scale
                c.drawBitmap(tiny, null, RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
            } else c.drawColor(o.coverTint ?: 0xFF2F6F73.toInt())
            c.drawColor(0x7A000000)
            paint.shader = RadialGradient(w / 2f, h * 0.2f, w * 0.8f, 0x33FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint); paint.shader = null
        }
        Design.AURORA -> {
            ink = 0xFFF3EEFC.toInt(); accent = 0xFFFFB070.toInt()
            paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(0xFF2A1858.toInt(), 0xFF15103A.toInt(), 0xFF0B0A1C.toInt()), null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            glow(c, w * 0.8f, h * 0.1f, w * 0.8f, 0x664B2A8A, paint)
            glow(c, w * 1f, h * 0.7f, w * 0.6f, 0x40FF7B2C, paint)
            paint.shader = null
            val r = java.util.Random(3)
            repeat(90) { paint.color = argb(60 + r.nextInt(150), 0xFFFFFF); c.drawCircle(r.nextFloat() * w, r.nextFloat() * h * 0.8f, 1.2f + r.nextFloat() * 2.4f, paint) }
            paint.style = Paint.Style.STROKE
            val cr = minOf(w, h) * 0.34f
            for (i in 6 downTo 1) { paint.color = argb(18 * i, 0xFF9D4D); paint.strokeWidth = (7 - i) * 3f; c.drawCircle(w * 0.5f, h * 0.36f, cr + i * 4f, paint) }
            paint.style = Paint.Style.FILL
        }
        Design.LOTUS -> {
            ink = 0xFFEAF6F3.toInt(); accent = 0xFF9FF3E0.toInt()
            paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(0xFF123A40.toInt(), 0xFF0B2229.toInt(), 0xFF07141A.toInt()), null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            glow(c, w * 0.1f, 0f, w * 0.9f, 0x552D7F78, paint)
            val r = java.util.Random(9)
            val tints = intArrayOf(0xFFD6A8, 0x9FF3E0, 0xC4A3FF, 0xFFB3C9)
            repeat(12) { glow(c, r.nextFloat() * w, r.nextFloat() * h * 0.7f, (0.03f + r.nextFloat() * 0.07f) * w, argb(70, tints[it % 4]), paint) }
            paint.shader = null
            wave(c, w, h, h * 0.8f, h * 0.03f, 0f, intArrayOf(0x902D8A80.toInt(), 0x907A5FB0.toInt(), 0x90E3A7A0.toInt()), paint)
            wave(c, w, h, h * 0.87f, h * 0.025f, 2f, intArrayOf(0x80E8C98F.toInt(), 0x80C98FB8.toInt(), 0x805D7FC4.toInt()), paint)
            wave(c, w, h, h * 0.93f, h * 0.015f, 1f, intArrayOf(0xF00A2A33.toInt(), 0xF0082028.toInt()), paint)
        }
        Design.PAGE -> {
            ink = 0xFF3B2F22.toInt(); accent = 0xFF9B5B35.toInt()
            c.drawColor(0xFFF3E7CC.toInt())
            paint.shader = RadialGradient(w / 2f, h / 2f, maxOf(w, h) * 0.75f, intArrayOf(0x00000000, 0x00000000, 0x40B8955A), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint); paint.shader = null
        }
        Design.PHOTO -> {
            ink = DYES[0].rgb
            c.drawColor(o.look.back)
            if (photo != null) {
                val scale = maxOf(w.toFloat() / photo.width, h.toFloat() / photo.height)
                val dw = photo.width * scale; val dh = photo.height * scale
                c.drawBitmap(photo, null, RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
            }
        }
    }
    val onPhoto = o.design == Design.PHOTO
    val plated = o.plate != Plate.NONE
    // On a photo the title stands with the words and has their colour; elsewhere it keeps the design's.
    val plain = ink
    ink = o.ink?.rgb ?: if (plated && o.plateDye != null) against(o.plateDye.rgb) else ink
    if (onPhoto) accent = ink
    val plateColor = argb(if (o.sheer) 0xA6 else 0xFF, o.plateDye?.rgb ?: against(ink))
    /** Words straight on a photo get a soft shadow, light ones a dark one and the other way round. */
    fun TextPaint.lift(on: Boolean) = apply { if (on) setShadowLayer(14f, 0f, 2f, argb(0xB0, against(color))) }

    // ---- the text block
    val side = if (o.design == Design.FRAME) 170 else (w * 0.1f).toInt()
    val textW = w - side * 2
    val center = o.center || o.design == Design.COVER || o.design == Design.AURORA || o.design == Design.LOTUS || o.design == Design.FRAME
    val align = if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL
    fun lay(text: String, size: Float, color: Int, f: Typeface, lines: Float = 1f, max: Int = Int.MAX_VALUE, a: Layout.Alignment = align) = StaticLayout.Builder
        .obtain(text, 0, text.length, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; typeface = f }.lift(onPhoto && !plated), textW)
        .setAlignment(a).setTextDirection(if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR).setLineSpacing(0f, lines)
        .setIncludePad(true).setMaxLines(max).setEllipsize(android.text.TextUtils.TruncateAt.END).build()

    // The credit follows its own language: «» and "،" for Arabic names, “” and "," for others.
    val creditRtl = HtmlUtil.looksRtl(q.author + q.title)
    val creditText = listOf(q.author, if (q.title.isBlank()) "" else if (creditRtl) "«${q.title}»" else "“${q.title}”").filter { it.isNotBlank() }
        .joinToString(if (creditRtl) "، " else ", ")
    val credit = if (!o.credit || creditText.isBlank()) null else StaticLayout.Builder
        .obtain("— $creditText", 0, creditText.length + 2, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 34f * (w / 1080f).coerceAtMost(1.2f); color = argb(if (onPhoto) 0xFF else 0xE0, accent); typeface = kufi }.lift(onPhoto && !plated), textW)
        .setAlignment(if (center) Layout.Alignment.ALIGN_CENTER else if (creditRtl == rtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE)
        .setTextDirection(if (creditRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR).setIncludePad(true).setMaxLines(2)
        .setEllipsize(android.text.TextUtils.TruncateAt.END).build()
    val showCoverTop = o.cover && coverBmp != null && (o.design == Design.COVER || o.design == Design.AURORA || o.design == Design.LOTUS)
    val coverH = if (showCoverTop) h * (if (o.shape == Shape.WIDE) 0.26f else 0.2f) else 0f
    val topPad = if (o.design == Design.CLASSIC || o.design == Design.BIG) h * 0.2f else h * 0.12f
    val footH = (credit?.height ?: 0) + 140
    // A box needs some air above and below the words.
    val air = if (plated) 40f else 0f
    val room = h - topPad - coverH - footH - 60 - air * 2
    var size = (if (o.design == Design.BIG) 84f else 72f) * o.scale * (w / 1080f).coerceAtMost(1.15f)
    val bodyFace = if (o.design == Design.BIG) Typeface.create(font, Typeface.BOLD) else font
    var body = lay(q.text, size, ink, bodyFace, 1.2f)
    while (body.height > room && size > 30f) { size -= 3f; body = lay(q.text, size, ink, bodyFace, 1.2f) }

    if (o.design == Design.CLASSIC || o.design == Design.BIG) {
        // The opening mark, on the side where reading starts.
        paint.typeface = amiri; paint.textSize = if (o.design == Design.BIG) 340f else 230f
        paint.color = if (o.design == Design.BIG) argb(0x55, plain) else accent
        val mark = if (rtl) "”" else "“"
        val mx = if (center) (w - paint.measureText(mark)) / 2 else if (rtl) w - side - paint.measureText(mark) else side.toFloat()
        c.drawText(mark, mx, topPad + 40f, paint)
    }
    if (showCoverTop) {
        val ch = coverH * 0.92f
        val cw = ch * coverBmp!!.width / coverBmp.height
        val x = (w - cw) / 2; val y = h * 0.08f
        paint.color = 0x66000000; paint.setShadowLayer(30f, 0f, 14f, 0x99000000.toInt())
        c.drawRoundRect(RectF(x, y, x + cw, y + ch), 14f, 14f, paint); paint.clearShadowLayer()
        c.save(); val clip = Path().apply { addRoundRect(RectF(x, y, x + cw, y + ch), 14f, 14f, Path.Direction.CW) }; c.clipPath(clip)
        c.drawBitmap(coverBmp, null, RectF(x, y, x + cw, y + ch), Paint(Paint.FILTER_BITMAP_FLAG)); c.restore()
    }
    val bodyTop = topPad + coverH + ((room - body.height) / 2f).coerceAtLeast(0f) + (if (showCoverTop) h * 0.04f else 0f) + air
    val base = if (onPhoto) bodyTop + body.height + 30f else h - 90f - (if (o.design == Design.FRAME) 120f else 0f) - (credit?.height ?: 0)
    if (plated) {
        // One path for all of it, so nothing is painted twice where two pieces meet.
        val shape = Path()
        fun add(t: StaticLayout, top: Float) {
            for (i in 0 until t.lineCount) if (t.getLineWidth(i) > 0f) {
                shape.addRoundRect(RectF(side + t.getLineLeft(i) - 22f, top + t.getLineTop(i), side + t.getLineRight(i) + 22f, top + t.getLineBottom(i)), 14f, 14f, Path.Direction.CW)
            }
        }
        add(body, bodyTop)
        if (onPhoto && credit != null) add(credit, base)
        paint.color = plateColor
        if (o.plate == Plate.BOX) {
            val b = RectF().also { shape.computeBounds(it, true) }
            c.drawRoundRect(RectF(b.left - 22f, b.top - 26f, b.right + 22f, b.bottom + 26f), 34f, 34f, paint)
        } else c.drawPath(shape, paint)
    }
    if (o.design == Design.PAGE) {
        // A highlighter stroke behind each line, like a marked page.
        paint.color = 0x88E8B86A.toInt()
        if (!plated) for (i in 0 until body.lineCount) {
            val l = body.getLineLeft(i) + side; val r = body.getLineRight(i) + side
            c.drawRoundRect(RectF(l - 8, bodyTop + body.getLineTop(i) + size * 0.18f, r + 8, bodyTop + body.getLineBottom(i) - size * 0.05f), 8f, 8f, paint)
        }
        val name = lay(q.title, 30f, argb(0x99, plain), kufi, max = 1, a = Layout.Alignment.ALIGN_CENTER)
        c.save(); c.translate(side.toFloat(), 60f); name.draw(c); c.restore()
    }
    c.save(); c.translate(side.toFloat(), bodyTop); body.draw(c); c.restore()

    // ---- the credit, a small cover beside it (classic designs), the name of the app
    // In the frame everything stays inside the band of diamonds.
    if (credit != null) {
        if (!center && !onPhoto) {
            paint.color = accent
            c.drawRoundRect(RectF(if (rtl) w - side - 90f else side.toFloat(), base - 40f, if (rtl) (w - side).toFloat() else side + 90f, base - 32f), 4f, 4f, paint)
        }
        c.save(); c.translate(side.toFloat(), base); credit.draw(c); c.restore()
    }
    if (o.cover && coverBmp != null && !showCoverTop && o.design != Design.PAGE && !onPhoto && !center && credit != null && credit.lineCount == 1) {
        val ch = 170f; val cw = (ch * coverBmp.width / coverBmp.height).coerceAtMost(150f)
        val x = if (rtl) side.toFloat() else w - side - cw
        c.drawBitmap(coverBmp, null, RectF(x, h - 70f - ch, x + cw, h - 70f), Paint(Paint.FILTER_BITMAP_FLAG))
    }
    if (o.logo) {
        paint.typeface = Typeface.create(kufi, Typeface.BOLD); paint.textSize = 26f; paint.color = if (onPhoto) DYES[0].rgb else argb(0x80, plain)
        if (onPhoto) paint.setShadowLayer(12f, 0f, 1f, 0xB0000000.toInt())
        val tw = paint.measureText("Pickbook")
        val edge = if (o.design == Design.FRAME) 130f else 48f
        c.drawText("Pickbook", if (rtl) edge else w - edge - tw, h - (if (o.design == Design.FRAME) 120f else 36f), paint)
    }
    return out
}

private fun diamond(c: Canvas, x: Float, y: Float, cw: Float, ch: Float, p: Paint) {
    val path = Path().apply { moveTo(x + cw / 2, y); lineTo(x + cw, y + ch / 2); lineTo(x + cw / 2, y + ch); lineTo(x, y + ch / 2); close() }
    c.drawPath(path, p)
}

private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int, p: Paint) {
    p.shader = RadialGradient(x, y, r, color, color and 0xFFFFFF, Shader.TileMode.CLAMP)
    c.drawCircle(x, y, r, p)
    p.shader = null
}

private fun wave(c: Canvas, w: Int, h: Int, top: Float, amp: Float, shift: Float, colors: IntArray, p: Paint) {
    val path = Path().apply {
        moveTo(0f, h.toFloat()); lineTo(0f, top)
        var x = 0f
        while (x <= w) { lineTo(x, top + amp * kotlin.math.sin(x / w * 6.9f + shift)); x += 12f }
        lineTo(w.toFloat(), h.toFloat()); close()
    }
    p.shader = LinearGradient(0f, 0f, w.toFloat(), 0f, colors, null, Shader.TileMode.CLAMP)
    c.drawPath(path, p)
    p.shader = null
}

/** The picture chosen last stays in the app's own files, so it is there for the next quote. */
private fun photoFile(context: Context) = File(context.filesDir, "quote-photo.jpg")

/** Copies the chosen picture, upright and no larger than the quote needs. False when it cannot be read. */
private fun keepPhoto(context: Context, uri: Uri): Boolean = runCatching {
    val most = 2400
    val cr = context.contentResolver
    val b = if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(cr, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val k = most.toFloat() / maxOf(info.size.width, info.size.height)
            if (k < 1f) d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
        }
    } else {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, size) }
        val o = BitmapFactory.Options().apply { inSampleSize = 1 }
        while (maxOf(size.outWidth, size.outHeight) / (o.inSampleSize * 2) >= most / 2) o.inSampleSize *= 2
        val raw = cr.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o) }!!
        val turn = cr.openInputStream(uri)!!.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        val degrees = when (turn) { ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f; ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f }
        if (degrees == 0f) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(degrees) }, true)
    }
    val part = File(context.filesDir, "quote-photo.part")
    part.outputStream().use { check(b.compress(Bitmap.CompressFormat.JPEG, 92, it)) }
    part.renameTo(photoFile(context))
}.getOrDefault(false)

/** The main colour of the book's cover, for "colours from the cover". */
private fun coverTint(path: String?): Int? = path?.let {
    runCatching {
        val bmp = BitmapFactory.decodeFile(it, BitmapFactory.Options().apply { inSampleSize = 4 }) ?: return@runCatching null
        val p = androidx.palette.graphics.Palette.from(bmp).generate()
        (p.darkVibrantSwatch ?: p.darkMutedSwatch ?: p.dominantSwatch)?.rgb
    }.getOrNull()
}

/** Preview of the quote as a picture: the design, shape, colours, letters and what to show; then share or save it. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuoteImageSheet(q: Quote, onText: () -> Unit, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("reader", Context.MODE_PRIVATE) }
    var o by remember {
        mutableStateOf(
            Opts(
                design = runCatching { Design.valueOf(prefs.getString("quoteDesign", "CLASSIC")!!) }.getOrDefault(Design.CLASSIC),
                look = LOOKS.firstOrNull { it.id == prefs.getString("quoteLook", null) } ?: LOOKS[1],
                face = (FACES.firstOrNull { it.first == prefs.getString("quoteFace", null) } ?: FACES[0]).second,
                shape = runCatching { Shape.valueOf(prefs.getString("quoteShape", "POST")!!) }.getOrDefault(Shape.POST),
                cover = prefs.getBoolean("quoteCover", true), credit = prefs.getBoolean("quoteCredit", true), logo = prefs.getBoolean("quoteLogo", true),
                center = prefs.getBoolean("quoteCenter", false), scale = prefs.getFloat("quoteScale", 1f),
                plate = runCatching { Plate.valueOf(prefs.getString("quotePlate", "NONE")!!) }.getOrDefault(Plate.NONE),
                ink = DYES.firstOrNull { it.id == prefs.getString("quoteInk", null) }, plateDye = DYES.firstOrNull { it.id == prefs.getString("quotePlateDye", null) },
                sheer = prefs.getBoolean("quoteSheer", true),
            ).let { if (it.design == Design.PHOTO && !photoFile(context).exists()) it.copy(design = Design.CLASSIC) else it },
        )
    }
    fun set(n: Opts) {
        o = n
        prefs.edit().putString("quoteDesign", n.design.name).putString("quoteLook", n.look.id).putString("quoteFace", FACES.first { it.second == n.face }.first)
            .putString("quoteShape", n.shape.name).putBoolean("quoteCover", n.cover).putBoolean("quoteCredit", n.credit).putBoolean("quoteLogo", n.logo)
            .putBoolean("quoteCenter", n.center).putFloat("quoteScale", n.scale)
            .putString("quotePlate", n.plate.name).putString("quoteInk", n.ink?.id).putString("quotePlateDye", n.plateDye?.id).putBoolean("quoteSheer", n.sheer).apply()
    }
    /** Goes up with every new picture, so that it is read again. */
    var photoTurn by remember { mutableIntStateOf(0) }
    val photo by produceState<Bitmap?>(null, photoTurn) { value = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(photoFile(context).path) }.getOrNull() } }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            if (withContext(Dispatchers.IO) { keepPhoto(context, uri) }) { photoTurn++; set(o.copy(design = Design.PHOTO)) } else {
                Toast.makeText(context, s.t("تعذّر فتح هذه الصورة", "Could not open this picture"), Toast.LENGTH_SHORT).show()
            }
        }
    }
    fun choosePhoto() = pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    val tint by produceState<Int?>(null, q.cover) { value = withContext(Dispatchers.IO) { coverTint(q.cover) } }
    val picture by produceState<Bitmap?>(null, q, o, photo) { value = withContext(Dispatchers.Default) { runCatching { draw(context, q, o, photo) }.getOrNull() } }
    fun share() { val b = picture ?: return; scope.launch { sharePicture(context, b, "Pickbook-quote") } }
    fun save() {
        val b = picture ?: return
        scope.launch {
            val ok = savePicture(context, b)
            Toast.makeText(context, if (ok) s.t("حُفظت في صور هاتفك", "Saved to your pictures") else s.t("تعذّر حفظ الصورة", "Could not save the picture"), Toast.LENGTH_SHORT).show()
        }
    }
    @Composable
    fun Label(t: String) = Text(t, color = Bam.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.fillMaxWidth())
    /** A row of colours; the first choice leaves the colour to the app. */
    @Composable
    fun Dyes(what: String, now: Dye?, choose: (Dye?) -> Unit) {
        Label(what)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Chip(s.t("تلقائي", "Automatic"), now == null) { choose(null) }
            DYES.forEach { d ->
                val on = d === now
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(Color(d.rgb)).border(if (on) 3.dp else 1.dp, if (on) Bam.Coral else Bam.Stroke, CircleShape)
                        .semantics { contentDescription = "$what: ${s.t(d.ar, d.en)}"; selected = on }.clickable { choose(d) },
                )
            }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Bam.Paper, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        // The picture stays in sight while the choices under it scroll; in a low window everything scrolls together.
        val low = isLow()
        val scroll = rememberScrollState()
        val tall = if (low) 300.dp else (LocalConfiguration.current.screenHeightDp * 0.4f).dp
        Column(
            Modifier.fillMaxWidth().then(if (low) Modifier.verticalScroll(scroll) else Modifier).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(tall), contentAlignment = Alignment.Center) {
                picture?.let { Image(it.asImageBitmap(), q.text, Modifier.heightIn(max = tall).clip(RoundedCornerShape(22.dp)), contentScale = ContentScale.Fit) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PillButton(s.t("مشاركة الصورة", "Share picture"), Icons.Rounded.Share, Modifier.weight(1f)) { share() }
                if (Build.VERSION.SDK_INT >= 29) RoundButton(Icons.Rounded.SaveAlt, s.t("حفظ في الصور", "Save to pictures"), size = 48.dp) { save() }
                RoundButton(Icons.Rounded.TextFields, s.t("مشاركة نصًا", "Share as text"), size = 48.dp, onClick = onText)
            }
            Column(
                Modifier.fillMaxWidth().then(if (low) Modifier else Modifier.weight(1f, fill = false).verticalScroll(scroll)).navigationBarsPadding().padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Label(s.t("التصميم", "Design"))
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Design.entries.forEach { d -> Chip(s.t(d.ar, d.en), o.design == d, icon = if (d == Design.PHOTO) Icons.Rounded.Image else null) { if (d == Design.PHOTO && photo == null) choosePhoto() else set(o.copy(design = d)) } }
                }
                if (o.design == Design.PHOTO) PillButton(s.t("اختيار صورة أخرى", "Choose another picture"), Icons.Rounded.Image, Modifier.fillMaxWidth(), dark = false) { choosePhoto() }
                if (o.design.coloured) {
                    Label(s.t("الألوان", "Colours"))
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LOOKS.forEach { l ->
                            val on = l.id == o.look.id && o.coverTint == null
                            Box(
                                Modifier.size(38.dp).clip(CircleShape).background(Color(l.back)).border(if (on) 3.dp else 1.dp, if (on) Bam.Coral else Bam.Stroke, CircleShape)
                                    .clickable(onClickLabel = s.t(l.ar, l.en)) { set(o.copy(look = l, coverTint = null)) },
                            )
                        }
                        tint?.let { tc ->
                            Chip(s.t("من الغلاف", "From the cover"), o.coverTint != null) { set(o.copy(coverTint = if (o.coverTint == null) tc else null)) }
                        }
                    }
                }
                Label(s.t("المقاس", "Size"))
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Shape.entries.forEach { sh -> Chip(s.t(sh.ar, sh.en), o.shape == sh) { set(o.copy(shape = sh)) } }
                }
                Label(s.t("النص", "Text"))
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FACES.forEach { f -> Chip(s.t(f.third.first, f.third.second), f.second == o.face) { set(o.copy(face = f.second)) } }
                    RoundButton(if (o.center) Icons.Rounded.FormatAlignCenter else Icons.Rounded.FormatAlignRight, s.t("المحاذاة", "Alignment"), size = 44.dp) { set(o.copy(center = !o.center)) }
                    RoundButton(Icons.Rounded.TextDecrease, s.t("أصغر", "Smaller"), size = 44.dp, enabled = o.scale > 0.71f) { set(o.copy(scale = o.scale - 0.15f)) }
                    RoundButton(Icons.Rounded.TextIncrease, s.t("أكبر", "Larger"), size = 44.dp, enabled = o.scale < 1.44f) { set(o.copy(scale = o.scale + 0.15f)) }
                }
                Dyes(s.t("لون النص", "Text colour"), o.ink) { set(o.copy(ink = it)) }
                Label(s.t("خلفية النص", "Behind the text"))
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Plate.entries.forEach { p -> Chip(s.t(p.ar, p.en), o.plate == p) { set(o.copy(plate = p)) } }
                    if (o.plate != Plate.NONE) Chip(s.t("شبه شفاف", "See-through"), o.sheer) { set(o.copy(sheer = !o.sheer)) }
                }
                if (o.plate != Plate.NONE) Dyes(s.t("لون الخلفية", "Background colour"), o.plateDye) { set(o.copy(plateDye = it)) }
                Label(s.t("الإظهار", "Show"))
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (q.cover != null && o.design != Design.PHOTO) Chip(s.t("الغلاف", "Cover"), o.cover) { set(o.copy(cover = !o.cover)) }
                    Chip(s.t("العنوان والمؤلف", "Title and author"), o.credit) { set(o.copy(credit = !o.credit)) }
                    Chip(s.t("اسم Pickbook", "Pickbook name"), o.logo) { set(o.copy(logo = !o.logo)) }
                }
            }
        }
    }
}
