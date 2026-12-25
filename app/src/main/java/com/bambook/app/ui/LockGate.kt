package com.bambook.app.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import com.bambook.app.security.AppLock
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam

tailrec fun Context.fragmentActivity(): FragmentActivity? = this as? FragmentActivity ?: (this as? ContextWrapper)?.baseContext?.fragmentActivity()

/** What stands in front of the app, or of a locked book, until the phone's lock is passed. */
@Composable
fun LockedScreen(title: String, message: String, onOpen: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val activity = remember { context.fragmentActivity() }
    fun ask() { activity?.let { AppLock.ask(it, title) { onOpen() } } ?: onOpen() }
    LaunchedEffect(Unit) { ask() }
    Box(
        Modifier.fillMaxSize().background(Bam.Cream).clickable(remember { MutableInteractionSource() }, null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(32.dp)) {
            Box(Modifier.size(84.dp).background(Bam.CoralSoft, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Lock, null, tint = Bam.Coral, modifier = Modifier.size(38.dp))
            }
            Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(message, color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            PillButton(s.t("فتح", "Unlock"), Icons.Rounded.LockOpen) { ask() }
        }
    }
}

/** Shows [content] once the book [key] is not locked or the reader passed the lock. */
@Composable
fun BookGate(key: String, content: @Composable () -> Unit) {
    val s = LocalStrings.current
    val books by AppLock.books.collectAsStateWithLifecycle()
    val open by AppLock.open.collectAsStateWithLifecycle()
    val app by AppLock.locked.collectAsStateWithLifecycle()
    // Closes again when the app was left for a while, also while the book is on the screen.
    if (key !in books || key in open) content()
    // The app's own lock is asked first, one question at a time.
    else if (app) Box(Modifier.fillMaxSize().background(Bam.Cream))
    else LockedScreen(s.t("هذا الكتاب مقفل", "This book is locked"), s.t("استخدم قفل هاتفك لفتحه.", "Use your phone's lock to open it.")) { AppLock.unlockBook(key) }
}

/** A switch that locks one book; turning it off asks for the lock first. */
@Composable
fun BookLockSwitch(key: String) {
    val s = LocalStrings.current
    val context = LocalContext.current
    if (!remember { AppLock.canUse(context) }) return
    val locked = AppLock.books.collectAsStateWithLifecycle().value
    val on = key in locked
    fun flip(want: Boolean) {
        if (want) AppLock.setBook(context, key, true)
        else context.fragmentActivity()?.let { a -> AppLock.ask(a, s.t("إلغاء قفل الكتاب", "Unlock the book")) { AppLock.setBook(context, key, false) } }
    }
    androidx.compose.foundation.layout.Row(Modifier.clickable { flip(!on) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(s.t("قفل هذا الكتاب", "Lock this book"), style = MaterialTheme.typography.titleMedium)
            Text(s.t("يُطلب قفل الهاتف عند فتحه.", "Your phone's lock is asked when it opens."), color = Bam.Muted, style = MaterialTheme.typography.bodySmall)
        }
        androidx.compose.material3.Switch(
            on,
            ::flip,
            colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = Bam.Coral),
        )
    }
}

/** The lock part of the settings. */
@Composable
fun AppLockSection() {
    val s = LocalStrings.current
    val context = LocalContext.current
    val on = AppLock.on.collectAsStateWithLifecycle().value
    val can = remember { AppLock.canUse(context) }
    Text(s.t("القفل", "Lock"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
    fun flip(want: Boolean) {
        context.fragmentActivity()?.let { a -> AppLock.ask(a, if (want) s.t("تفعيل القفل", "Turn on the lock") else s.t("إيقاف القفل", "Turn off the lock")) { AppLock.setOn(context, want); AppLock.hideInRecents(a) } }
    }
    androidx.compose.foundation.layout.Row(Modifier.clickable(enabled = can || on) { flip(!on) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(s.t("قفل التطبيق", "Lock the app"), style = MaterialTheme.typography.titleMedium)
            Text(
                if (can) s.t("بالبصمة أو الوجه أو رمز الهاتف، عند الفتح وبعد دقيقة من مغادرته. ولقفل كتاب واحد افتح بياناته.", "With fingerprint, face or the phone's code, on opening and a minute after you leave. To lock one book, open its details.")
                else s.t("ضع قفلًا لشاشة هاتفك أولًا من إعدادات الهاتف.", "Set a screen lock on your phone first."),
                color = Bam.Muted, style = MaterialTheme.typography.bodySmall,
            )
        }
        androidx.compose.material3.Switch(
            on,
            ::flip,
            enabled = can || on,
            colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = Bam.Coral),
        )
    }
}
