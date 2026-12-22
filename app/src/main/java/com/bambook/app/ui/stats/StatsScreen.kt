package com.bambook.app.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.bambook.app.AppContainer
import com.bambook.app.data.DailyTime
import com.bambook.app.data.ReadingStats
import com.bambook.app.data.StatsMath
import com.bambook.app.data.mostUsed
import com.bambook.app.ui.Routes
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.Cover
import com.bambook.app.ui.components.LitDial
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.i18n.AppLang
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.reader.shareText
import com.bambook.app.ui.theme.Bam
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

// Reading is coral and listening is blue everywhere on this screen; the pair stays apart for colour-blind readers.
private val ReadColor = Color(0xFFDB6240)
private val HeardColor = Color(0xFF3F84C4)

fun minutes(ms: Long): Int = (ms / 60_000).toInt()

/** "45 دقيقة" or "3 س 20 د". */
fun spell(ms: Long, s: Strings): String {
    val m = minutes(ms)
    return if (m < 60) s.t("$m دقيقة", "$m min") else if (m % 60 == 0) s.t("${m / 60} س", "${m / 60} h") else s.t("${m / 60} س ${m % 60} د", "${m / 60} h ${m % 60} min")
}

fun Iterable<DailyTime>.perDay(): Map<Long, Long> = groupBy { it.day }.mapValues { (_, v) -> v.sumOf { it.ms } }

private fun dateOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

private class Finished(val id: Long, val title: String, val author: String, val cover: String?, val at: Long, val audio: Boolean)

