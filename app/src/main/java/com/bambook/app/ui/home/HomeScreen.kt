package com.bambook.app.ui.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.bambook.app.AppContainer
import com.bambook.app.data.AudioBook
import com.bambook.app.data.Book
import com.bambook.app.formats.BookFormat
import com.bambook.app.playback.PlayerConnection
import com.bambook.app.ui.Routes
import com.bambook.app.ui.components.CoralCircleButton
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.GlassCard
import com.bambook.app.ui.components.MenuTile
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.ProgressLine
import com.bambook.app.ui.components.SectionTitle
import com.bambook.app.ui.components.SmallBadge
import com.bambook.app.ui.components.Waveform
import com.bambook.app.ui.components.placeholderBrush
import com.bambook.app.ui.theme.Bam
import com.bambook.app.ui.theme.SerifDisplay
import kotlinx.coroutines.launch
import java.io.File

/** Mime types offered in the system file picker. */
val BOOK_MIME_TYPES = arrayOf("*/*")

@Composable
fun HomeScreen(container: AppContainer, nav: NavController) {
    val books by container.books.observeAll().collectAsStateWithLifecycle(emptyList())
    val audiobooks by container.audio.observeBooks().collectAsStateWithLifecycle(emptyList())
    val importing by container.books.importing.collectAsStateWithLifecycle()
    val player by PlayerConnection.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) container.appScope.launch {
            val ids = container.books.importUris(uris)
            if (ids.size == 1) nav.navigate(Routes.reader(ids.first()))
        }
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) container.appScope.launch { container.books.importFolder(uri) }
    }

    val current = books.firstOrNull { it.lastOpenedAt > 0 } ?: books.firstOrNull()
    val lastAudio = audiobooks.firstOrNull { it.id == player.bookId } ?: audiobooks.firstOrNull()
    var menu by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(horizontal = 20.dp).padding(bottom = 110.dp),
    ) {
        // ---- top bar
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(Bam.Forest), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.MenuBook, null, tint = Bam.Cream, modifier = Modifier.size(17.dp))
            }
            Text("  Bambook", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Box {
                Box(
                    Modifier.size(42.dp).shadow(6.dp, CircleShape).clip(CircleShape).background(Bam.Paper).clickable { menu = true },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.MoreHoriz, "menu") }
                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("إضافة ملفات كتب") }, leadingIcon = { Icon(Icons.Rounded.Add, null) },
                        onClick = { menu = false; pickFiles.launch(BOOK_MIME_TYPES) })
                    DropdownMenuItem(text = { Text("استيراد فولدر كتب") }, leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null) },
                        onClick = { menu = false; pickFolder.launch(null) })
                    DropdownMenuItem(text = { Text("فولدر كتب صوتية") }, leadingIcon = { Icon(Icons.Rounded.Headphones, null) },
                        onClick = { menu = false; nav.navigate(Routes.AUDIO) })
                }
            }
        }

        // ---- hero
        HeroArt(current, Modifier.fillMaxWidth().height(250.dp).padding(top = 8.dp)) {
            current?.let { nav.navigate(Routes.reader(it.id)) } ?: pickFiles.launch(BOOK_MIME_TYPES)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                current?.title ?: "مكتبتك",
                style = MaterialTheme.typography.displaySmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(Icons.Rounded.Verified, null, tint = Bam.Coral, modifier = Modifier.padding(start = 8.dp).size(24.dp))
        }
        Text(
            if (current != null) listOf(current.author.ifBlank { "مؤلف غير معروف" }, BookFormat.valueOf(current.format).label, "${(current.progress * 100).toInt()}%").joinToString(" • ")
            else "PDF • EPUB • Kindle • Comics • Audio",
            color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp),
        )
        Text(
            if (importing != null) "جارٍ استيراد: $importing" else "كتبك وكتبك الصوتية في مكان واحد. اقرأ، استمع، وكمّل من حيث توقفت.",
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp),
        )
        if (importing != null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp), color = Bam.Coral, trackColor = Bam.Stroke)

        Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton("أضف كتباً", Icons.Rounded.Add, Modifier.weight(1.3f), dark = true, trailing = Icons.AutoMirrored.Rounded.ArrowForward) {
                pickFiles.launch(BOOK_MIME_TYPES)
            }
            PillButton("صوتيات", Icons.Rounded.Headphones, Modifier.weight(1f), dark = false) { nav.navigate(Routes.AUDIO) }
        }

        // ---- featured + tiles
        Row(Modifier.fillMaxWidth().padding(top = 22.dp).height(236.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FeaturedCard(current, Modifier.weight(1.05f).fillMaxHeight()) {
                current?.let { nav.navigate(Routes.reader(it.id)) } ?: pickFiles.launch(BOOK_MIME_TYPES)
            }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                val pdf = books.count { it.format == "PDF" }
                val kindle = books.count { it.format in setOf("EPUB", "MOBI", "AZW3", "FB2", "TXT", "HTML", "KFX") }
                val comics = books.count { BookFormat.valueOf(it.format).isComic }
                MenuTile("كتب PDF", "$pdf كتاب", Icons.Rounded.PictureAsPdf) { nav.navigate(Routes.library("pdf")) }
                MenuTile("EPUB و Kindle", "$kindle كتاب", Icons.Rounded.AutoStories, highlighted = true) { nav.navigate(Routes.library("ebook")) }
                MenuTile("كوميكس", "$comics مجلد", Icons.Rounded.CollectionsBookmark) { nav.navigate(Routes.library("comic")) }
            }
        }

        // ---- now playing
        NowPlayingCard(lastAudio, player.isPlaying && player.bookId == lastAudio?.id,
            progress = if (player.bookId == lastAudio?.id && player.durationMs > 0) player.positionMs.toFloat() / player.durationMs else 0.3f,
            modifier = Modifier.padding(top = 16.dp),
            onOpen = { lastAudio?.let { nav.navigate(Routes.player(it.id)) } ?: nav.navigate(Routes.AUDIO) },
            onPlay = {
                val b = lastAudio
                if (b == null) nav.navigate(Routes.AUDIO)
                else if (player.bookId == b.id) PlayerConnection.toggle()
                else container.appScope.launch { PlayerConnection.play(context, b, container.audio.getTracks(b.id)) }
            },
        )

        // ---- import folder card ("newsletter" in the reference)
        GlassCard(Modifier.fillMaxWidth().padding(top = 16.dp), radius = 20.dp) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Bam.CoralSoft), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.CreateNewFolder, null, tint = Bam.Coral)
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("استورد فولدر كامل", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("نبحث عن كل الكتب داخله تلقائياً", style = MaterialTheme.typography.bodySmall, color = Bam.Muted)
                }
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Bam.Coral).clickable { pickFolder.launch(null) }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("استيراد", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Color.White, modifier = Modifier.padding(start = 4.dp).size(16.dp))
                }
            }
        }

        // ---- recent covers
        if (books.size > 1) {
            SectionTitle("أحدث الكتب", Modifier.padding(top = 22.dp, bottom = 10.dp), action = "الكل") { nav.navigate(Routes.library()) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                books.take(4).forEach { b ->
                    Cover(b.coverPath, b.title, Modifier.weight(1f).aspectRatio(0.72f).clickable { nav.navigate(Routes.reader(b.id)) }, radius = 14.dp)
                }
                repeat((4 - books.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Cover inside a glassy, tilted frame with floating orbs – echoes the portrait art in the reference. */
@Composable
private fun HeroArt(book: Book?, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width * 0.5f, size.height * 0.5f)
            drawCircle(Brush.radialGradient(listOf(Bam.ForestTint, Color.Transparent), center = c, radius = size.height * 0.75f), radius = size.height * 0.75f, center = c)
            drawArc(Bam.Coral.copy(alpha = 0.6f), 200f, 120f, false, topLeft = Offset(size.width * 0.12f, size.height * 0.02f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.76f, size.height * 0.96f), style = Stroke(1.5f))
            drawArc(Bam.Forest.copy(alpha = 0.5f), 20f, 110f, false, topLeft = Offset(size.width * 0.08f, size.height * 0.06f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.84f, size.height * 0.9f), style = Stroke(1.5f))
            orb(Offset(size.width * 0.80f, size.height * 0.62f), 16f, Bam.Coral)
            orb(Offset(size.width * 0.82f, size.height * 0.10f), 9f, Bam.Coral)
            orb(Offset(size.width * 0.20f, size.height * 0.22f), 11f, Bam.Forest)
            orb(Offset(size.width * 0.88f, size.height * 0.92f), 10f, Bam.Forest)
            orb(Offset(size.width * 0.18f, size.height * 0.80f), 5f, Bam.ForestSoft)
        }
        Box(
            Modifier.size(width = 150.dp, height = 210.dp).rotate(-6f)
                .shadow(24.dp, RoundedCornerShape(42.dp, 22.dp, 48.dp, 26.dp), spotColor = Bam.Forest)
                .clip(RoundedCornerShape(42.dp, 22.dp, 48.dp, 26.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF2F7A57), Bam.Coral.copy(alpha = 0.8f))))
                .padding(5.dp)
                .clip(RoundedCornerShape(38.dp, 18.dp, 44.dp, 22.dp))
                .background(placeholderBrush(book?.title ?: "Bambook"))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (book?.coverPath != null) {
                AsyncImage(File(book.coverPath), book.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(if (book == null) Icons.Rounded.Add else Icons.AutoMirrored.Rounded.MenuBook, null, tint = Bam.Cream, modifier = Modifier.size(48.dp))
            }
        }
        SmallBadge(
            if (book == null) "ابدأ القراءة" else "تقرأ الآن",
            Modifier.align(Alignment.CenterStart).offset(x = 8.dp, y = 30.dp),
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.orb(center: Offset, r: Float, color: Color) {
    val rr = r * density
    drawCircle(
        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.9f), color, color.copy(alpha = 0.9f)), center = center + Offset(-rr * 0.4f, -rr * 0.4f), radius = rr * 1.6f),
        radius = rr, center = center,
    )
}

