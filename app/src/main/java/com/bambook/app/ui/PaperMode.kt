package com.bambook.app.ui

import android.app.Activity
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import android.view.inspector.WindowInspector
import java.util.Collections
import java.util.WeakHashMap

/**
 * Paper mode: the whole app in shades of grey, like an e-ink page. Personal edition only (see [com.bambook.app.Edition]).
 *
 * Menus, sheets and dialogs are windows of their own, so each of them is made grey too. A window that opens takes the focus
 * from the one below it, and that is when the new one is found.
 */
object PaperMode {
    private val grey = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) }
    private val painted: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private val watched: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private var on = false

    fun set(activity: Activity, value: Boolean) {
        if (on == value && (!value || activity.window.decorView in painted)) return
        on = value
        if (value) paint(activity.window.decorView)
        else {
            painted.forEach { it.setLayerType(View.LAYER_TYPE_NONE, null) }
            painted.clear()
        }
        paintAll()
    }

    private fun paintAll() {
        // Before Android 10 there is no list of the open windows: menus and sheets keep their colours there.
        if (on && Build.VERSION.SDK_INT >= 29) WindowInspector.getGlobalWindowViews().forEach(::paint)
    }

    private fun paint(root: View) {
        if (!painted.add(root)) return
        root.setLayerType(View.LAYER_TYPE_HARDWARE, grey)
        // A menu or a dialog can open from this window as well.
        if (watched.add(root)) root.viewTreeObserver.addOnWindowFocusChangeListener(ViewTreeObserver.OnWindowFocusChangeListener { paintAll() })
    }
}
