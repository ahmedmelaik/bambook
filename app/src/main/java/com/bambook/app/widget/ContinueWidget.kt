package com.bambook.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.widget.RemoteViews
import com.bambook.app.BambookApp
import com.bambook.app.MainActivity
import com.bambook.app.R
import com.bambook.app.ui.i18n.AppLang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

/** Home screen widget: the last book read or heard, its progress and one button to go on. */
open class ContinueWidget : AppWidgetProvider() {
    open val big = false

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        (context.applicationContext as BambookApp).container.appScope.launch(Dispatchers.IO) {
            try { runCatching { draw(context.applicationContext, manager, ids, big) } } finally { pending.finish() }
        }
    }

    companion object {
        /** Redraw after the reader closed the app or paused a book. Does nothing when no widget was placed. */
        fun refresh(context: Context) {
            val app = context.applicationContext as BambookApp
            val manager = AppWidgetManager.getInstance(app) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(app, ContinueWidget::class.java))
            if (ids.isNotEmpty()) app.container.appScope.launch(Dispatchers.IO) { runCatching { draw(app, manager, ids, false) } }
            val bigIds = manager.getAppWidgetIds(ComponentName(app, BigWidget::class.java))
            if (bigIds.isNotEmpty()) app.container.appScope.launch(Dispatchers.IO) { runCatching { draw(app, manager, bigIds, true) } }
        }

        private suspend fun draw(context: Context, manager: AppWidgetManager, ids: IntArray, big: Boolean) {
            val c = (context as BambookApp).container
            val ar = c.settings.lang.value == AppLang.AR
            val dark = when (c.settings.themeMode.value) {
                "dark" -> true
                "light" -> false
                else -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            }
            val book = c.books.observeAll().first().filter { it.lastOpenedAt > 0 }.maxByOrNull { it.lastOpenedAt }
            val audio = c.audio.observeBooks().first().filter { it.lastPlayedAt > 0 }.maxByOrNull { it.lastPlayedAt }
            val listen = audio != null && audio.lastPlayedAt > (book?.lastOpenedAt ?: 0)
            val title = if (listen) audio!!.title else book?.title
            val progress = if (listen) audio!!.progress else book?.progress ?: 0f
            val cover = if (listen) audio!!.coverPath else book?.coverPath
            val target = if (listen) "audio:${audio!!.id}" else if (book != null) "book:${book.id}" else ""

            val v = RemoteViews(context.packageName, if (big) R.layout.widget_big else R.layout.widget_continue)
            v.setInt(R.id.widget_root, "setBackgroundResource", if (dark) R.drawable.widget_bg_dark else R.drawable.widget_bg)
            v.setInt(R.id.widget_root, "setLayoutDirection", if (ar) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR)
            v.setTextColor(R.id.widget_title, if (dark) 0xFFECE6DC.toInt() else 0xFF1F2321.toInt())
            v.setTextColor(R.id.widget_label, if (dark) 0xFFA7A399.toInt() else 0xFF6F6B62.toInt())
            val percent = (progress * 100).toInt()
            v.setTextViewText(
                R.id.widget_label,
                when {
                    title == null -> "Pickbook"
                    listen -> if (ar) "تابع الاستماع • $percent%" else "Keep listening • $percent%"
                    else -> if (ar) "تابع القراءة • $percent%" else "Keep reading • $percent%"
                },
            )
            v.setTextViewText(R.id.widget_title, title ?: if (ar) "اختر كتابًا لتبدأ" else "Pick a book to start")
            v.setProgressBar(R.id.widget_progress, 100, percent, false)
            v.setViewVisibility(R.id.widget_progress, if (title == null) View.GONE else View.VISIBLE)
            v.setImageViewResource(R.id.widget_go, if (listen) R.drawable.ic_widget_play else R.drawable.ic_widget_book)
            if (big) {
                val author = if (listen) audio!!.author else book?.author.orEmpty()
                v.setTextViewText(R.id.widget_author, author)
                v.setViewVisibility(R.id.widget_author, if (author.isBlank()) View.GONE else View.VISIBLE)
                v.setTextColor(R.id.widget_author, if (dark) 0xFFA7A399.toInt() else 0xFF6F6B62.toInt())
                val today = java.time.LocalDate.now().toEpochDay()
                val minutes = (c.stats.observe().first().filter { it.day == today }.sumOf { it.ms } / 60_000).toInt()
                val goal = c.settings.goalMin.value
                val n = if (ar) arabic(minutes) else minutes.toString()
                val g = if (ar) arabic(goal) else goal.toString()
                v.setTextViewText(
                    R.id.widget_today,
                    if (minutes >= goal) (if (ar) "أتممت هدف اليوم: $n دقيقة" else "Today's goal done: $n min")
                    else if (ar) "اليوم: $n من $g دقيقة" else "Today: $n of $g min",
                )
                v.setTextColor(R.id.widget_today, if (dark) 0xFFECE6DC.toInt() else 0xFF1F2321.toInt())
                v.setProgressBar(R.id.widget_goal, goal, minutes.coerceAtMost(goal), false)
            }
            val picture = cover?.let { rounded(File(it), if (big) 360 else 240) }
            if (picture != null) v.setImageViewBitmap(R.id.widget_cover, picture) else v.setImageViewResource(R.id.widget_cover, R.mipmap.ic_launcher)
            v.setOnClickPendingIntent(R.id.widget_root, open(context, target, false))
            v.setOnClickPendingIntent(R.id.widget_go, open(context, target, true))
            manager.updateAppWidget(ids, v)
        }

        private fun open(context: Context, target: String, play: Boolean): PendingIntent {
            val i = Intent(context, MainActivity::class.java).setAction(ACTION).putExtra(TARGET, target).putExtra(PLAY, play)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            return PendingIntent.getActivity(context, if (play) 11 else 10, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        /** Small copy with round corners; a widget may only carry a limited amount of picture data. */
        private fun arabic(n: Int) = n.toString().map { if (it.isDigit()) '٠' + (it - '0') else it }.joinToString("")

        private fun rounded(f: File, h: Int = 240): Bitmap? {
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, size)
            if (size.outHeight <= 0) return null
            var step = 1
            while (size.outHeight / (step * 2) >= h) step *= 2
            val full = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = step }) ?: return null
            val w = (full.width * h / full.height).coerceIn(1, h * 4 / 3)
            val small = Bitmap.createScaledBitmap(full, w, h, true)
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(small, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            Canvas(out).drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), 30f, 30f, paint)
            return out
        }

        const val ACTION = "com.bambook.app.CONTINUE"
        const val TARGET = "target"
        const val PLAY = "play"
    }
}

/** The bigger square widget: a large cover, the book's progress and today's reading against the daily goal. */
class BigWidget : ContinueWidget() {
    override val big = true
}
