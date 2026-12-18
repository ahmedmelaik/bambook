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
