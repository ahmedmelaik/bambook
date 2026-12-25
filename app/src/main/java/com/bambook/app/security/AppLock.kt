package com.bambook.app.security

import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The phone's own fingerprint, face or screen lock in front of the app or of some books. Its settings are not in the backup,
 * so a restored phone never locks by surprise.
 */
object AppLock {
    private const val AUTH = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    /** Left for this long, the app asks again. */
    private const val GRACE_MS = 60_000L

    private fun prefs(c: Context) = c.getSharedPreferences("lock", Context.MODE_PRIVATE)

    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on
    private val _books = MutableStateFlow<Set<String>>(emptySet())

    /** Locked books, as "b12" for a book and "a3" for an audiobook. */
    val books: StateFlow<Set<String>> = _books
    private val _locked = MutableStateFlow(false)
    val locked: StateFlow<Boolean> = _locked

    /** Books opened since the app was last left. */
    private val _open = MutableStateFlow<Set<String>>(emptySet())
    val open: StateFlow<Set<String>> = _open
    private var leftAt = 0L
    private var loaded = false
    @Volatile var asking = false
        private set

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        _on.value = prefs(c).getBoolean("on", false)
        _books.value = prefs(c).getStringSet("books", emptySet())!!.toSet()
        _locked.value = _on.value && canUse(c)
    }

    /** False when the phone has no screen lock to check with. */
    fun canUse(c: Context) = BiometricManager.from(c).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS

    fun setOn(c: Context, on: Boolean) { prefs(c).edit().putBoolean("on", on).apply(); _on.value = on; if (!on) _locked.value = false }

    fun isLocked(key: String) = key in _books.value && key !in _open.value
    fun setBook(c: Context, key: String, on: Boolean) {
        val set = if (on) _books.value + key else _books.value - key
        prefs(c).edit().putStringSet("books", set).apply()
        if (on) unlockBook(key)
        _books.value = set
    }

    fun left() { if (!asking) leftAt = SystemClock.elapsedRealtime() }

    fun back(c: Context) {
        if (asking || leftAt == 0L || SystemClock.elapsedRealtime() - leftAt < GRACE_MS) return
        _open.value = emptySet()
        if (_on.value && canUse(c)) _locked.value = true
    }

    /** Shows the phone's own check. [ok] runs only when it passes. */
    fun ask(a: FragmentActivity, title: String, ok: () -> Unit) {
        if (!canUse(a)) { ok(); return }
        if (asking) return
        asking = true
        val prompt = BiometricPrompt(
            a, ContextCompat.getMainExecutor(a),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { asking = false; ok() }
                override fun onAuthenticationError(code: Int, msg: CharSequence) { asking = false }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder().setTitle(title).setAllowedAuthenticators(AUTH).build()
        runCatching { prompt.authenticate(info) }.onFailure { asking = false }
    }

    fun unlockApp() { _locked.value = false }
    fun unlockBook(key: String) { _open.value += key }

    /** Recent apps show a blank card while the lock is on. */
    fun hideInRecents(a: FragmentActivity) { if (Build.VERSION.SDK_INT >= 33) a.setRecentsScreenshotEnabled(!_on.value) }
}
