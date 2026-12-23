package com.bambook.app.speech

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bambook.app.MainActivity
import com.bambook.app.R
import com.bambook.app.formats.HtmlUtil
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.tr
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File
import java.io.IOException

sealed interface ExportState {
    data object Idle : ExportState
    data class Running(val title: String, val chapter: Int, val chapters: Int, val part: Float) : ExportState
    data class Done(val title: String, val files: Int) : ExportState
    data class Failed(val title: String) : ExportState
}

/** Turns a book into one sound file per chapter, in a folder the reader chose. */
object Exporter {
    internal val mutable = MutableStateFlow<ExportState>(ExportState.Idle)
    val state: StateFlow<ExportState> = mutable
    internal var book: SpeechBook? = null
    internal var folder: Uri? = null

    fun start(c: Context, b: SpeechBook, to: Uri) {
        book = b
        folder = to
        mutable.value = ExportState.Running(b.title, 0, b.chapters, 0f)
        ContextCompat.startForegroundService(c, Intent(c, ExportService::class.java))
    }

    fun stop(c: Context) { c.stopService(Intent(c, ExportService::class.java)); mutable.value = ExportState.Idle }
}

class ExportService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var wake: PowerManager.WakeLock? = null
    private val arabicUi by lazy { (application as com.bambook.app.BambookApp).container.settings.lang.value == com.bambook.app.ui.i18n.AppLang.AR }
    private fun text(ar: String, en: String) = if (arabicUi) ar else en

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, text("تحويل الكتب إلى صوت", "Turning books into audio"), NotificationManager.IMPORTANCE_LOW),
        )
        ServiceCompat.startForeground(this, NOTICE, note(0, 1), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        if (intent?.action == STOP) { Exporter.stop(this); return START_NOT_STICKY }
        val book = Exporter.book
        val folder = Exporter.folder
        if (book == null || folder == null) { stopSelf(); return START_NOT_STICKY }
        if (wake == null) wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bambook:export").apply { acquire(12 * 3600_000L) }
        job?.cancel()
        job = scope.launch {
            Exporter.mutable.value = try {
                ExportState.Done(book.title, run(book, folder))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                ExportState.Failed(book.title)
            }
            val ok = Exporter.state.value as? ExportState.Done
            ServiceCompat.stopForeground(this@ExportService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            getSystemService(NotificationManager::class.java).notify(
                NOTICE + 1,
                base().setContentText(if (ok != null) text("اكتمل الكتاب الصوتي. أضف مجلده من صوتيات.", "The audiobook is ready. Add its folder in Audio.") else text("توقف التحويل. ابدأه مرة أخرى ليكمل من حيث وقف.", "It stopped. Start it again to go on from there.")).build(),
            )
            stopSelf()
        }
        return START_NOT_STICKY
    }

    /** Android ends long work of this kind after some hours; finished chapters stay. */
    override fun onTimeout(startId: Int, fgsType: Int) { Exporter.mutable.value = ExportState.Failed(Exporter.book?.title.orEmpty()); stopSelf() }

    override fun onDestroy() {
        scope.cancel()
        if (wake?.isHeld == true) wake?.release()
        (application as com.bambook.app.BambookApp).container.appScope.launch { if (Speech.state.value.bookId <= 0) Synth.release() }
        super.onDestroy()
    }

    /** Number of sound files in the folder. */
    private suspend fun run(book: SpeechBook, to: Uri): Int {
        Voices.load(this)
        Sayings.load(this)
        val style = Voices.style.value
        val cast = Cast.load(this, book.file)
        val dir = withContext(Dispatchers.IO) {
            val root = DocumentFile.fromTreeUri(this@ExportService, to) ?: throw IOException("folder")
            val name = clean(book.title)
            (root.findFile(name)?.takeIf { it.isDirectory } ?: root.createDirectory(name) ?: throw IOException("folder")).also { d ->
                val cover = book.cover?.let { File(it) }?.takeIf { it.isFile }
                if (cover != null && d.findFile("cover.jpg") == null) d.createFile("image/jpeg", "cover.jpg")?.let { f -> contentResolver.openOutputStream(f.uri)?.use { o -> cover.inputStream().use { it.copyTo(o) } } }
            }
        }
        val have = withContext(Dispatchers.IO) { dir.listFiles().filter { it.length() > 0 }.mapNotNull { it.name }.toSet() }
        var files = 0
        for (c in 0 until book.chapters) {
            tell(book, c, 0f)
            val lines = withContext(Dispatchers.IO) { runCatching { book.sentences(c) }.getOrDefault(emptyList()) }
            if (lines.isEmpty()) continue
            val name = "%03d - %s.m4a".format(java.util.Locale.US, c + 1, clean(book.part(c)))
            files++
            if (name in have) continue
            val tmp = File(cacheDir, "export.m4a")
            try {
                withContext(Synth.thread) {
                    val arabic = HtmlUtil.looksRtl(lines.joinToString(" ") { it.text })
                    val parts = cast.fix(c, lines, Dialogue.parts(lines, cast.known))
                    val out = AacFile(tmp, HZ)
                    try {
                        lines.forEachIndexed { i, l ->
                            // Lets a book being read aloud have its turn.
                            yield()
                            val ps = if (style == Style.CHARACTERS) parts[i] else listOf(Part(l.text, Who.NARRATOR))
                            val say = Casting.lines(ps, Voices.isArabic(l.text, arabic), style, cast.roles)
                                // No voice for this language: the narrator that is there reads it.
                                ?: Casting.lines(ps, !Voices.isArabic(l.text, arabic), style, cast.roles) ?: throw IOException("no voice")
                            for (line in say) NaturalSpeaker.clips(this@ExportService, line, 1f, style) { p ->
                                out.add(if (p.hz == HZ) p.samples else Sound.shift(p.samples, p.hz / HZ.toFloat()))
                                out.add(FloatArray((HZ * p.gap).toInt()))
                            }
                            if (i % 5 == 0) tell(book, c, i / lines.size.toFloat())
                        }
                        out.finish()
                    } finally {
                        out.close()
                    }
                }
                withContext(Dispatchers.IO) {
                    // A type Android does not know keeps the name as it is.
                    val f = dir.createFile("application/octet-stream", name) ?: throw IOException("file")
                    try {
                        contentResolver.openOutputStream(f.uri)!!.use { o -> tmp.inputStream().use { it.copyTo(o) } }
                    } catch (e: IOException) {
                        f.delete()
                        throw e
                    }
                }
            } finally {
                tmp.delete()
            }
        }
        if (files == 0) throw IOException("no text")
        return files
    }

    private var told = -1
    private fun tell(book: SpeechBook, chapter: Int, part: Float) {
        Exporter.mutable.value = ExportState.Running(book.title, chapter, book.chapters, part)
        val percent = ((chapter + part) * 100 / book.chapters).toInt()
        if (percent != told) { told = percent; getSystemService(NotificationManager::class.java).notify(NOTICE, note(percent, 100)) }
    }

    private fun base() = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_speech).setContentTitle(Exporter.book?.title ?: "Pickbook")
        .setContentIntent(PendingIntent.getActivity(this, 5, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE))

    private fun note(at: Int, of: Int) = base().setContentText(text("تحويل الكتاب إلى ملفات صوتية: $at%", "Turning the book into audio: $at%")).setProgress(of, at, false).setOngoing(true).setOnlyAlertOnce(true)
        .addAction(
            Notification.Action.Builder(
                null, text("إيقاف", "Stop"), PendingIntent.getForegroundService(this, 6, Intent(this, ExportService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE),
            ).build(),
        ).build()

    private fun clean(name: String) = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().take(70).trim().trimEnd('.').ifBlank { "Pickbook" }

    companion object {
        const val STOP = "stop"
        private const val CHANNEL = "export"
        private const val NOTICE = 88
        private const val HZ = 22_050
    }
}

