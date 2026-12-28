package com.bambook.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books WHERE guest = 0 ORDER BY CASE WHEN lastOpenedAt = 0 THEN addedAt ELSE lastOpenedAt END DESC")
    fun observeAll(): Flow<List<Book>>

    @Query("SELECT * FROM books WHERE id = :id")
    fun observe(id: Long): Flow<Book?>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun get(id: Long): Book?

    /** The library; files that are only being looked at are not in it. */
    @Query("SELECT * FROM books WHERE guest = 0")
    suspend fun getAll(): List<Book>

    @Query("UPDATE books SET series = :series, seriesIndex = :index WHERE id = :id")
    suspend fun setSeries(id: Long, series: String, index: Float?)

    @Query("SELECT * FROM books WHERE uri = :uri")
    suspend fun getByUri(uri: String): Book?

    /** Books of the library that seem to be the same file. */
    @Query("SELECT * FROM books WHERE guest = 0 AND fileName = :name AND sizeBytes = :size")
    suspend fun twins(name: String, size: Long): List<Book>

    @Query("UPDATE books SET guest = 0, addedAt = :time WHERE id = :id")
    suspend fun keep(id: Long, time: Long = System.currentTimeMillis())

    @Query("SELECT * FROM books WHERE guest = 1 AND MAX(addedAt, lastOpenedAt) < :time")
    suspend fun guestsBefore(time: Long): List<Book>

    /** The book whose audiobook this is. */
    @Query("SELECT * FROM books WHERE audioId = :audioId LIMIT 1")
    fun observeLinked(audioId: Long): Flow<Book?>

    @Query("UPDATE books SET audioId = :audioId WHERE id = :id")
    suspend fun setAudio(id: Long, audioId: Long)

    @Query("UPDATE books SET audioId = :to WHERE audioId = :from")
    suspend fun relink(from: Long, to: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(book: Book): Long

    @Update
    suspend fun update(book: Book)

    @Delete
    suspend fun delete(book: Book)

    @Query(
        "UPDATE books SET progress = :progress, position = :position, lastOpenedAt = :time, " +
            "finishedAt = CASE WHEN :progress >= 0.98 AND finishedAt = 0 THEN :time ELSE finishedAt END WHERE id = :id",
    )
    suspend fun saveProgress(id: Long, progress: Float, position: String, time: Long = System.currentTimeMillis())
}

@Dao
interface AudioDao {
    @Query("SELECT * FROM audiobooks ORDER BY CASE WHEN lastPlayedAt = 0 THEN addedAt ELSE lastPlayedAt END DESC")
    fun observeBooks(): Flow<List<AudioBook>>

    @Query("SELECT * FROM audiobooks WHERE id = :id")
    fun observeBook(id: Long): Flow<AudioBook?>

    @Query("SELECT * FROM audiobooks WHERE id = :id")
    suspend fun getBook(id: Long): AudioBook?

    @Query("SELECT * FROM audiobooks")
    suspend fun allBooks(): List<AudioBook>

    @Query("SELECT * FROM audiobooks WHERE folderUri = :uri")
    suspend fun getByFolder(uri: String): AudioBook?

    @Query("UPDATE audiobooks SET series = :series, seriesIndex = :index WHERE id = :id")
    suspend fun setSeries(id: Long, series: String, index: Float?)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBook(book: AudioBook): Long

    @Update
    suspend fun updateBook(book: AudioBook)

    @Delete
    suspend fun deleteBook(book: AudioBook)

    @Query("SELECT * FROM audio_tracks WHERE bookId = :bookId ORDER BY trackIndex")
    fun observeTracks(bookId: Long): Flow<List<AudioTrack>>

    @Query("SELECT * FROM audio_tracks WHERE bookId = :bookId ORDER BY trackIndex")
    suspend fun getTracks(bookId: Long): List<AudioTrack>

    @Query("DELETE FROM audio_tracks WHERE bookId = :bookId")
    suspend fun deleteTracks(bookId: Long)

    @Insert
    suspend fun insertTracks(tracks: List<AudioTrack>)

    @Query(
        "UPDATE audiobooks SET currentTrack = :track, positionMs = :pos, progress = :progress, lastPlayedAt = :time, " +
            "finishedAt = CASE WHEN :progress >= 0.98 AND finishedAt = 0 THEN :time ELSE finishedAt END WHERE id = :id",
    )
    suspend fun savePosition(id: Long, track: Int, pos: Long, progress: Float, time: Long = System.currentTimeMillis())

    @Query("SELECT * FROM audio_roots")
    suspend fun getRoots(): List<AudioRoot>

    @Query("SELECT * FROM audio_roots")
    fun observeRoots(): Flow<List<AudioRoot>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoot(root: AudioRoot)

    @Delete
    suspend fun deleteRoot(root: AudioRoot)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY progress")
    fun observe(bookId: Long): Flow<List<Bookmark>>

    @Insert
    suspend fun insert(b: Bookmark): Long

    @Delete
    suspend fun delete(b: Bookmark)

    @Query("SELECT * FROM bookmarks")
    suspend fun all(): List<Bookmark>

    @Query("DELETE FROM bookmarks WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)
}

/** Audio marks and text highlights. */
@Dao
interface MarkDao {
    @Query("SELECT * FROM audio_marks WHERE bookId = :bookId ORDER BY uri, atMs")
    fun observeAudio(bookId: Long): Flow<List<AudioMark>>

    @Query("SELECT * FROM audio_marks")
    suspend fun allAudio(): List<AudioMark>

    @Upsert
    suspend fun saveAudio(m: AudioMark)

    @Delete
    suspend fun deleteAudio(m: AudioMark)

    @Query("DELETE FROM audio_marks WHERE bookId = :bookId")
    suspend fun deleteAudioOf(bookId: Long)

    @Query("SELECT * FROM highlights WHERE bookId = :bookId ORDER BY chapter, start")
    fun observeHighlights(bookId: Long): Flow<List<Highlight>>

    @Query("SELECT * FROM highlights WHERE bookId NOT IN (SELECT id FROM books WHERE guest = 1) ORDER BY createdAt DESC")
    fun observeAllHighlights(): Flow<List<Highlight>>

    @Query("SELECT * FROM highlights")
    suspend fun allHighlights(): List<Highlight>

    @Upsert
    suspend fun saveHighlight(h: Highlight): Long

    @Delete
    suspend fun deleteHighlight(h: Highlight)

    @Query("DELETE FROM highlights WHERE bookId = :bookId")
    suspend fun deleteHighlightsOf(bookId: Long)
}

@Dao
interface StatsDao {
    @Query("SELECT * FROM daily_time")
    fun observe(): Flow<List<DailyTime>>

    @Query("SELECT * FROM daily_time")
    suspend fun all(): List<DailyTime>

    @Query("INSERT OR IGNORE INTO daily_time (day, kind, ms) VALUES (:day, :kind, 0)")
    suspend fun open(day: Long, kind: String)

    @Query("UPDATE daily_time SET ms = ms + :ms WHERE day = :day AND kind = :kind")
    suspend fun plus(day: Long, kind: String, ms: Long)

    /** Keeps the larger of the stored and the given time. */
    @Query("UPDATE daily_time SET ms = MAX(ms, :ms) WHERE day = :day AND kind = :kind")
    suspend fun atLeast(day: Long, kind: String, ms: Long)
}
