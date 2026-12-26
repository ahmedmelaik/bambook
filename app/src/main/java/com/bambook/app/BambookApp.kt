package com.bambook.app

import android.app.Application
import com.bambook.app.data.AppDatabase
import com.bambook.app.data.AppSettings
import com.bambook.app.data.AudioRepository
import com.bambook.app.data.Backup
import com.bambook.app.data.BookRepository
import com.bambook.app.data.ReadingStats
import com.bambook.app.data.EnrichSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class BambookApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        com.bambook.app.ui.i18n.Translations.init(this)
        container = AppContainer(this)
        com.bambook.app.remind.Reminder.schedule(this, container.settings.remindAt.value)
    }
}

/** Tiny manual DI container – the app is small enough not to need Hilt. */
class AppContainer(app: Application) {
    val context: android.content.Context = app
    val database: AppDatabase = AppDatabase.create(app)
    val settings = AppSettings(app)
    val books = BookRepository(app, database.bookDao(), database.bookmarkDao(), database.markDao())
    val audio = AudioRepository(app, database.audioDao(), database.markDao())
    val stats = ReadingStats(database.statsDao())
    val backup = Backup(app, database, audio, settings).also { b ->
        books.onAdded = { b.applyWaiting() }
        audio.onAdded = { b.applyWaiting() }
        audio.onReplaced = { old, new -> books.relink(old, new) }
    }
    /** Work that must survive leaving a screen (imports, scans). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val enrich = EnrichSession(app, books, audio, appScope)
}