/** Writes sound into an M4A file (AAC, one channel). */
private class AacFile(file: File, private val hz: Int) {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    private val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private val info = MediaCodec.BufferInfo()
    private var track = -1
    private var fed = 0L
    private var ended = false

    init {
        val f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, hz, 1)
        f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        f.setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
    }

    fun add(s: FloatArray) {
        var at = 0
        while (at < s.size) {
            val i = codec.dequeueInputBuffer(10_000)
            if (i >= 0) {
                val b = codec.getInputBuffer(i)!!.apply { clear() }
                val n = minOf(b.remaining() / 2, s.size - at)
                val shorts = b.order(java.nio.ByteOrder.nativeOrder()).asShortBuffer()
                for (k in 0 until n) shorts.put((s[at + k].coerceIn(-1f, 1f) * 32_767).toInt().toShort())
                codec.queueInputBuffer(i, 0, n * 2, fed * 1_000_000 / hz, 0)
                at += n
                fed += n
            }
            drain(0)
        }
    }

    fun finish() {
        while (true) {
            val i = codec.dequeueInputBuffer(10_000)
            if (i >= 0) { codec.queueInputBuffer(i, 0, 0, fed * 1_000_000 / hz, MediaCodec.BUFFER_FLAG_END_OF_STREAM); break }
            drain(0)
        }
        while (!ended) drain(10_000)
        muxer.stop()
    }

    private fun drain(waitUs: Long) {
        while (true) {
            val o = codec.dequeueOutputBuffer(info, waitUs)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = muxer.addTrack(codec.outputFormat); muxer.start(); continue }
            if (o < 0) return
            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) muxer.writeSampleData(track, codec.getOutputBuffer(o)!!, info)
            codec.releaseOutputBuffer(o, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { ended = true; return }
        }
    }

    fun close() { runCatching { codec.stop() }; codec.release(); runCatching { muxer.release() } }
}

