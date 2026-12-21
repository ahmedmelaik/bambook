package com.bambook.app.ui.reader

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.bambook.app.formats.epub.Clip
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Plays the narration that comes inside an EPUB 3 read-aloud book and tells which [Clip] is heard.
 * The book's own timing decides everything; nothing is guessed. Lives as long as the open book.
 */
class ReadAlong(context: Context, val clips: List<Clip>, private val scope: CoroutineScope) {
    private val files = clips.map { it.audio }.distinct()
    private val player = ExoPlayer.Builder(context).build().apply {
        setMediaItems(files.map { MediaItem.fromUri(Uri.fromFile(it)) })
        prepare()
    }
    private val _at = MutableStateFlow(-1)

    /** The clip heard now, -1 before the first start. */
    val at: StateFlow<Int> = _at
    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing
    private val _rate = MutableStateFlow(1f)
    val rate: StateFlow<Float> = _rate
    private var watch: Job? = null

    companion object {
        /** The book's own narration that is open now, so the volume keys can stay volume keys while it plays. */
        @Volatile var current: ReadAlong? = null
    }

    init {
        current = this
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { _playing.value = isPlaying || player.playWhenReady && player.playbackState == Player.STATE_BUFFERING }
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) { player.playWhenReady = false; _playing.value = false } }
        })
    }

    /** Plays from clip [i]. */
    fun start(i: Int) {
        val c = clips.getOrNull(i) ?: return
        _at.value = i
        player.seekTo(files.indexOf(c.audio), c.begin)
        player.playWhenReady = true
        if (player.playbackState == Player.STATE_ENDED || player.playbackState == Player.STATE_IDLE) player.prepare()
        follow()
    }

    fun toggle() { if (player.playWhenReady) pause() else if (_at.value < 0) start(0) else { player.playWhenReady = true; follow() } }
    fun pause() { player.playWhenReady = false; watch?.cancel() }
    fun step(by: Int) = start((_at.value + by).coerceIn(0, clips.size - 1))

    fun cycleRate() {
        val next = RATES.firstOrNull { it > _rate.value + 0.01f } ?: RATES.first()
        _rate.value = next
        player.playbackParameters = PlaybackParameters(next)
    }

    fun release() { watch?.cancel(); player.release(); _playing.value = false; if (current === this) current = null }

    /** Moves [at] along with the sound, and skips the gaps the book leaves out. */
    private fun follow() {
        watch?.cancel()
        watch = scope.launch {
            while (true) {
                delay(80)
                if (!player.playWhenReady) continue
                var i = _at.value.coerceAtLeast(0)
                val file = files.getOrNull(player.currentMediaItemIndex) ?: continue
                val p = player.currentPosition
                // The sound went on into the next file by itself.
                if (clips[i].audio != file) {
                    val j = (i until clips.size).firstOrNull { clips[it].audio == file && clips[it].end > p } ?: continue
                    _at.value = j
                    continue
                }
                while (i + 1 < clips.size && p >= clips[i].end - 20) {
                    val n = clips[i + 1]
                    i++
                    // Not right after this one in the same file: go there.
                    if (n.audio != file || kotlin.math.abs(n.begin - clips[i - 1].end) > 300) {
                        player.seekTo(files.indexOf(n.audio), n.begin)
                        break
                    }
                }
                if (i == clips.size - 1 && clips[i].end != Long.MAX_VALUE && p >= clips[i].end) pause()
                if (i != _at.value) _at.value = i
            }
        }
    }

    companion object {
        private val RATES = listOf(0.8f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        fun label(r: Float) = String.format(Locale.US, "%.2f", r).trimEnd('0').trimEnd('.') + "x"
    }
}

/** The bar while the book's own narration plays. */
@Composable
fun ReadAlongBar(playing: Boolean, rate: Float, onPlay: () -> Unit, onStep: (Int) -> Unit, onRate: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    Row(
        modifier.widthIn(max = 420.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xF21F2321)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = s.t("السرعة", "Speed"), onClick = onRate).padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(ReadAlong.label(rate), color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
        Key(Icons.Rounded.SkipPrevious, s.t("الجملة السابقة", "Previous sentence"), Color.White) { onStep(-1) }
        Box(Modifier.size(48.dp).clip(CircleShape).background(Bam.Coral).clickable(onClickLabel = if (playing) s.t("إيقاف مؤقت", "Pause") else s.t("تشغيل", "Play"), onClick = onPlay), contentAlignment = Alignment.Center) {
            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) s.t("إيقاف مؤقت", "Pause") else s.t("تشغيل", "Play"), tint = Color.White)
        }
        Key(Icons.Rounded.SkipNext, s.t("الجملة التالية", "Next sentence"), Color.White) { onStep(1) }
        Key(Icons.Rounded.Close, s.t("إغلاق الاستماع", "Close listening"), Color.White, onClose)
    }
}

@Composable
private fun Key(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = label, onClick = onClick), contentAlignment = Alignment.Center) { Icon(icon, label, tint = tint) }
}
