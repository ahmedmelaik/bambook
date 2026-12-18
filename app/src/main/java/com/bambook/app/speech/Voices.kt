package com.bambook.app.speech

import android.content.Context
import android.os.Build
import com.bambook.app.formats.HtmlUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/** Natural voices that run on the phone. Files come from the sherpa-onnx project and are checked by [sha]. */
enum class Voice(val id: String, val arabic: Boolean, val bytes: Long, val sha: String, val ar: String, val en: String) {
    KAREEM("ar_JO-kareem-medium", true, 67_177_830, "9ebbcea30e0fbd588f7b2cb45ee897d6aeb1bf5791cbc037a7b5a3f641e3dbce", "كريم • عربي", "Kareem • Arabic"),
    RYAN("en_US-ryan-high", false, 115_630_708, "6a71edf4d308b9cb2eaeadc8d1f3c6bf96120ecb7fe52c29a2b6e139c59760ed", "ريان • إنجليزي", "Ryan • English"),
    RYAN_LIGHT("en_US-ryan-medium", false, 67_213_100, "c546af78b6395b4e7c4ce1ed899438b64426a362f5d4ec5fecd090ded9ad7505", "ريان الخفيف • إنجليزي", "Ryan Light • English"),
}

sealed interface VoiceState {
    data object Missing : VoiceState

    /** [part] from 0 to 1; unpacking has no measure. */
    data class Loading(val part: Float, val unpacking: Boolean = false) : VoiceState
    data object Ready : VoiceState
    data object Failed : VoiceState
}

/** Which voices are on the phone and how the reader wants them used. */
object Voices {
    private val _states = MutableStateFlow(Voice.entries.associateWith { VoiceState.Missing as VoiceState })
    val states: StateFlow<Map<Voice, VoiceState>> = _states

    /** Use the natural voices instead of the phone's. */
    private val _on = MutableStateFlow(true)
    val on: StateFlow<Boolean> = _on
    private val _tashkeel = MutableStateFlow(true)
    val tashkeel: StateFlow<Boolean> = _tashkeel

    /** Set when the native library cannot run here; the phone's voice takes over. */
    @Volatile var broken = false

    /** A voice that needs longer to speak than the speech lasts on this phone. */
    val slow = MutableStateFlow<Voice?>(null)

    val supported get() = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" || it == "armeabi-v7a" || it == "x86_64" }

    private fun prefs(c: Context) = c.getSharedPreferences("reader", Context.MODE_PRIVATE)
    private fun root(c: Context) = File(c.filesDir, "voices")
    fun dir(c: Context, v: Voice) = File(root(c), v.id)
    fun phonemes(c: Context) = File(root(c), "espeak-ng-data")
    private fun done(c: Context, v: Voice) = File(dir(c, v), "done")

    fun load(c: Context) {
        _on.value = prefs(c).getBoolean("naturalVoice", true)
        _tashkeel.value = prefs(c).getBoolean("tashkeel", true)
        _states.value = _states.value.mapValues { (v, s) -> if (s is VoiceState.Loading) s else if (done(c, v).isFile) VoiceState.Ready else VoiceState.Missing }
    }

    fun setOn(c: Context, on: Boolean) { prefs(c).edit().putBoolean("naturalVoice", on).apply(); _on.value = on; broken = false; Speech.refresh(c) }
    fun setTashkeel(c: Context, on: Boolean) { prefs(c).edit().putBoolean("tashkeel", on).apply(); _tashkeel.value = on; Speech.refresh(c) }

    /** The voice for a language, or null to use the phone's own. */
    fun pick(arabic: Boolean): Voice? =
        if (!_on.value || broken || !supported) null else Voice.entries.firstOrNull { it.arabic == arabic && _states.value[it] == VoiceState.Ready }

    /** Arabic or not; text without letters (numbers, dates) follows the book. */
    fun isArabic(text: String, book: Boolean): Boolean = if (text.none { it.isLetter() }) book else HtmlUtil.looksRtl(text)

    private val lock = Mutex()
    private fun set(v: Voice, s: VoiceState) { _states.value += v to s }

    suspend fun download(c: Context, v: Voice) = withContext(Dispatchers.IO) {
        if (_states.value[v] is VoiceState.Loading) return@withContext
        set(v, VoiceState.Loading(0f))
        lock.withLock {
            val tmp = File(c.cacheDir, "${v.id}.part")
            try {
                if (c.filesDir.usableSpace < v.bytes * 3) throw IOException("not enough space")
                fetch(v, tmp)
                set(v, VoiceState.Loading(1f, unpacking = true))
                unpack(c, v, tmp)
                set(v, VoiceState.Ready)
                slow.value = null
                Speech.refresh(c)
            } catch (e: CancellationException) {
                set(v, VoiceState.Missing)
                throw e
            } catch (_: Exception) {
                dir(c, v).deleteRecursively()
                set(v, VoiceState.Failed)
            } finally {
                tmp.delete()
            }
        }
    }

    private suspend fun fetch(v: Voice, to: File) {
        val con = URL("https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-${v.id}.tar.bz2").openConnection() as HttpURLConnection
        con.connectTimeout = 20_000
        con.readTimeout = 30_000
        try {
            if (con.responseCode != 200) throw IOException("HTTP ${con.responseCode}")
            val hash = MessageDigest.getInstance("SHA-256")
            var got = 0L
            con.inputStream.use { input ->
                to.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var shown = 0
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        hash.update(buf, 0, n)
                        got += n
                        val percent = (got * 100 / v.bytes).toInt()
                        if (percent != shown) { shown = percent; set(v, VoiceState.Loading((got.toFloat() / v.bytes).coerceAtMost(1f))) }
                    }
                }
            }
            if (hash.digest().joinToString("") { "%02x".format(it) } != v.sha) throw IOException("wrong file")
        } finally {
            con.disconnect()
        }
    }

    private suspend fun unpack(c: Context, v: Voice, from: File) {
        val dir = dir(c, v).apply { deleteRecursively(); mkdirs() }
        // All voices share the same pronunciation tables; only the first one brings them.
        val shared = phonemes(c)
        val ready = File(shared, "done")
        if (!ready.isFile) shared.deleteRecursively()
        val keepShared = !ready.isFile
        TarArchiveInputStream(BZip2CompressorInputStream(from.inputStream().buffered(256 * 1024))).use { tar ->
            while (true) {
                coroutineContext.ensureActive()
                val e = tar.nextEntry ?: break
                val path = e.name.substringAfter('/', "")
                if (e.isDirectory || path.isEmpty() || ".." in path.split('/')) continue
                val out = when {
                    path.startsWith("espeak-ng-data/") -> if (keepShared) File(root(c), path) else continue
                    path.endsWith(".onnx") -> File(dir, "model.onnx")
                    path == "tokens.txt" -> File(dir, path)
                    else -> continue
                }
                out.parentFile?.mkdirs()
                out.outputStream().use { tar.copyTo(it, 64 * 1024) }
            }
        }
        if (!File(dir, "model.onnx").isFile || !File(dir, "tokens.txt").isFile) throw IOException("incomplete")
        ready.writeText("1")
        done(c, v).writeText("1")
    }

    suspend fun delete(c: Context, v: Voice) = withContext(Dispatchers.IO) {
        Synth.forget(v)
        dir(c, v).deleteRecursively()
        set(v, VoiceState.Missing)
        Speech.refresh(c)
    }
}