/** Part of the voice sheet while a book is being read aloud. */
@Composable
fun ExportSection() {
    val s = LocalStrings.current
    val context = LocalContext.current
    val st by Exporter.state.collectAsStateWithLifecycle()
    val states by Voices.states.collectAsStateWithLifecycle()
    val on by Voices.on.collectAsStateWithLifecycle()
    val book = Speech.book
    val running = st as? ExportState.Running
    if (book == null && running == null) return
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null && book != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            Exporter.start(context, book, uri)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(s.t("تحويل الكتاب إلى كتاب صوتي", "Turn the book into an audiobook"), style = MaterialTheme.typography.titleMedium)
        Text(
            when (val x = st) {
                is ExportState.Running -> s.t("${x.title}: الفصل ${x.chapter + 1} من ${x.chapters}. يمكنك إغلاق التطبيق.", "${x.title}: chapter ${x.chapter + 1} of ${x.chapters}. You can leave the app.")
                is ExportState.Done -> s.t("اكتمل «${x.title}». أضف مجلده من «صوتيات» لتستمع إليه.", "\"${x.title}\" is ready. Add its folder in Audio to listen.")
                is ExportState.Failed -> s.t("توقف التحويل. ابدأ مرة أخرى بالمجلد نفسه ليكمل من حيث وقف.", "It stopped. Start again with the same folder to go on from there.")
                ExportState.Idle -> s.t("ملف M4A لكل فصل، بالصوت والأسلوب المختارين، في مجلد تختاره. قد يستغرق ساعات للكتاب الطويل.", "One M4A file per chapter, in the chosen voice and style, in a folder you pick. A long book can take hours.")
            },
            color = Bam.Muted, style = MaterialTheme.typography.bodySmall,
        )
        if (running != null) {
            LinearProgressIndicator({ (running.chapter + running.part) / running.chapters }, Modifier.fillMaxWidth(), color = Bam.Coral, trackColor = Bam.Stroke)
            PillButton(s.t("إيقاف التحويل", "Stop"), Icons.Rounded.Close, dark = false) { Exporter.stop(context) }
        } else if (on && states.values.any { it == VoiceState.Ready }) PillButton(tr("اختيار مجلد والبدء", "Pick a folder and start"), Icons.Rounded.LibraryMusic, dark = false) { pick.launch(null) }
        else Text(s.t("نزّل صوتًا وشغّل أصوات Pickbook أولًا.", "Download a voice and switch on Pickbook's voices first."), color = Bam.Coral, style = MaterialTheme.typography.bodySmall)
    }
}
