package com.bambook.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.Drawable
import java.nio.ByteBuffer
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * How a drop of ink runs over a sheet of paper, on a coarse grid that is drawn smoothly over the screen.
 * Plain Kotlin, so it can be tested without Android. [x] and [y] are where the drop falls, in pixels.
 */
class InkMap(width: Int, height: Int, x: Float, y: Float) {
    private val short = min(width, height).coerceAtLeast(1).toFloat()

    // The width is a multiple of 8: the rows of the bitmap then have no padding.
    val w = (ceil(CELLS * width / short / 8).toInt() * 8).coerceAtLeast(8)
    val h = (w * height / width.coerceAtLeast(1)).coerceAtLeast(1)

    /** When the ink reaches each cell: 0 at the drop, 1 at the last place. */
    private val arrival = FloatArray(w * h)

    /** How much of a cell is wet, and how dark the ink on it still is. */
    val wet = ByteArray(w * h)
    val ink = ByteArray(w * h)

    init {
        val cell = width / short / w
        val x0 = x / short
        val y0 = y / short
        var last = 0.001f
        for (j in 0 until h) for (i in 0 until w) {
            val px = (i + 0.5f) * cell
            val py = (j + 0.5f) * cell
            val d = hypot(px - x0, py - y0)
            // Noise that is bent by other noise gives the threads and tongues of running ink.
            val bx = cloud(px * 3.2f, py * 3.2f, 1, 3) - 0.5f
            val by = cloud(px * 3.2f, py * 3.2f, 9, 3) - 0.5f
            val n = cloud(px * 4.5f + bx * 3, py * 4.5f + by * 3, 20, 5) - 0.5f
            val a = max(d + n * min(d * 1.1f, 0.55f), 0f)
            arrival[j * w + i] = a
            if (a > last) last = a
        }
        for (i in arrival.indices) arrival[i] /= last
    }

    /** Fills [wet] and [ink] for the moment [p], from 0 to 1. */
    fun at(p: Float) {
        val front = p.pow(1.35f) * 1.12f
        val soft = 0.018f + 0.05f * p
        val strength = 0.85f * if (p < 0.75f) 1f else ((1 - p) / 0.25f).coerceAtLeast(0f)
        // The values only depend on how long a cell has been wet, so they are worked out once per step.
        for (k in 0..STEPS) {
            val age = k * REACH / STEPS
            val a = (age / soft).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
            wetOf[k] = (a * 255).toInt().toByte()
            inkOf[k] = (a * exp(-age * 13.75f) * strength * 255).toInt().toByte()
        }
        for (i in arrival.indices) {
            val k = ((front - arrival[i]) * STEPS / REACH).toInt().coerceIn(0, STEPS)
            wet[i] = wetOf[k]
            // Older than the table: the ink has long been drunk by the paper.
            ink[i] = if (k == STEPS) 0 else inkOf[k]
        }
    }

    private val wetOf = ByteArray(STEPS + 1)
    private val inkOf = ByteArray(STEPS + 1)

    private companion object {
        const val CELLS = 160
        const val STEPS = 512
        const val REACH = 0.4f

        fun dot(x: Int, y: Int, s: Int): Float {
            var n = x * 374761393 + y * 668265263 + s * 1274126177
            n = (n xor (n ushr 13)) * 1274126177
            return ((n xor (n ushr 16)) and 0xffff) / 65535f
        }

        fun noise(x: Float, y: Float, s: Int): Float {
            val ix = floor(x).toInt()
            val iy = floor(y).toInt()
            val fx = (x - ix).let { it * it * (3 - 2 * it) }
            val fy = (y - iy).let { it * it * (3 - 2 * it) }
            val a = dot(ix, iy, s)
            val b = dot(ix + 1, iy, s)
            val c = dot(ix, iy + 1, s)
            val d = dot(ix + 1, iy + 1, s)
            return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy
        }

        fun cloud(x: Float, y: Float, s: Int, layers: Int): Float {
            var v = 0f
            var a = 0.5f
            var k = 1f
            for (i in 0 until layers) {
                v += a * noise(x * k, y * k, s + i)
                k *= 2.03f
                a /= 2
            }
            return v / (1 - a * 2)
        }
    }
}

/**
 * Lies over the window while the ink runs. [picture] is the screen before the change.
 * Going grey, the picture shows through [grey] where the paper is wet; going back, it is washed away there.
 */
internal class InkDrawable(private val picture: Bitmap, private val map: InkMap, private val toGrey: Boolean, grey: ColorFilter) : Drawable() {
    private val wet = Bitmap.createBitmap(map.w, map.h, Bitmap.Config.ALPHA_8)
    private val ink = Bitmap.createBitmap(map.w, map.h, Bitmap.Config.ALPHA_8)
    private val picturePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { if (toGrey) colorFilter = grey }
    private val maskPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(if (toGrey) PorterDuff.Mode.DST_IN else PorterDuff.Mode.DST_OUT) }
    private val inkPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { color = 0xFF1C1C20.toInt() }
    private val stretch = Matrix()

    fun show(p: Float) {
        map.at(p)
        wet.copyPixelsFromBuffer(ByteBuffer.wrap(map.wet))
        ink.copyPixelsFromBuffer(ByteBuffer.wrap(map.ink))
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        stretch.setScale(b.width() / map.w.toFloat(), b.height() / map.h.toFloat())
        val layer = canvas.saveLayer(0f, 0f, b.width().toFloat(), b.height().toFloat(), null)
        canvas.drawBitmap(picture, null, b, picturePaint)
        canvas.drawBitmap(wet, stretch, maskPaint)
        canvas.restoreToCount(layer)
        if (toGrey) canvas.drawBitmap(ink, stretch, inkPaint)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
