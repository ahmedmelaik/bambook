package com.bambook.app.speech

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.bambook.app.BambookApp
import com.bambook.app.MainActivity
import com.bambook.app.R
import com.bambook.app.data.ReadingStats
import com.bambook.app.formats.HtmlUtil
import com.bambook.app.formats.Sentence
import com.bambook.app.ui.i18n.AppLang
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** Reads a book aloud with the phone's own voice, with notification and headset controls. */
class SpeechService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val container get() = (application as BambookApp).container
    private var tts: TextToSpeech? = null
    private var ready = false
    private var noEngine = false
    private val speaker by lazy { NaturalSpeaker(this, scope) }

    /** Main language of the chapter, for lines without letters. */
    private var arabic = true
    private fun natural(s: Sentence): Voice? = Voices.pick(Voices.isArabic(s.text, arabic))
    private var session: MediaSession? = null
    private var wake: PowerManager.WakeLock? = null

    private var lines: List<Sentence> = emptyList()

    /** Who says what in [lines]. */
    private var cast: List<List<Part>> = emptyList()
    private var roles = Cast()
    private var sleep: Job? = null

    /** The parts of a sentence that are said differently; only one unless the characters have voices. */
    private fun partsOf(i: Int) = if (Voices.style.value == Style.CHARACTERS) cast[i] else listOf(Part(lines[i].text, Who.NARRATOR))
    private var index = 0

    /** Changes with every jump, so late messages of cancelled sentences are ignored. */
    private var round = 0
    private var loading: Job? = null

    private val audio by lazy { getSystemService(AUDIO_SERVICE) as AudioManager }
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes).setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener { if (it < 0) pause() }.build()
    }
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = pause()
    }

    private val state get() = Speech.mutable.value
    private fun set(change: SpeechState.() -> SpeechState) {
        Speech.mutable.value = state.change()
        session?.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP)
                .setState(if (state.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build(),
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, text("القراءة بصوت مسموع", "Reading aloud"), NotificationManager.IMPORTANCE_LOW),
        )
        session = MediaSession(this, "BambookSpeech").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = resume()
                override fun onPause() = pause()
                override fun onStop() = quit()
                override fun onSkipToNext() = jump(1)
                override fun onSkipToPrevious() = jump(-1)
            })
            isActive = true
        }
        wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bambook:speech")
            // Taken again for every sentence, let go once: without this the phone would stay awake for hours.
            .apply { setReferenceCounted(false) }
        ContextCompat.registerReceiver(this, unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
        Voices.load(this)
        Sayings.load(this)
        tts = TextToSpeech(this) { status ->
            scope.launch {
                if (status != TextToSpeech.SUCCESS) {
                    noEngine = true
                    if (state.playing && lines.getOrNull(index)?.let { natural(it) } == null) speak()
                    return@launch
                }
                ready = true
                tts?.setAudioAttributes(attributes)
                tts?.setOnUtteranceProgressListener(listener)
                if (state.playing && lines.getOrNull(index)?.let { natural(it) } == null) speak()
            }
        }
        scope.launch {
            var last = SystemClock.elapsedRealtime()
            while (true) {
                delay(10_000)
                val now = SystemClock.elapsedRealtime()
                if (state.playing && state.sentence != null) container.stats.add(ReadingStats.LISTEN, (now - last).coerceAtMost(15_000))
                last = now
            }
        }
    }

    private val listener = object : UtteranceProgressListener() {
        private fun with(id: String?, block: (Int) -> Unit) {
            val (r, i) = id.orEmpty().split(':').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 4 } ?: return
            scope.launch { if (r == round && state.playing) block(i) }
        }

        override fun onStart(id: String?) = with(id) { i ->
            if (id?.split(':')?.get(2) != "0") return@with
            begin(i)
            // The next sentence waits in the queue, so there is no gap.
            if (lines.getOrNull(i + 1)?.let { natural(it) } == null) queue(i + 1, TextToSpeech.QUEUE_ADD)
        }

        override fun onDone(id: String?) = with(id) { i ->
            if (id?.endsWith(":1") != true) return@with
            if (i >= lines.size - 1) chapterDone()
            else if (natural(lines[i + 1]) != null) { index = i + 1; speak() }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(id: String?) = onDone(id)
        override fun onError(id: String?, errorCode: Int) = onDone(id)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Started in the foreground every time: Android demands the notice within seconds.
        notice()
        when (intent?.action) {
            START -> openChapter(Speech.startChapter, Speech.startAt)
            TOGGLE -> if (state.playing) pause() else resume()
            NEXT -> jump(1)
            PREVIOUS -> jump(-1)
            RATE -> speak()
            CAST -> recast()
            SLEEP -> armSleep()
            else -> quit()
        }
        return START_NOT_STICKY
    }

    private fun openChapter(chapter: Int, at: Int, last: Boolean = false) {
        val book = Speech.book ?: return quit()
        round++
        speaker.stop()
        loading?.cancel()
        loading = scope.launch {
            var c = chapter
            var found: List<Sentence>
            // Chapters that hold only pictures are passed over.
            while (true) {
                if (c >= book.chapters) return@launch quit()
                found = withContext(Dispatchers.IO) { runCatching { book.sentences(c) }.getOrDefault(emptyList()) }
                if (found.isNotEmpty()) break
                c++
            }
            val who = castOf(book, c, found)
            lines = found
            cast = who.second
            roles = who.first
            arabic = HtmlUtil.looksRtl(found.joinToString(" ") { it.text })
            index = if (last) found.size - 1 else if (c == chapter) found.indexOfFirst { it.end > at }.coerceAtLeast(0) else 0
            set { copy(bookId = book.id, title = book.title, chapter = c, sentence = found[index]) }
            if (state.playing) speak()
            notice()
        }
    }

    private suspend fun castOf(book: SpeechBook, chapter: Int, found: List<Sentence>) = withContext(Dispatchers.Default) {
        val c = Cast.load(this@SpeechService, book.file)
        c to runCatching { c.fix(chapter, found, Dialogue.parts(found, c.known)) }.getOrElse { found.map { listOf(Part(it.text, Who.NARRATOR)) } }
    }

    /** The reader changed who speaks: say the current sentence again. */
    private fun recast() {
        val book = Speech.book ?: return
        val now = lines
        scope.launch {
            val who = castOf(book, state.chapter, now)
            if (now !== lines) return@launch
            cast = who.second
            roles = who.first
            if (state.playing) speak()
        }
    }

    private fun armSleep() {
        sleep?.cancel()
        val at = state.sleepAt
        if (at > 0) sleep = scope.launch { delay((at - SystemClock.elapsedRealtime()).coerceAtLeast(0)); rest() }
    }

    /** The sleep timer ran out. */
    private fun rest() {
        pause()
        set { copy(sleepAt = 0) }
    }

    /** After the last sentence of a chapter. */
    private fun chapterDone() {
        val stop = state.sleepAt == CHAPTER_END
        if (stop) rest()
        openChapter(state.chapter + 1, 0)
    }

    private fun jump(by: Int) {
        val to = index + by
        when {
            lines.isEmpty() -> Unit
            to >= lines.size -> openChapter(state.chapter + 1, 0)
            to < 0 -> if (state.chapter > 0) openChapter(state.chapter - 1, 0, last = true) else speakAt(0)
            else -> speakAt(to)
        }
    }

    private fun speakAt(i: Int) {
        index = i
        set { copy(sentence = lines[i]) }
        if (state.playing) speak()
    }

    private fun begin(i: Int) {
        index = i
        val s = lines.getOrNull(i) ?: return
        set { copy(sentence = s) }
        save(s)
    }

    /** (Re)start from [index], with the natural voice when there is one for the language. */
    private fun speak() {
        if (lines.isEmpty()) return
        val phone = natural(lines[index]) == null
        if (phone && noEngine) {
            set { copy(playing = false, error = SpeechError.NO_ENGINE) }
            notice()
            return
        }
        if (phone) {
            // Before the phone's voice is ready too, so a button pressed early is not lost.
            NaturalSpeaker.claimButtons()
            if (!ready) return
        }
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { pause(); return }
        wake?.acquire(4 * 3600_000L)
        round++
        speaker.stop()
        if (phone) {
            queue(index, TextToSpeech.QUEUE_FLUSH)
            return
        }
        tts?.stop()
        val r = round
        val until = (index until lines.size).firstOrNull { natural(lines[it]) == null } ?: lines.size
        // Copies, because the voice is prepared on another thread.
        val first = index
        val style = Voices.style.value
        val parts = (first until until).map { partsOf(it) }
        val voices = roles.roles
        val languages = (first until until).map { Voices.isArabic(lines[it].text, arabic) }
        speaker.speak(
            index, until, style, state.rate, { i -> parts.getOrNull(i - first)?.let { Casting.lines(it, languages[i - first], style, voices) } },
            onStart = { if (r == round && state.playing) begin(it) },
            onEnd = {
                if (r == round && state.playing) { if (until >= lines.size) chapterDone() else { index = until; speak() } }
            },
            onError = {
                // Go on with the phone's own voice.
                Voices.broken = true
                if (r == round && state.playing) speak()
            },
        )
    }

    private fun queue(i: Int, mode: Int) {
        val s = lines.getOrNull(i) ?: return
        val engine = tts ?: return
        val locale = if (Voices.isArabic(s.text, arabic)) Locale("ar") else Locale.getDefault().takeIf { it.language != "ar" } ?: Locale.ENGLISH
        if (engine.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE) {
            round++
            engine.stop()
            release()
            set { copy(playing = false, error = SpeechError.NO_VOICE) }
            notice()
            return
        }
        val style = Voices.style.value
        val parts = partsOf(i)
        parts.forEachIndexed { k, p ->
            engine.setPitch(Casting.phonePitch(style, p.who))
            engine.setSpeechRate(state.rate * Casting.speed(style, p.who))
            // round : sentence : part : whether it is the last part
            engine.speak(Sayings.apply(p.text), if (k == 0) mode else TextToSpeech.QUEUE_ADD, null, "$round:$i:$k:${if (k == parts.size - 1) 1 else 0}")
        }
        if (style == Style.STORY || style == Style.CHARACTERS) engine.playSilentUtterance((style.gap * 600).toLong(), TextToSpeech.QUEUE_ADD, null)
    }

    private fun save(s: Sentence) {
        val b = Speech.book ?: return
        val chapter = state.chapter
        val length = lines.lastOrNull()?.end ?: return
        val part = (s.start.toFloat() / length).coerceIn(0f, 1f)
        scope.launch(Dispatchers.IO) { container.books.saveSpoken(b.id, chapter, b.chapters, part) }
    }

    private fun resume() {
        if (state.playing) return
        set { copy(playing = true, error = null) }
        if (lines.isEmpty()) openChapter(state.chapter, 0) else speak()
        notice()
    }

    private fun release() {
        audio.abandonAudioFocusRequest(focus)
        if (wake?.isHeld == true) wake?.release()
    }

    private fun pause() {
        if (!state.playing) return
        round++
        tts?.stop()
        speaker.stop()
        release()
        set { copy(playing = false) }
        notice()
    }

    private fun quit() {
        round++
        loading?.cancel()
        tts?.stop()
        speaker.stop()
        release()
        Speech.book = null
        Speech.mutable.value = SpeechState(rate = state.rate)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) { if (!state.playing) quit() }

    override fun onDestroy() {
        runCatching { unregisterReceiver(unplugged) }
        speaker.stop()
        scope.cancel()
        release()
        // Gives back the memory of the voices.
        container.appScope.launch { Synth.release() }
        tts?.shutdown()
        session?.release()
        if (Speech.mutable.value.bookId > 0) { Speech.book = null; Speech.mutable.value = SpeechState(rate = Speech.mutable.value.rate) }
        super.onDestroy()
    }

    private fun text(ar: String, en: String) = if (container.settings.lang.value == AppLang.AR) ar else en

    private fun action(icon: Int, label: String, name: String): Notification.Action {
        val intent = Intent(this, SpeechService::class.java).setAction(name)
        val pending = PendingIntent.getForegroundService(this, name.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, icon), label, pending).build()
    }

    private fun notice() {
        val playing = state.playing
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java).apply { this.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP }, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session?.setMetadata(
            android.media.MediaMetadata.Builder().putString(android.media.MediaMetadata.METADATA_KEY_TITLE, state.title)
                .putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, text("القراءة بصوت مسموع", "Reading aloud")).build(),
        )
        val n = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_speech).setContentTitle(state.title)
            .setContentText(text("القراءة بصوت مسموع", "Reading aloud")).setContentIntent(open).setOngoing(playing).setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(action(android.R.drawable.ic_media_previous, text("الجملة السابقة", "Previous sentence"), PREVIOUS))
            .addAction(
                if (playing) action(android.R.drawable.ic_media_pause, text("إيقاف مؤقت", "Pause"), TOGGLE) else action(android.R.drawable.ic_media_play, text("متابعة", "Play"), TOGGLE),
            )
            .addAction(action(android.R.drawable.ic_media_next, text("الجملة التالية", "Next sentence"), NEXT))
            .addAction(action(android.R.drawable.ic_menu_close_clear_cancel, text("إغلاق", "Close"), STOP))
            .setStyle(Notification.MediaStyle().setMediaSession(session?.sessionToken).setShowActionsInCompactView(0, 1, 3)).build()
        ServiceCompat.startForeground(this, NOTICE, n, if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0)
    }

    companion object {
        const val START = "start"
        const val TOGGLE = "toggle"
        const val NEXT = "next"
        const val PREVIOUS = "previous"
        const val RATE = "rate"
        const val CAST = "cast"
        const val SLEEP = "sleep"
        const val STOP = "stop"
        private const val CHANNEL = "speech"
        private const val NOTICE = 77
    }
}
