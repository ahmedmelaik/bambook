package com.bambook.app.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.bambook.app.data.AudioBook
import com.bambook.app.data.AudioTrack
import androidx.media3.common.C
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import java.io.File

/** Why a file could not be played. */
enum class PlayError { ACCESS, FORMAT }

data class PlayerState(
    val bookId: Long = -1,
    val title: String = "",
    val bookTitle: String = "",
    val artist: String = "",
    val artworkPath: String? = null,
    val isPlaying: Boolean = false,
    val trackIndex: Int = 0,
    val trackCount: Int = 0,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val speed: Float = 1f,
    val sleepRemainingMs: Long = 0,
    val error: PlayError? = null,
)

/** The chapters of an audiobook as the player takes them. */
internal fun bookItems(book: AudioBook, tracks: List<AudioTrack>): List<MediaItem> {
    val art = book.coverPath?.let { Uri.fromFile(File(it)) }
    return tracks.map { t ->
        MediaItem.Builder()
            .setUri(t.uri)
            .setMediaId("${t.uri}#${t.startMs}")
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder().setStartPositionMs(t.startMs)
                    .setEndPositionMs(if (t.endMs > 0) t.endMs else C.TIME_END_OF_SOURCE).build(),
            )
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(t.title)
                    .setAlbumTitle(book.title)
                    .setArtist(book.author.ifBlank { book.narrator })
                    .setArtworkUri(art)
                    .setExtras(Bundle().apply { putLong(PlaybackService.EXTRA_BOOK_ID, book.id) })
                    .build(),
            ).build()
    }
}

/** Chapter and time to go on from. A finished book starts over instead of stopping at once. */
internal fun placeIn(book: AudioBook, count: Int): Pair<Int, Long> =
    if (book.progress >= 0.999f) 0 to 0L else book.currentTrack.coerceIn(0, (count - 1).coerceAtLeast(0)) to book.positionMs

/** Where a skip lands. While the length is still unknown (below 0) there is no end to stop at. */
internal fun skipTarget(at: Long, delta: Long, duration: Long): Long = (at + delta).coerceAtLeast(0).let { if (duration > 0) it.coerceAtMost(duration) else it }

/** App-wide connection to [PlaybackService]. */
object PlayerConnection {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var controller: MediaController? = null
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state
    private var artwork: String? = null
    private var bookTitle: String = ""

    private val connecting = Mutex()
    private var ticker: Job? = null

    suspend fun connect(context: Context): MediaController = connecting.withLock {
        controller?.let { if (it.isConnected) return it }
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val c = MediaController.Builder(context.applicationContext, token).setListener(object : MediaController.Listener {
            // Android may stop the service while the app stays in memory: forget it, or Play would talk to nobody.
            override fun onDisconnected(controller: MediaController) {
                if (this@PlayerConnection.controller === controller) {
                    this@PlayerConnection.controller = null
                    _state.value = PlayerState()
                }
            }
        }).buildAsync().await()
        controller = c
        c.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = publish()
        })
        if (ticker == null) ticker = scope.launch {
            while (true) {
                publish()
                delay(500)
            }
        }
        c
    }

    private fun publish() {
        val c = controller ?: return
        val md = c.currentMediaItem?.mediaMetadata
        _state.value = PlayerState(
            bookId = md?.extras?.getLong(PlaybackService.EXTRA_BOOK_ID, -1L) ?: -1L,
            title = md?.title?.toString().orEmpty(),
            bookTitle = md?.albumTitle?.toString() ?: bookTitle,
            artist = md?.artist?.toString().orEmpty(),
            artworkPath = md?.artworkUri?.takeIf { it.scheme == "file" }?.path ?: artwork,
            isPlaying = c.isPlaying,
            trackIndex = c.currentMediaItemIndex,
            trackCount = c.mediaItemCount,
            positionMs = c.currentPosition.coerceAtLeast(0),
            durationMs = c.duration.takeIf { it > 0 } ?: 0,
            speed = c.playbackParameters.speed,
            sleepRemainingMs = SleepTimer.remainingMs(),
            error = c.playerError?.let { if (it.errorCode in 2000..2999) PlayError.ACCESS else PlayError.FORMAT },
        )
    }

    /** Load a book (if not already loaded) and start playing from its saved position. */
    fun play(context: Context, book: AudioBook, tracks: List<AudioTrack>, startTrack: Int? = null, startMs: Long = 0) {
        if (tracks.isEmpty()) return
        scope.launch {
            val c = connect(context)
            val loaded = _state.value.bookId == book.id && c.mediaItemCount == tracks.size
            // After an error the player is idle and its file links may be old: load the book again.
            val ready = loaded && c.playbackState != Player.STATE_IDLE
            if (ready && startTrack == null) { resume(c); return@launch }
            artwork = book.coverPath
            bookTitle = book.title
            val items = bookItems(book, tracks)
            if (ready && startTrack != null) {
                c.seekTo(startTrack, startMs); c.play(); return@launch
            }
            val (idx, pos) = if (startTrack != null) startTrack.coerceIn(0, items.size - 1) to startMs else placeIn(book, items.size)
            AudioFx.boostDb.value = book.boostDb
            c.setMediaItems(items, idx, pos)
            c.playbackParameters = PlaybackParameters(book.playbackSpeed)
            c.prepare()
            c.play()
        }
    }

    private fun resume(c: MediaController) {
        if (c.playbackState == Player.STATE_ENDED) c.seekTo(0, 0L)
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.play()
    }

    fun toggle() { controller?.let { if (it.isPlaying) it.pause() else resume(it) } }
    /** Stop if one of these books is loaded (it was removed or split). */
    fun release(bookIds: List<Long>) {
        if (_state.value.bookId in bookIds) scope.launch { controller?.run { stop(); clearMediaItems() }; publish() }
    }
    fun seekTo(ms: Long) { controller?.seekTo(ms) }
    fun skip(deltaMs: Long) {
        controller?.let { it.seekTo(skipTarget(it.currentPosition, deltaMs, it.duration)) }
    }
    fun next() { controller?.seekToNextMediaItem() }
    fun previous() { controller?.let { if (it.currentPosition > 5000) it.seekTo(0) else it.seekToPreviousMediaItem() } }
    fun setSpeed(speed: Float) { controller?.playbackParameters = PlaybackParameters(speed) }
    fun setSleep(minutes: Int) { SleepTimer.set(minutes); publish() }
}
