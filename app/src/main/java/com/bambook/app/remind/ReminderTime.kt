package com.bambook.app.remind

import com.bambook.app.ui.i18n.Strings
import java.time.ZonedDateTime

/** When the reminder rings and what it says. Pure Kotlin, so it can be tested without Android. */
object ReminderTime {
    /** The next time the clock shows [minute] (minutes after midnight), always later than [now]. */
    fun next(now: ZonedDateTime, minute: Int): ZonedDateTime {
        fun on(day: Long) = now.toLocalDate().plusDays(day).atStartOfDay().plusMinutes(minute.toLong()).atZone(now.zone)
        return on(0).takeIf { it.isAfter(now) } ?: on(1)
    }

    /** Minutes still missing from today's goal, 0 when it is reached. */
    fun left(doneMs: Long, goalMin: Int): Int = (goalMin - doneMs / 60_000).coerceAtLeast(0).toInt()

    fun minutes(n: Int, s: Strings): String = s.t(
        when {
            n == 1 -> "دقيقة واحدة"
            n == 2 -> "دقيقتان"
            n % 100 in 3..10 -> "$n دقائق"
            else -> "$n دقيقة"
        },
        if (n == 1) "1 minute" else "$n minutes",
    )

    /** Title and text of the notification. [book] is null when there is none to name, or when it is locked. */
    fun words(book: String?, doneMs: Long, goalMin: Int, s: Strings): Pair<String, String> {
        val left = minutes(left(doneMs, goalMin), s)
        val title = if (book == null) s.t("حان وقت القراءة", "Time to read") else s.t("تابع «$book»", "Go on with “$book”")
        val text = if (doneMs >= 60_000) s.t("المتبقي لإتمام هدف اليوم: $left", "$left left to reach today's goal") else s.t("هدف اليوم: $left", "Today's goal: $left")
        return title to text
    }
}
