package com.bambook.app.speech

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/** Speaks a run of sentences with a natural voice, preparing the next ones while one is heard. */
class NaturalSpeaker(private val context: Context, private val scope: CoroutineScope) {
    private class Piece(val index: Int, val first: Boolean, val samples: FloatArray, val rate: Int, val gap: Float)

    private var job: Job? = null
    @Volatile private var track: AudioTrack? = null

    /**
     * Speaks the sentences [from] up to [until]; [plan] tells what to say for each, null ends it. [onStart] comes with every sentence, [onEnd] after the last one was heard,
     * [onError] when the voice cannot run on this phone. All on the main thread.
     */
    fun speak(from: Int, until: Int, style: Style, rate: Float, plan: (Int) -> List<Line>?, onStart: (Int) -> Unit, onEnd: () -> Unit, onError: () -> Unit) {
        stop()
        job = scope.launch {
            try {
                coroutineScope {
                    val ready = Channel<Piece>(5)
                    launch(Synth.thread) {
                        var worked = 0L
                        var lasted = 0L
                        for (i in from until until) {
                            var first = true
                            val said = plan(i) ?: break
                            for (line in said) {
                                var t0 = SystemClock.elapsedRealtime()
                                clips(context, line, rate, style) { c ->
                                    // The first piece also loads the model, so it says nothing about speed.
                                    if (i > from) { worked += SystemClock.elapsedRealtime() - t0; lasted += c.samples.size * 1000L / c.hz }
                                    if (lasted > 15_000 && worked > lasted) Voices.slow.value = line.voice
                                    ready.send(Piece(i, first, c.samples, c.hz, c.gap))
                                    first = false
                                    t0 = SystemClock.elapsedRealtime()
                                }
                            }
                        }
                        ready.close()
                    }
                    withContext(Dispatchers.IO) {
                        var out: AudioTrack? = null
                        var written = 0L
                        try {
                            for (p in ready) {
                                if (out?.sampleRate != p.rate) { out?.let { drain(it, written); it.release() }; out = newTrack(p.rate); track = out; written = 0 }
                                if (p.first) withContext(Dispatchers.Main) { onStart(p.index) }
                                written += write(out!!, p.samples)
                                written += write(out, FloatArray((p.rate * p.gap).toInt()))
                            }
                            out?.let { drain(it, written) }
                        } finally {
                            track = null
                            out?.release()
                        }
                    }
                }
                onEnd()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Also a missing native library or too little memory.
                onError()
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        runCatching { track?.run { pause(); flush() } }
    }

    private fun newTrack(rate: Int) = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        // A quarter of a second; the size must be a whole number of 4-byte samples.
        .setBufferSizeInBytes(maxOf(rate / 4 * 4, AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)))
        .build().apply { play() }

    /** In small steps, so a pause is heard at once. */
    private suspend fun write(t: AudioTrack, s: FloatArray): Int {
        var at = 0
        while (at < s.size) {
            coroutineContext.ensureActive()
            val n = t.write(s, at, minOf(2048, s.size - at), AudioTrack.WRITE_BLOCKING)
            // Pausing empties the track from outside, which ends a write early.
            coroutineContext.ensureActive()
            if (n <= 0) throw IllegalStateException("audio $n")
            at += n
        }
        return at
    }

    /** Waits until everything written was heard. */
    private suspend fun drain(t: AudioTrack, written: Long) {
        val limit = SystemClock.elapsedRealtime() + 3000
        while ((t.playbackHeadPosition.toLong() and 0xFFFFFFFFL) < written && SystemClock.elapsedRealtime() < limit) delay(30)
    }

    /** A bit of finished sound and the silence after it, in seconds. */
    class Clip(val samples: FloatArray, val hz: Int, val gap: Float)

    companion object {
        /** Makes the sound of [line], piece by piece. Call it on [Synth.thread]. */
        suspend fun clips(context: Context, line: Line, rate: Float, style: Style, each: suspend (Clip) -> Unit) {
            val v = line.voice
            val text = if (line.exact) line.text else Sayings.apply(if (v.arabic && Voices.tashkeel.value) Synth.withTashkeel(context, line.text) else line.text)
            val ps = pieces(text)
            ps.forEachIndexed { k, p ->
                coroutineContext.ensureActive()
                val (raw, hz) = Synth.say(context, v, p, rate * line.speed / line.pitch, style)
                each(Clip(Sound.even(Sound.shift(raw, line.pitch), hz), hz, (if (k == ps.size - 1) line.gap else minOf(line.gap, 0.25f)) / rate.coerceAtLeast(1f)))
            }
        }

        /**
         * Android sends headset buttons to the app that last made a sound, and the phone's voice belongs to another app.
         * A moment of silence from this one keeps the buttons here.
         */
        fun claimButtons() {
            runCatching {
                val rate = 22_050
                val t = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(rate).build()
                t.write(ShortArray(rate / 2), 0, rate / 2)
                t.setNotificationMarkerPosition(rate / 2 - 1)
                t.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                    override fun onMarkerReached(track: AudioTrack) = track.release()
                    override fun onPeriodicNotification(track: AudioTrack) = Unit
                })
                t.play()
            }
        }

        /** Cuts a long sentence at its commas, so the voice starts sooner and breathes there. */
        internal fun pieces(text: String): List<String> {
            if (text.length < 110) return listOf(text)
            val out = ArrayList<String>()
            var start = 0
            for (i in text.indices) if (text[i] in "،,؛;:" && i - start >= 50 && text.length - i > 25) { out += text.substring(start, i + 1).trim(); start = i + 1 }
            out += text.substring(start).trim()
            return out.filter { p -> p.any { it.isLetterOrDigit() } }
        }
    }
}
