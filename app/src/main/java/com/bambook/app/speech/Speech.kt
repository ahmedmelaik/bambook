package com.bambook.app.speech

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.bambook.app.formats.Sentence
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class SpeechError { NO_ENGINE, NO_VOICE }

/** What is being read aloud. [chapter] is a page for PDF files. */
data class SpeechState(
    val bookId: Long = -1,
    val title: String = "",
    val chapter: Int = 0,
    val sentence: Sentence? = null,
    val playing: Boolean = false,
    val rate: Float = 1f,
    val error: SpeechError? = null,
    /** When reading stops by itself, in [android.os.SystemClock.elapsedRealtime] time. 0 for never, [CHAPTER_END] for the end of this chapter. */
    val sleepAt: Long = 0,
)

const val CHAPTER_END = -1L

/** A book that can be read aloud, one chapter at a time. [file] names it in the settings, [part] is the title of a chapter. */
class SpeechBook(
    val id: Long, val title: String, val chapters: Int, val file: String, val cover: String?, val part: (Int) -> String, val sentences: suspend (Int) -> List<Sentence>,
)

/** The screens' side of reading aloud; the work is done by [SpeechService], which goes on with the screen off. */
object Speech {
    internal val mutable = MutableStateFlow(SpeechState())
    val state: StateFlow<SpeechState> = mutable

    @Volatile internal var book: SpeechBook? = null
    internal var startChapter = 0
    internal var startAt = 0

    private fun prefs(context: Context) = context.getSharedPreferences("reader", Context.MODE_PRIVATE)
    internal fun savedRate(context: Context) = prefs(context).getFloat("speechRate", 1f)

    /** Read [b] from character [at] of [chapter]. */
    fun start(context: Context, b: SpeechBook, chapter: Int, at: Int) {
        book = b
        startChapter = chapter
        startAt = at
        mutable.value = SpeechState(b.id, b.title, chapter, null, true, savedRate(context))
        send(context, SpeechService.START)
    }

    fun toggle(context: Context) = send(context, SpeechService.TOGGLE)
    fun next(context: Context) = send(context, SpeechService.NEXT)
    fun previous(context: Context) = send(context, SpeechService.PREVIOUS)
    fun stop(context: Context) {
        if (book == null) return
        runCatching { context.startService(Intent(context, SpeechService::class.java).setAction(SpeechService.STOP)) }
    }

    /** A voice setting changed: say the current sentence again with it. */
    fun refresh(context: Context) { if (mutable.value.playing) send(context, SpeechService.RATE) }

    /** The characters of the book changed. */
    fun recast(context: Context) = send(context, SpeechService.CAST)

    /** Stop after [minutes]; 0 for never, below 0 at the end of the chapter. */
    fun setSleep(context: Context, minutes: Int) {
        mutable.value = mutable.value.copy(sleepAt = if (minutes < 0) CHAPTER_END else if (minutes == 0) 0 else SystemClock.elapsedRealtime() + minutes * 60_000L)
        send(context, SpeechService.SLEEP)
    }

    fun setRate(context: Context, rate: Float) {
        prefs(context).edit().putFloat("speechRate", rate).apply()
        mutable.value = mutable.value.copy(rate = rate)
        refresh(context)
    }

    private fun send(context: Context, action: String) {
        if (book == null) return
        ContextCompat.startForegroundService(context, Intent(context, SpeechService::class.java).setAction(action))
    }
}
