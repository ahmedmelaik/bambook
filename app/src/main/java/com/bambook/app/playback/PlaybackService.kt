package com.bambook.app.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.LoudnessEnhancer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.bambook.app.BambookApp
import com.bambook.app.MainActivity
import com.bambook.app.data.ReadingStats
import com.bambook.app.widget.ContinueWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Background audiobook playback with lock-screen / notification controls, and the list of audiobooks for Android Auto. */
class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null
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
        session = MediaLibrarySession.Builder(this, player, CarLibrary(this, scope)).setSessionActivity(pending).build()

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) = savePosition()
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) return
                savePosition()
                scope.launch { delay(1500); ContinueWidget.refresh(this@PlaybackService) }
            }
        })
        AudioFx.load(this)
        scope.launch { AudioFx.skipSilence.collect { player.skipSilenceEnabled = it } }
        scope.launch { AudioFx.boostDb.collect { loudness(player) } }
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) = loudness(player)
        })

        // Periodically persist the listening position.
        scope.launch {
            val stats = (application as BambookApp).container.stats
            var last = android.os.SystemClock.elapsedRealtime()
            while (isActive) {
                delay(10_000)
                val now = android.os.SystemClock.elapsedRealtime()
                if (player.isPlaying) {
                    savePosition()
                    // The phone may sleep between two rounds, but never while it is playing.
                    stats.add(ReadingStats.LISTEN, (now - last).coerceAtMost(15_000))
                }
                last = now
                SleepTimer.tick(player)
            }
        }
    }

    private var enhancer: LoudnessEnhancer? = null
    private var enhancerSession = 0

    /** Raises quiet recordings. Some phones have no such effect: then the sound just stays as it is. */
    private fun loudness(player: ExoPlayer) {
        val db = AudioFx.boostDb.value
        val id = player.audioSessionId
        runCatching {
            if (enhancerSession != id) { enhancer?.release(); enhancer = null; enhancerSession = id }
            if (db == 0) { enhancer?.enabled = false; return }
            val e = enhancer ?: LoudnessEnhancer(id).also { enhancer = it }
            e.setTargetGain(db * 100)
            e.enabled = true
        }
    }

    private fun savePosition() {
        val player = session?.player ?: return
        val bookId = player.currentMediaItem?.mediaMetadata?.extras?.getLong(EXTRA_BOOK_ID, -1L) ?: -1L
        if (bookId <= 0) return
        val track = player.currentMediaItemIndex
        val pos = player.currentPosition
        val container = (application as BambookApp).container
        // Not in the service's own scope: that one is cancelled in onDestroy, and the last place would be lost.
        container.appScope.launch(Dispatchers.IO) { container.audio.savePosition(bookId, track, pos) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        savePosition()
        scope.cancel()
        runCatching { enhancer?.release() }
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
