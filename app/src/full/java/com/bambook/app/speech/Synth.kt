package com.bambook.app.speech

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.LongBuffer
import java.util.concurrent.Executors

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
        android.util.Log.i("BamTest", "say ${v.id} ${style.name} x$speed [$text] ${a.samples.size * 1000L / a.sampleRate}ms"); return a.samples to a.sampleRate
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
        }.onSuccess { android.util.Log.i("BamTest", it) }.onFailure { android.util.Log.i("BamTest", "FAIL", it) }.getOrDefault(text)
    }

    suspend fun forget(v: Voice) = withContext(thread) { loaded.remove(v)?.tts?.release() }
    suspend fun release() = withContext(thread) {
        loaded.values.forEach { it.tts.release() }
        loaded.clear()
        marks?.close()
        marks = null
    }
}
