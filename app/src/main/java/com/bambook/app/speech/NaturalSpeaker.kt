package com.bambook.app.speech

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.LongBuffer
import java.util.concurrent.Executors
import kotlin.coroutines.coroutineContext

/** The loaded models. Everything native runs on one thread, so a model is never freed while it speaks. */
object Synth {
    val thread = Executors.newSingleThreadExecutor { Thread(it, "voice").apply { priority = Thread.NORM_PRIORITY + 1 } }.asCoroutineDispatcher()
    private class Loaded(val noise: Float, val noiseW: Float, val tts: OfflineTts)
    private val loaded = HashMap<Voice, Loaded>()
    private var marks: OrtSession? = null

    fun say(c: Context, v: Voice, text: String, speed: Float, style: Style): Pair<FloatArray, Int> {
        // How lively a voice is can only be set while loading it.
        if (loaded[v]?.let { it.noise != style.noise || it.noiseW != style.noiseW } == true) loaded.remove(v)?.tts?.release()
        val tts = loaded.getOrPut(v) {
            val dir = Voices.dir(c, v)
            val tts = OfflineTts(
                config = OfflineTtsConfig(
                    model = OfflineTtsModelConfig(
                        vits = OfflineTtsVitsModelConfig(
                            model = File(dir, "model.onnx").path, tokens = File(dir, "tokens.txt").path, dataDir = Voices.phonemes(c).path, noiseScale = style.noise, noiseScaleW = style.noiseW,
                        ),
                        numThreads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4),
                    ),
                ),
            )
            Loaded(style.noise, style.noiseW, tts)
        }.tts
        val a = tts.generate(text, 0, speed)
        return a.samples to a.sampleRate
    }

    /** Adds the Arabic vowel marks. Returns the text as it was when anything goes wrong. */
    fun withTashkeel(c: Context, text: String): String {
        if (TashkeelText.isMarked(text)) return text
        val t = TashkeelText(text)
        if (t.letters.isEmpty()) return text
        return runCatching {
            val env = OrtEnvironment.getEnvironment()
            val session = marks ?: env.createSession(c.assets.open("tashkeel/model.onnx").use { it.readBytes() }, OrtSession.SessionOptions()).also { marks = it }
            val shape = longArrayOf(1, t.letters.size.toLong())
            OnnxTensor.createTensor(env, LongBuffer.wrap(t.letters), shape).use { letters ->
                OnnxTensor.createTensor(env, LongBuffer.wrap(t.hints), shape).use { hints ->
                    OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(shape[1])), longArrayOf(1)).use { length ->
                        session.run(mapOf("char_inputs" to letters, "diac_inputs" to hints, "input_lengths" to length)).use { r ->
                            val bytes = (r.get("predictions").get() as OnnxTensor).byteBuffer
                            t.withMarks(IntArray(t.letters.size) { bytes.get(it).toInt() and 0xFF })
                        }
                    }
                }
            }
        }.getOrDefault(text)
    }

    suspend fun forget(v: Voice) = withContext(thread) { loaded.remove(v)?.tts?.release() }
    suspend fun release() = withContext(thread) {
        loaded.values.forEach { it.tts.release() }
        loaded.clear()
        marks?.close()
        marks = null
    }
}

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
                                val v = line.voice
                                val ps = pieces(if (v.arabic && Voices.tashkeel.value) Synth.withTashkeel(context, line.text) else line.text)
                                ps.forEachIndexed { k, p ->
                                    coroutineContext.ensureActive()
                                    val t0 = SystemClock.elapsedRealtime()
                                    val (raw, hz) = Synth.say(context, v, p, rate * line.speed / line.pitch, style)
                                    val samples = Sound.even(Sound.shift(raw, line.pitch), hz)
                                    // The first piece also loads the model, so it says nothing about speed.
                                    if (i > from) { worked += SystemClock.elapsedRealtime() - t0; lasted += samples.size * 1000L / hz }
                                    if (lasted > 15_000 && worked > lasted) Voices.slow.value = v
                                    ready.send(Piece(i, first, samples, hz, (if (k == ps.size - 1) line.gap else minOf(line.gap, 0.25f)) / rate.coerceAtLeast(1f)))
                                    first = false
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

    companion object {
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