/** Today's goal, the last seven days, and a report of each year. */
@Composable
fun StatsScreen(container: AppContainer, nav: NavController) {
    val s = LocalStrings.current
    val locale = if (s.lang == AppLang.AR) Locale("ar") else Locale.ENGLISH
    val context = LocalContext.current
    val all by remember { container.stats.observe() }.collectAsStateWithLifecycle(emptyList())
    val books by remember { container.books.observeAll() }.collectAsStateWithLifecycle(emptyList())
    val audio by remember { container.audio.observeBooks() }.collectAsStateWithLifecycle(emptyList())
    val goal by container.settings.goalMin.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val byDay = remember(all) { all.perDay() }
    val goalMs = goal * 60_000L
    fun of(day: LocalDate, kind: String) = all.firstOrNull { it.day == day.toEpochDay() && it.kind == kind }?.ms ?: 0L

    // A book and its linked audiobook are one finished book.
    val finished = remember(books, audio) {
        val linked = books.filter { it.finishedAt > 0 }.map { it.audioId }.toSet()
        (
            books.filter { it.finishedAt > 0 }.map { Finished(it.id, it.title, it.author, it.coverPath, it.finishedAt, false) } +
                audio.filter { it.finishedAt > 0 && it.id !in linked }.map { Finished(it.id, it.title, it.author, it.coverPath, it.finishedAt, true) }
            ).sortedByDescending { it.at }
    }
    val years = remember(all, finished) { (all.map { LocalDate.ofEpochDay(it.day).year } + finished.map { dateOf(it.at).year } + today.year).distinct().sortedDescending() }
    var year by rememberSaveable { mutableIntStateOf(today.year) }
    var card by remember { mutableStateOf<YearSummary?>(null) }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 50.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, s.t("رجوع", "Back")) { nav.popBackStack() }
            Text(s.t("وقت القراءة", "Reading time"), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 14.dp))
        }

        // ---- today
        val now = byDay[today.toEpochDay()] ?: 0
        Box(Modifier.fillMaxWidth().padding(top = 18.dp), contentAlignment = Alignment.Center) {
            LitDial((now.toFloat() / goalMs).coerceIn(0f, 1f), Modifier.size(224.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${minutes(now)}", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                    Text(s.t("من $goal دقيقة اليوم", "of $goal min today"), color = Bam.Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.Rounded.Remove, s.t("تقليل الهدف", "Lower the goal"), size = 40.dp) { container.settings.setGoal(goal - 5) }
            Text(s.t("الهدف: $goal دقيقة يوميًا", "Goal: $goal min a day"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp))
            RoundButton(Icons.Rounded.Add, s.t("زيادة الهدف", "Raise the goal"), size = 40.dp) { container.settings.setGoal(goal + 5) }
        }
        val streak = StatsMath.streak(byDay, goalMs, today.toEpochDay())
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(Icons.Rounded.LocalFireDepartment, "$streak", s.t("أيام متتالية", "Day streak"), Bam.Coral, Modifier.weight(1f))
            Tile(Icons.AutoMirrored.Rounded.MenuBook, spell(of(today, ReadingStats.READ), s), s.t("قراءة اليوم", "Read today"), ReadColor, Modifier.weight(1f))
            Tile(Icons.Rounded.Headphones, spell(of(today, ReadingStats.LISTEN), s), s.t("استماع اليوم", "Heard today"), HeardColor, Modifier.weight(1f))
        }

        // ---- last seven days
        Text(s.t("آخر 7 أيام", "Last 7 days"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 28.dp))
        val week = (6L downTo 0L).map { today.minusDays(it) }
        Bars(
            week.map { of(it, ReadingStats.READ) to of(it, ReadingStats.LISTEN) }, week.map { short(it.dayOfWeek, locale) },
            week.map { it.dayOfWeek.getDisplayName(TextStyle.FULL, locale) }, goalMs, s,
        )

        // ---- the year
        Row(Modifier.padding(top = 30.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(s.t("تقرير $year", "$year report"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            val mine = all.filter { LocalDate.ofEpochDay(it.day).year == year }
            val done = finished.filter { dateOf(it.at).year == year }
            RoundButton(Icons.Rounded.Share, s.t("مشاركة التقرير", "Share the report")) {
                val byDayYear = mine.perDay()
                card = YearSummary(
                    year, done.map { Triple(it.title, it.author, it.cover) }, mine.filter { it.kind == ReadingStats.READ }.sumOf { it.ms },
                    mine.filter { it.kind == ReadingStats.LISTEN }.sumOf { it.ms }, byDayYear.count { it.value >= 60_000 }, StatsMath.longestStreak(byDayYear, goalMs),
                    done.map { it.author }.mostUsed().firstOrNull(),
                    StatsMath.months(all, year).withIndex().maxByOrNull { it.value.first + it.value.second }?.takeIf { it.value.first + it.value.second >= 60_000 }
                        ?.let { Month.of(it.index + 1).getDisplayName(TextStyle.FULL, locale) },
                )
            }
            card?.let { y -> YearCardSheet(y, onText = {
                shareText(
                    context,
                    listOf(
                        s.t("قراءاتي في $year", "My reading in $year"),
                        s.t("الكتب المكتملة: ${done.size}", "Books finished: ${done.size}"),
                        s.t("وقت القراءة: ", "Reading time: ") + spell(mine.filter { it.kind == ReadingStats.READ }.sumOf { it.ms }, s),
                        s.t("وقت الاستماع: ", "Listening time: ") + spell(mine.filter { it.kind == ReadingStats.LISTEN }.sumOf { it.ms }, s),
                    ).plus(done.map { "• ${it.title}" + if (it.author.isBlank()) "" else " — ${it.author}" }).joinToString("\n"),
                )
            }) { card = null } }
        }
        if (years.size > 1) LazyRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(years) { y -> Chip("$y", y == year) { year = y } } }
        YearReport(all, finished.filter { dateOf(it.at).year == year }, year, goalMs, locale, s) { nav.navigate(if (it.audio) Routes.player(it.id) else Routes.reader(it.id)) }
    }
}

private fun short(d: DayOfWeek, locale: Locale) = if (locale.language == "ar") d.getDisplayName(TextStyle.FULL, locale).removePrefix("ال") else d.getDisplayName(TextStyle.SHORT, locale)

@Composable
private fun YearReport(all: List<DailyTime>, done: List<Finished>, year: Int, goalMs: Long, locale: Locale, s: Strings, onOpen: (Finished) -> Unit) {
    val mine = remember(all, year) { all.filter { LocalDate.ofEpochDay(it.day).year == year } }
    val byDay = remember(mine) { mine.perDay() }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Fact("${done.size}", s.t("كتب مكتملة", "Books finished"), Modifier.weight(1f))
        Fact(spell(mine.sumOf { it.ms }, s), s.t("إجمالي الوقت", "Total time"), Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Fact("${byDay.count { it.value >= 60_000 }}", s.t("أيام قرأت فيها", "Days with reading"), Modifier.weight(1f))
        Fact("${StatsMath.longestStreak(byDay, goalMs)}", s.t("أطول سلسلة أيام", "Longest streak"), Modifier.weight(1f))
    }
    Bars(
        StatsMath.months(all, year), List(12) { "${it + 1}" }, Month.entries.map { it.getDisplayName(TextStyle.FULL, locale) }, 0, s,
    )
    byDay.maxByOrNull { it.value }?.takeIf { it.value >= 60_000 }?.let { (d, ms) ->
        val day = LocalDate.ofEpochDay(d)
        Line(s.t("أفضل يوم", "Best day"), "${day.dayOfMonth} ${day.month.getDisplayName(TextStyle.FULL, locale)} • ${spell(ms, s)}")
    }
    done.map { it.author }.mostUsed().firstOrNull()?.let { Line(s.t("أكثر مؤلف أكملت له", "Most finished author"), it) }
    if (done.isNotEmpty()) {
        Text(s.t("كتب أكملتها", "Books you finished"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 18.dp, bottom = 10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(done, key = { "${it.audio}${it.id}" }) { f ->
                Column(Modifier.width(92.dp).clickable { onOpen(f) }) {
                    Cover(f.cover, f.title, Modifier.size(92.dp, 134.dp), radius = 14.dp)
                    Text(f.title, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
                }
            }
        }
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Text(label, color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Tile(icon: ImageVector, value: String, label: String, tint: Color, modifier: Modifier) {
    Column(modifier.soft(Tone.CARD, RoundedCornerShape(22.dp), 5.dp).padding(horizontal = 8.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
        Text(label, color = Bam.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun Fact(value: String, label: String, modifier: Modifier) {
    Column(modifier.soft(Tone.CARD, RoundedCornerShape(22.dp), 5.dp).padding(16.dp)) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, color = Bam.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
}

/** Stacked bars of reading and listening; tap a bar for its exact time. [goal] draws a line, 0 for none. */
@Composable
private fun Bars(values: List<Pair<Long, Long>>, labels: List<String>, names: List<String>, goal: Long, s: Strings) {
    var picked by remember(values.size, names) { mutableStateOf<Int?>(null) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val top = maxOf(values.maxOfOrNull { it.first + it.second } ?: 0, goal, 10 * 60_000L).toFloat()
    val line = Bam.Muted.copy(alpha = 0.5f)
    val base = Bam.Stroke
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).soft(Tone.CARD, RoundedCornerShape(26.dp), 5.dp).padding(16.dp)) {
        Text(
            picked?.let { i -> "${names[i]} • ${s.t("قراءة", "read")} ${spell(values[i].first, s)} • ${s.t("استماع", "heard")} ${spell(values[i].second, s)}" }
                ?: if (goal > 0) s.t("الخط المتقطع هو هدفك اليومي", "The dashed line is your daily goal") else s.t("اضغط على شهر لعرض وقته", "Tap a month to see its time"),
            style = MaterialTheme.typography.bodySmall, color = if (picked != null) Bam.Ink else Bam.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Canvas(
            Modifier.fillMaxWidth().padding(top = 12.dp).height(130.dp)
                .semantics { contentDescription = values.indices.joinToString("، ") { "${names[it]}: ${minutes(values[it].first + values[it].second)}" } }
                .pointerInput(values, rtl) {
                    detectTapGestures { p ->
                        val i = (p.x / (size.width / values.size.toFloat())).toInt().coerceIn(0, values.size - 1).let { if (rtl) values.size - 1 - it else it }
                        picked = if (picked == i) null else i
                    }
                },
        ) {
            val slot = size.width / values.size
            val bar = minOf(slot * 0.55f, 22.dp.toPx())
            val r = CornerRadius(4.dp.toPx())
            val gap = 2.dp.toPx()
            drawLine(base, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            values.forEachIndexed { i, (read, heard) ->
                val k = if (rtl) values.size - 1 - i else i
                val x = slot * k + (slot - bar) / 2
                val fade = if (picked == null || picked == i) 1f else 0.4f
                var floor = size.height
                val parts = listOf(read to ReadColor, heard to HeardColor).filter { it.first >= 60_000 }
                parts.forEachIndexed { n, (ms, c) ->
                    val h = (size.height * (ms / top)).coerceAtLeast(2.dp.toPx())
                    val rect = Rect(x, floor - h, x + bar, floor)
                    if (n == parts.lastIndex) drawPath(Path().apply { addRoundRect(RoundRect(rect, topLeft = r, topRight = r)) }, c.copy(alpha = fade))
                    else drawRect(c.copy(alpha = fade), rect.topLeft, Size(bar, h))
                    floor -= h + gap
                }
            }
            if (goal > 0) {
                val y = size.height * (1 - goal / top)
                drawLine(line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            labels.forEach { Text(it, Modifier.weight(1f), color = Bam.Muted, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1, softWrap = false) }
        }
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Key(ReadColor, s.t("قراءة", "Reading"))
            Spacer(Modifier.width(18.dp))
            Key(HeardColor, s.t("استماع", "Listening"))
        }
    }
}

@Composable
private fun Key(c: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(c))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Bam.Muted, modifier = Modifier.padding(start = 6.dp))
    }
}
