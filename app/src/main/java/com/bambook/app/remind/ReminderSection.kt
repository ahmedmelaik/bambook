package com.bambook.app.remind

import android.content.Intent
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bambook.app.AppContainer
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.reader.Toggle
import com.bambook.app.ui.theme.Bam
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val DEFAULT_TIME = 21 * 60

/** Settings: the daily reminder and its time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderSection(container: AppContainer) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val at by container.settings.remindAt.collectAsStateWithLifecycle()
    val goal by container.settings.goalMin.collectAsStateWithLifecycle()
    var last by remember { mutableStateOf(if (at >= 0) at else DEFAULT_TIME) }
    var picking by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) { allowed = Reminder.allowed(context); onPauseOrDispose { } }
    fun set(minute: Int) {
        if (minute >= 0) last = minute
        container.settings.setRemindAt(minute)
        Reminder.schedule(context, minute)
    }
    val h24 = DateFormat.is24HourFormat(context)

    Text(s.t("التذكير بالقراءة", "Reading reminder"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
    Text(
        s.t("إشعار يومي في الوقت الذي تختاره، ولا يظهر إذا أتممت هدف اليوم ($goal دقيقة).", "One notification a day at the time you choose. It stays away when today's goal ($goal min) is already reached."),
        color = Bam.Muted, style = MaterialTheme.typography.bodyMedium,
    )
    Toggle(s.t("ذكّرني كل يوم", "Remind me every day"), at >= 0) { set(if (it) last else -1) }
    if (at >= 0) {
        val time = LocalTime.of(at / 60, at % 60).format(DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm a", if (s.isAr) Locale("ar") else Locale.ENGLISH))
        PillButton(s.t("الوقت: ", "Time: ") + time, Icons.Rounded.Schedule, dark = false) { picking = true }
        if (!allowed) {
            Text(s.t("إشعارات Pickbook متوقفة في هاتفك، فلن يظهر التذكير.", "Notifications for Pickbook are off on your phone, so the reminder cannot show."), color = Bam.Coral, style = MaterialTheme.typography.bodyMedium)
            PillButton(s.t("السماح بالإشعارات", "Allow notifications"), Icons.Rounded.Notifications, dark = false) {
                runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
            }
        }
    }
    if (picking) {
        val state = rememberTimePickerState(last / 60, last % 60, h24)
        AlertDialog(
            onDismissRequest = { picking = false }, containerColor = Bam.Paper,
            title = { Text(s.t("وقت التذكير", "Reminder time")) },
            text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state) } },
            confirmButton = { TextButton({ picking = false; set(state.hour * 60 + state.minute) }) { Text(s.t("حفظ", "Save")) } },
            dismissButton = { TextButton({ picking = false }) { Text(s.t("إلغاء", "Cancel")) } },
        )
    }
}
