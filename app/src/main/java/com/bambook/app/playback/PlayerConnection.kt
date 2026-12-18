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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import java.io.File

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
)

/** App-wide connection to [PlaybackService]. */
object PlayerConnection {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var controller: MediaController? = null
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state
    private var artwork: String? = null
    private var bookTitle: String = ""

    suspend fun connect(context: Context): MediaController {
        controller?.let { if (it.isConnected) return it }
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val c = MediaController.Builder(context.applicationContext, token).buildAsync().await()
        controller = c
        c.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = publish()
        })
        scope.launch {
            while (true) {
                publish()
                delay(500)
            }
        }
        return c
    }

    private fun publish() {
        val c = controller ?: return
        val md = c.currentMediaItem?.mediaMetadata
        _state.value = PlayerState(
            bookId = md?.extras?.getLong(PlaybackService.EXTRA_BOOK_ID, -1L) ?: -1L,
            title = md?.title?.toString().orEmpty(),
            bookTitle = md?.albumTitle?.toString() ?: bookTitle,
            artist = md?.artist?.toString().orEmpty(),
            artworkPath = artwork,
            isPlaying = c.isPlaying,
            trackIndex = c.currentMediaItemIndex,
            trackCount = c.mediaItemCount,
            positionMs = c.currentPosition.coerceAtLeast(0),
            durationMs = c.duration.takeIf { it > 0 } ?: 0,
            speed = c.playbackParameters.speed,
            sleepRemainingMs = SleepTimer.remainingMs(),
        )
    }

    /** Load a book (if not already loaded) and start playing from its saved position. */
    fun play(context: Context, book: AudioBook, tracks: List<AudioTrack>, startTrack: Int? = null) {
        if (tracks.isEmpty()) return
        scope.launch {
            val c = connect(context)
            val loaded = _state.value.bookId == book.id && c.mediaItemCount == tracks.size
            if (loaded && startTrack == null) { c.play(); return@launch }
            artwork = book.coverPath
            bookTitle = book.title
            val art = book.coverPath?.let { Uri.fromFile(File(it)) }
            val items = tracks.map { t ->
                MediaItem.Builder()
                    .setUri(t.uri)
                    .setMediaId(t.uri)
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
            if (loaded && startTrack != null) {
                c.seekTo(startTrack, 0); c.play(); return@launch
            }
            val idx = (startTrack ?: book.currentTrack).coerceIn(0, items.size - 1)
            val pos = if (startTrack == null) book.positionMs else 0L
            c.setMediaItems(items, idx, pos)
            c.playbackParameters = PlaybackParameters(book.playbackSpeed)
            c.prepare()
            c.play()
        }
    }

    fun toggle() { controller?.let { if (it.isPlaying) it.pause() else it.play() } }
    fun seekTo(ms: Long) { controller?.seekTo(ms) }
    fun skip(deltaMs: Long) {
        controller?.let { it.seekTo((it.currentPosition + deltaMs).coerceIn(0, maxOf(0, it.duration))) }
    }
    fun next() { controller?.seekToNextMediaItem() }
    fun previous() { controller?.let { if (it.currentPosition > 5000) it.seekTo(0) else it.seekToPreviousMediaItem() } }
    fun setSpeed(speed: Float) { controller?.playbackParameters = PlaybackParameters(speed) }
    fun setSleep(minutes: Int) { SleepTimer.set(minutes); publish() }
}
