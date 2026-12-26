package com.bambook.app.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.LinearInterpolator
import android.view.inspector.WindowInspector
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap

/**
 * Paper mode: the whole app in shades of grey, like an e-ink page. Personal edition only (see [com.bambook.app.Edition]).
 *
 * Menus, sheets and dialogs are windows of their own, so each of them is made grey too. A window that opens takes the focus
 * from the one below it, and that is when the new one is found.
 *
 * The change runs over the screen like a drop of ink from the button that was touched ([InkDrawable]).
 */
object PaperMode {
    private val grey = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) }
    private val painted: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private val watched: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private var on = false

    /** Where the finger last touched the main window: the drop of ink falls there. */
    private var touchX = -1f
    private var touchY = -1f
    fun touched(x: Float, y: Float) { touchX = x; touchY = y }

    /** The window that already shows the reader's choice; a new one starts in it, with no show. */
    private var shown = WeakReference<View>(null)

    /** The ink that is running now. */
    private var running: ValueAnimator? = null

    /** Counts the changes, so a picture that comes late is not used. */
    private var turn = 0

    fun set(activity: Activity, value: Boolean) {
        val root = activity.window.decorView
        val known = shown.get() === root
        if (known && on == value) return
        shown = WeakReference(root)
        turn++
        running?.end()
        waiting = null
        on = value
        if (known && ValueAnimator.areAnimatorsEnabled() && root.width > 0 && root.height > 0) spread(activity, root, value) else apply(root)
    }

    /** Puts the choice on every window at once. */
    private fun apply(root: View) {
        if (on) paint(root)
        else {
            painted.forEach { it.setLayerType(View.LAYER_TYPE_NONE, null) }
            painted.clear()
        }
        paintAll()
    }

    /** Takes a picture of the screen and lets the ink run over it from the finger. */
    private fun spread(activity: Activity, root: View, toGrey: Boolean) {
        val mine = turn
        val picture = try {
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            return apply(root)
        }
        val inside = touchX in 0f..root.width.toFloat() && touchY in 0f..root.height.toFloat()
        val x = if (inside) touchX else root.width / 2f
        val y = if (inside) touchY else root.height / 2f
        waiting = root
        try {
            PixelCopy.request(activity.window, picture, { result ->
                if (mine == turn) {
                    if (result == PixelCopy.SUCCESS && root.isAttachedToWindow) run(root, InkDrawable(picture, InkMap(root.width, root.height, x, y), toGrey, grey.colorFilter!!), toGrey)
                    else { waiting = null; apply(root) }
                }
            }, Handler(Looper.getMainLooper()))
        } catch (_: IllegalArgumentException) {
            // The window has nothing on the screen yet.
            waiting = null
            apply(root)
        }
    }

    private fun run(root: View, ink: InkDrawable, toGrey: Boolean) {
        ink.setBounds(0, 0, root.width, root.height)
        ink.show(0f)
        root.overlay.add(ink)
        // Back to colours: they are already there, under the grey picture that is washed away.
        if (!toGrey) { waiting = null; apply(root) }
        running = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1300
            interpolator = LinearInterpolator()
            addUpdateListener { ink.show(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    running = null
                    waiting = null
                    // Same frame: the window turns grey as the picture goes.
                    apply(root)
                    root.overlay.remove(ink)
                }
            })
            start()
        }
    }

    /** The window under the running ink: it must keep its colours until the ink has covered it. */
    private var waiting: View? = null

    private fun paintAll() {
        // Before Android 10 there is no list of the open windows: menus and sheets keep their colours there.
        if (on && Build.VERSION.SDK_INT >= 29) WindowInspector.getGlobalWindowViews().forEach(::paint)
    }

    private fun paint(root: View) {
        if (root === waiting || !painted.add(root)) return
        root.setLayerType(View.LAYER_TYPE_HARDWARE, grey)
        // A menu or a dialog can open from this window as well.
        if (watched.add(root)) root.viewTreeObserver.addOnWindowFocusChangeListener(ViewTreeObserver.OnWindowFocusChangeListener { paintAll() })
    }
}