@Composable
private fun FeaturedCard(book: Book?, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Box(modifier.shadow(14.dp, shape).clip(shape).background(placeholderBrush(book?.title ?: "x")).clickable(onClick = onClick)) {
        if (book?.coverPath != null) {
            AsyncImage(File(book.coverPath), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Bam.Forest.copy(alpha = 0.55f), Bam.Forest.copy(alpha = 0.92f)))))
        SmallBadge("تابع القراءة", Modifier.padding(10.dp))
        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            Text(
                book?.title ?: "أضف أول كتاب", color = Color.White, fontFamily = SerifDisplay,
                style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (book != null) "${(book.progress * 100).toInt()}% مكتمل" else "PDF، EPUB، AZW3، CBR…",
                color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp),
            )
            if (book != null) ProgressLine(book.progress, Modifier.fillMaxWidth(0.7f).padding(top = 8.dp), track = Color.White.copy(alpha = 0.3f))
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(12.dp)) {
            CoralCircleButton(Icons.AutoMirrored.Rounded.ArrowForward, 44.dp, onClick = onClick)
        }
    }
}

@Composable
private fun NowPlayingCard(book: AudioBook?, playing: Boolean, progress: Float, modifier: Modifier, onOpen: () -> Unit, onPlay: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier.fillMaxWidth().shadow(14.dp, shape).clip(shape)
            .background(Brush.horizontalGradient(listOf(Bam.Forest, Color(0xFF10271F))))
            .clickable(onClick = onOpen).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(book?.coverPath, book?.title ?: "Audio", Modifier.size(64.dp), radius = 14.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(if (playing) "يُشغَّل الآن" else "كتاب صوتي", color = Bam.Cream.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
            Text(book?.title ?: "اختر فولدر كتبك الصوتية", color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(book?.let { it.author.ifBlank { it.narrator } } ?: "", color = Bam.Cream.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
        Waveform(progress, Modifier.width(70.dp).height(26.dp), bars = 18)
        Box(
            Modifier.padding(start = 10.dp).size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))
                .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape).clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White)
        }
    }
}
