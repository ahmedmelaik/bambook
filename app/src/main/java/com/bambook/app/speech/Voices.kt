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
    private val _style = MutableStateFlow(Style.PLAIN)
    val style: StateFlow<Style> = _style

    /** The narrators the reader chose, by language (true is Arabic). */
    private val _chosen = MutableStateFlow(emptyMap<Boolean, Voice>())
    val chosen: StateFlow<Map<Boolean, Voice>> = _chosen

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
        _style.value = Style.entries.firstOrNull { it.name == prefs(c).getString("speechStyle", null) } ?: Style.PLAIN
        _chosen.value = listOf(true, false).mapNotNull { ar -> Voice.entries.firstOrNull { it.arabic == ar && it.id == prefs(c).getString(key(ar), null) }?.let { ar to it } }.toMap()
        _states.value = _states.value.mapValues { (v, s) -> if (s is VoiceState.Loading) s else if (done(c, v).isFile) VoiceState.Ready else VoiceState.Missing }
    }

    fun setOn(c: Context, on: Boolean) { prefs(c).edit().putBoolean("naturalVoice", on).apply(); _on.value = on; broken = false; Speech.refresh(c) }
    fun setTashkeel(c: Context, on: Boolean) { prefs(c).edit().putBoolean("tashkeel", on).apply(); _tashkeel.value = on; Speech.refresh(c) }

    private fun key(arabic: Boolean) = if (arabic) "voiceAr" else "voiceEn"
    fun setStyle(c: Context, style: Style) { prefs(c).edit().putString("speechStyle", style.name).apply(); _style.value = style; Speech.refresh(c) }
    fun choose(c: Context, v: Voice) { prefs(c).edit().putString(key(v.arabic), v.id).apply(); _chosen.value += v.arabic to v; Speech.refresh(c) }

    private fun isReady(v: Voice) = _states.value[v] == VoiceState.Ready

    /** A man's or a woman's voice that is on the phone. */
    fun ready(arabic: Boolean, female: Boolean): Voice? = Voice.entries.firstOrNull { it.arabic == arabic && it.female == female && isReady(it) }

    /** The narrator of a language among the voices on the phone. */
    fun narrator(arabic: Boolean): Voice? = _chosen.value[arabic]?.takeIf { isReady(it) } ?: Voice.entries.firstOrNull { it.arabic == arabic && isReady(it) }

    /** The voice for a language, or null to use the phone's own. */
    fun pick(arabic: Boolean): Voice? =
        if (!_on.value || broken || !supported) null else narrator(arabic)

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
