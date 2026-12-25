package com.bambook.app.ui.reader

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bambook.app.data.AudioSync
import com.bambook.app.data.SyncPoint
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam
import org.json.JSONArray

/** The reader's corrections of where the audiobook is in the text, by the book's file name; the backup carries them. */
object SyncPoints {
    private fun prefs(c: Context) = c.getSharedPreferences("reader", Context.MODE_PRIVATE)

    fun load(c: Context, file: String): List<SyncPoint> = runCatching {
        val a = JSONArray(prefs(c).getString("sync:$file", "[]"))
        List(a.length()) { i -> a.getJSONArray(i).let { SyncPoint(it.getLong(0), it.getLong(1)) } }
    }.getOrDefault(emptyList())

    fun add(c: Context, file: String, p: SyncPoint) {
        val all = AudioSync.add(load(c, file), p)
        prefs(c).edit().putString("sync:$file", JSONArray(all.map { JSONArray().put(it.ms).put(it.at) }).toString()).apply()
    }

    fun clear(c: Context, file: String) = prefs(c).edit().remove("sync:$file").apply()
}

/** The bar while the text follows the audiobook. */
@Composable
fun FollowBar(playing: Boolean, fixing: Boolean, onPlay: () -> Unit, onFix: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    Column(
        modifier.widthIn(max = 420.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xF21F2321)).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            if (fixing) s.t("أوقفتُ الصوت. المس الكلمة التي توقف عندها.", "Paused. Touch the word where the voice stopped.")
            else s.t("التلوين تقريبي. إن سبق الصوت أو تأخر، اضغط «الصوت هنا».", "The mark is a guess. If it runs ahead or behind, tap \"Voice is here\"."),
            color = if (fixing) Bam.CoralOnDark else Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Key(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) s.t("إيقاف مؤقت", "Pause") else s.t("تشغيل", "Play"), Bam.CoralOnDark, onPlay)
            Row(
                Modifier.clip(RoundedCornerShape(20.dp)).background(if (fixing) Bam.Coral else Color.White.copy(alpha = 0.12f)).clickable(onClick = onFix).padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.TouchApp, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text(if (fixing) s.t("إلغاء", "Cancel") else s.t("الصوت هنا", "Voice is here"), color = Color.White, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp))
            }
            Key(Icons.Rounded.Close, s.t("إيقاف المتابعة", "Stop following"), Color.White, onClose)
        }
    }
}

@Composable
private fun Key(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).clickable(onClickLabel = label, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = tint)
    }
}
