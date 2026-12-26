package com.bambook.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.fragment.app.FragmentActivity
import com.bambook.app.security.AppLock
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.bambook.app.ui.BambookRoot
import com.bambook.app.ui.PaperMode
import com.bambook.app.ui.theme.BambookTheme
import com.bambook.app.ui.reader.PageKeys
import com.bambook.app.widget.ContinueWidget

class MainActivity : FragmentActivity() {
    /** A book handed to us by another app ("Open with Pickbook"). */
    val incomingUri = mutableStateOf<List<Uri>>(emptyList())

    /** "book:5", "audio:3" or "audio:3:play", from the home screen widget. */
    val incomingTarget = mutableStateOf("")

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppLock.load(this)
        AppLock.hideInRecents(this)
        // Not again when Android rebuilds the screen or it comes back from the recent apps: the book would open twice.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) handleIntent(intent)
        val container = (application as BambookApp).container
        setContent {
            val lang by container.settings.lang.collectAsState()
            val mode by container.settings.themeMode.collectAsState()
            val style by container.settings.style.collectAsState()
            val dark = when (mode) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
            val paper by container.settings.paper.collectAsState()
            if (Edition.PERSONAL) LaunchedEffect(paper) { PaperMode.set(this@MainActivity, paper) }
            val welcomed by container.settings.welcomed.collectAsState()
            // Asked after the welcome pages, so the question does not cover them.
            LaunchedEffect(welcomed) {
                if (welcomed && Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            LaunchedEffect(dark, welcomed) {
                val t = android.graphics.Color.TRANSPARENT
                enableEdgeToEdge(
                    if (dark || !welcomed) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t),
                    if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t),
                )
            }
            BambookTheme(lang, dark, style) {
                BambookRoot(container, incomingUri, incomingTarget, lang)
            }
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (Edition.PERSONAL && ev.actionMasked == MotionEvent.ACTION_DOWN) PaperMode.touched(ev.x, ev.y)
        return super.dispatchTouchEvent(ev)
    }

    private var turned = false

    /** Volume keys turn the page of an open book. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val next = when (event.keyCode) { KeyEvent.KEYCODE_VOLUME_DOWN -> true; KeyEvent.KEYCODE_VOLUME_UP -> false; else -> return super.dispatchKeyEvent(event) }
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.repeatCount == 0) turned = PageKeys.wanted(this)
            if (turned && event.repeatCount == 0) PageKeys.turn?.invoke(next)
        }
        return turned || super.dispatchKeyEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        AppLock.back(this)
    }

    override fun onStop() {
        super.onStop()
        AppLock.left()
        ContinueWidget.refresh(this)
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            ContinueWidget.ACTION -> {
                incomingTarget.value = intent.getStringExtra(ContinueWidget.TARGET).orEmpty() + if (intent.getBooleanExtra(ContinueWidget.PLAY, false)) ":play" else ""
                // Turning the screen must not open the book a second time.
                intent.action = Intent.ACTION_MAIN
            }
            Intent.ACTION_VIEW -> intent.data?.let { incomingUri.value = listOf(it) }
            Intent.ACTION_SEND -> intentStream(intent)?.let { incomingUri.value = listOf(it) }
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                val list = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                if (list.isNotEmpty()) incomingUri.value = list
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun intentStream(intent: Intent): Uri? =
        intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
}
