package com.bambook.app.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.bambook.app.BambookApp
import com.bambook.app.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Background audiobook playback with lock-screen / notification controls. */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            // Lets us seek in files that carry no index (some MP3, AAC and AMR files).
            .setMediaSourceFactory(DefaultMediaSourceFactory(this, DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(15_000)
            .setSeekForwardIncrementMs(30_000)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        val intent = Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP }
        val pending = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, player).setSessionActivity(pending).build()

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) = savePosition()
            override fun onIsPlayingChanged(isPlaying: Boolean) { if (!isPlaying) savePosition() }
        })
        // Periodically persist the listening position.
        scope.launch {
            while (isActive) {
                delay(10_000)
                if (player.isPlaying) savePosition()
                SleepTimer.tick(player)
            }
        }
    }

    private fun savePosition() {
        val player = session?.player ?: return
        val bookId = player.currentMediaItem?.mediaMetadata?.extras?.getLong(EXTRA_BOOK_ID, -1L) ?: -1L
        if (bookId <= 0) return
        val track = player.currentMediaItemIndex
        val pos = player.currentPosition
        val repo = (application as BambookApp).container.audio
        scope.launch(Dispatchers.IO) { repo.savePosition(bookId, track, pos) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        savePosition()
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_BOOK_ID = "bambook.bookId"
    }
}

/** Simple sleep timer shared between UI and service. */
object SleepTimer {
    @Volatile var endsAt: Long = 0L
    fun set(minutes: Int) { endsAt = if (minutes <= 0) 0 else System.currentTimeMillis() + minutes * 60_000L }
    fun remainingMs(): Long = (endsAt - System.currentTimeMillis()).coerceAtLeast(0)
    fun tick(player: Player) {
        if (endsAt != 0L && System.currentTimeMillis() >= endsAt) {
            endsAt = 0L
            player.pause()
        }
    }
}
