package com.bambook.app.ui.reader

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.bambook.app.MainActivity

/**
 * Hosts the media session of an EPUB 3 book's own narration ([ReadAlong]), so it goes on with the screen off and has
 * controls in the notification and on the lock screen. The player belongs to [ReadAlong]; this only shows it.
 */
class ReadAlongService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        val along = ReadAlong.current ?: run { stopSelf(); return }
        val intent = Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP }
        val pending = PendingIntent.getActivity(this, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, along.sessionPlayer).setId("readalong").setSessionActivity(pending).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        ReadAlong.current?.pause()
        stopSelf()
    }

    override fun onDestroy() {
        session?.release()
        session = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var instance: ReadAlongService? = null

        /** The book closed or its narration was closed: take the notification away. */
        fun end() {
            instance?.let { s ->
                s.session?.release()
                s.session = null
                s.stopSelf()
            }
        }
    }
}
