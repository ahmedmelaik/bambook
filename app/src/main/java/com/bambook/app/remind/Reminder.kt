package com.bambook.app.remind

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bambook.app.BambookApp
import com.bambook.app.MainActivity
import com.bambook.app.R
import com.bambook.app.security.AppLock
import com.bambook.app.ui.i18n.AppLang
import com.bambook.app.widget.ContinueWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZonedDateTime

/** A daily notification at the time the reader chose. Quiet on days when the goal is already reached. */
object Reminder {
    internal const val TICK = "com.bambook.app.REMIND"
    private const val CHANNEL = "remind"
    private const val ID = 71

    private fun tick(c: Context) = PendingIntent.getBroadcast(
        c, 0, Intent(c, ReminderReceiver::class.java).setAction(TICK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Sets the next alarm, or takes it away when the reminder is off. The exact minute does not matter, so no special permission. */
    fun schedule(c: Context, minute: Int) {
        val alarms = c.getSystemService(AlarmManager::class.java) ?: return
        if (minute < 0) { alarms.cancel(tick(c)); return }
        val at = ReminderTime.next(ZonedDateTime.now(), minute).toInstant().toEpochMilli()
        runCatching { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, tick(c)) }
    }

    /** Whether the phone lets Bambook show it. */
    fun allowed(c: Context): Boolean {
        val m = c.getSystemService(NotificationManager::class.java) ?: return false
        return m.areNotificationsEnabled() && m.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    internal suspend fun ring(c: Context) {
        val box = (c.applicationContext as BambookApp).container
        val goal = box.settings.goalMin.value
        val today = LocalDate.now().toEpochDay()
        val done = box.database.statsDao().all().filter { it.day == today }.sumOf { it.ms }
        if (ReminderTime.left(done, goal) == 0) return
        AppLock.load(c)
        val book = box.database.bookDao().getAll().filter { it.lastOpenedAt > 0 && it.finishedAt == 0L }.maxByOrNull { it.lastOpenedAt }
        val named = book?.takeIf { !AppLock.on.value && !AppLock.isLocked("b${it.id}") }?.title
        val ar = box.settings.lang.value == AppLang.AR
        val (title, text) = ReminderTime.words(named, done, goal, ar)
        val m = c.getSystemService(NotificationManager::class.java) ?: return
        m.createNotificationChannel(NotificationChannel(CHANNEL, if (ar) "التذكير بالقراءة" else "Reading reminder", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            c, 12, Intent(c, MainActivity::class.java).setAction(ContinueWidget.ACTION).putExtra(ContinueWidget.TARGET, "continue")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_widget_book).setColor(0xFFF06A4A.toInt())
            .setContentTitle(title).setContentText(text).setContentIntent(open).setAutoCancel(true).setCategory(Notification.CATEGORY_REMINDER).build()
        runCatching { m.notify(ID, n) }
    }

    /** The book is open: the reminder has done its work. */
    fun dismiss(c: Context) { c.getSystemService(NotificationManager::class.java)?.cancel(ID) }
}

/** Rings the reminder, and sets it again after the phone restarted, the app was updated or the clock changed. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as BambookApp
        val minute = app.container.settings.remindAt.value
        Reminder.schedule(app, minute)
        if (intent.action != Reminder.TICK || minute < 0) return
        val pending = goAsync()
        app.container.appScope.launch(Dispatchers.IO) { try { runCatching { Reminder.ring(app) } } finally { pending.finish() } }
    }
}
