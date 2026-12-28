package com.bambook.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "books", indices = [Index(value = ["uri"], unique = true)])
data class Book(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uri: String,
    val fileName: String,
    val title: String,
    val author: String = "",
    val format: String,
    val coverPath: String? = null,
    val sizeBytes: Long = 0,
    val addedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = 0,
    /** 0f..1f overall progress, used for the progress bars. */
    val progress: Float = 0f,
    /** Format-specific location, e.g. "12" (page) or "3:0.42" (chapter:scroll). */
    val position: String = "",
    val favorite: Boolean = false,
    /** Series / collection name, empty when the book is standalone. */
    @ColumnInfo(defaultValue = "") val series: String = "",
    /** Position inside the series (1, 2, 2.5 …). */
    val seriesIndex: Float? = null,
    @ColumnInfo(defaultValue = "") val description: String = "",
    @ColumnInfo(defaultValue = "") val genre: String = "",
    @ColumnInfo(defaultValue = "") val year: String = "",
    /** When the book was first finished, 0 = not yet. */
    @ColumnInfo(defaultValue = "0") val finishedAt: Long = 0,
    /** The same book as an audiobook ([AudioBook.id]), 0 = not linked. */
    @ColumnInfo(defaultValue = "0") val audioId: Long = 0,
    /** Opened from another app and not added to the library: no list shows it, and it goes away after a while. */
    @ColumnInfo(defaultValue = "0") val guest: Boolean = false,
)

@Entity(tableName = "audiobooks", indices = [Index(value = ["folderUri"], unique = true)])
data class AudioBook(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Document URI of the book folder (inside a granted tree). */
    val folderUri: String,
    val title: String,
    val author: String = "",
    val narrator: String = "",
    val description: String = "",
    val genre: String = "",
    val year: String = "",
    val coverPath: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val lastPlayedAt: Long = 0,
    val currentTrack: Int = 0,
    val positionMs: Long = 0,
    val totalDurationMs: Long = 0,
    val playbackSpeed: Float = 1f,
    /** 0f..1f overall listening progress. */
    val progress: Float = 0f,
    /** Series name, empty when the audiobook is standalone. */
    @ColumnInfo(defaultValue = "") val series: String = "",
    val seriesIndex: Float? = null,
    @ColumnInfo(defaultValue = "0") val finishedAt: Long = 0,
    /** Extra loudness in dB for quiet recordings. */
    @ColumnInfo(defaultValue = "0") val boostDb: Int = 0,
)

@Entity(tableName = "audio_tracks", indices = [Index("bookId")])
data class AudioTrack(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val uri: String,
    val title: String,
    val trackIndex: Int,
    val durationMs: Long = 0,
    /** Part of the file this chapter covers (M4B chapters); endMs 0 = until the end of the file. */
    @ColumnInfo(defaultValue = "0") val startMs: Long = 0,
    @ColumnInfo(defaultValue = "0") val endMs: Long = 0,
)

@Entity(tableName = "audio_roots")
data class AudioRoot(
    @PrimaryKey val treeUri: String,
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "bookmarks", indices = [Index("bookId")])
data class Bookmark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    /** Same format as [Book.position]. */
    val position: String,
    /** A short text snippet or "Page 12". */
    val label: String,
    val progress: Float,
    val createdAt: Long = System.currentTimeMillis(),
)

/** A saved moment in an audiobook. It points into the file, so it survives a change of the chapter list. */
@Entity(tableName = "audio_marks", indices = [Index("bookId")])
data class AudioMark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val uri: String,
    /** Time from the start of the file, not of the chapter. */
    val atMs: Long,
    /** Chapter title at the time of saving. */
    val label: String,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

/** Marked text in a book. [start] and [end] count characters of the chapter's text; a page note in a PDF has no text. */
@Entity(tableName = "highlights", indices = [Index("bookId")])
data class Highlight(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    /** Chapter index, or the page of a PDF. */
    val chapter: Int,
    val start: Int,
    val end: Int,
    val quote: String,
    val color: Int = 0,
    val note: String = "",
    val label: String = "",
    val progress: Float = 0f,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Reading and listening time of one day. [day] is the epoch day in the phone's time zone, [kind] is "read" or "listen". */
@Entity(tableName = "daily_time", primaryKeys = ["day", "kind"])
data class DailyTime(val day: Long, val kind: String, val ms: Long)
