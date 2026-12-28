package com.bambook.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Book::class, AudioBook::class, AudioTrack::class, AudioRoot::class, Bookmark::class, AudioMark::class, Highlight::class, DailyTime::class],
    version = 7,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun audioDao(): AudioDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun markDao(): MarkDao
    abstract fun statsDao(): StatsDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN series TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE books ADD COLUMN seriesIndex REAL")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `bookmarks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bookId` INTEGER NOT NULL, " +
                        "`position` TEXT NOT NULL, `label` TEXT NOT NULL, `progress` REAL NOT NULL, `createdAt` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bookmarks_bookId` ON `bookmarks` (`bookId`)")
            }
        }

        /** Series for audiobooks. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE audiobooks ADD COLUMN series TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE audiobooks ADD COLUMN seriesIndex REAL")
            }
        }

        /** Chapters inside one audio file. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE audio_tracks ADD COLUMN startMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE audio_tracks ADD COLUMN endMs INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Details for ebooks (audiobooks already had them). */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (c in listOf("description", "genre", "year")) db.execSQL("ALTER TABLE books ADD COLUMN $c TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Audio marks, highlights, daily time, finish dates, linked books and loudness. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN finishedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE books ADD COLUMN audioId INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE audiobooks ADD COLUMN finishedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE audiobooks ADD COLUMN boostDb INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE books SET finishedAt = lastOpenedAt WHERE progress >= 0.98")
                db.execSQL("UPDATE audiobooks SET finishedAt = lastPlayedAt WHERE progress >= 0.98")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `audio_marks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bookId` INTEGER NOT NULL, " +
                        "`uri` TEXT NOT NULL, `atMs` INTEGER NOT NULL, `label` TEXT NOT NULL, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audio_marks_bookId` ON `audio_marks` (`bookId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `highlights` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bookId` INTEGER NOT NULL, " +
                        "`chapter` INTEGER NOT NULL, `start` INTEGER NOT NULL, `end` INTEGER NOT NULL, `quote` TEXT NOT NULL, `color` INTEGER NOT NULL, " +
                        "`note` TEXT NOT NULL, `label` TEXT NOT NULL, `progress` REAL NOT NULL, `createdAt` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_highlights_bookId` ON `highlights` (`bookId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `daily_time` (`day` INTEGER NOT NULL, `kind` TEXT NOT NULL, `ms` INTEGER NOT NULL, PRIMARY KEY(`day`, `kind`))")
            }
        }

        /** Files opened from outside that are not in the library. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE books ADD COLUMN guest INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "bambook.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                .build()
    }
}
