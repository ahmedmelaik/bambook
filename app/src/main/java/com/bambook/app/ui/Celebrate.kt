package com.bambook.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bambook.app.AppContainer
import com.bambook.app.data.DailyTime
import com.bambook.app.ui.i18n.LocalStrings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** Days in a row with some reading or listening, up to today (or yesterday, if today is still empty). */
fun streak(days: List<DailyTime>): Int {
    val on = days.filter { it.ms >= 60_000 }.map { it.day }.toHashSet()
    var d = LocalDate.now().toEpochDay()
    if (d !in on) d -= 1
    var n = 0
    while (d in on) { n++; d-- }
    return n
}

private sealed class Moment {
    class Finished(val title: String, val nth: Int) : Moment()
    class Goal(val minutes: Int) : Moment()
}

/**
 * A short celebration with confetti when a book is finished for the first time, or the day's goal is reached.
 * Each happens once: what was celebrated is remembered.
 */
@Composable
fun CelebrationHost(container: AppContainer) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("app", android.content.Context.MODE_PRIVATE) }
    // Only finished books matter here; progress saved every few seconds while reading must not wake this up.
    val books by remember {
        container.books.observeAll().map { all -> all.filter { it.finishedAt > 0 } }.distinctUntilChanged { a, b -> a.map { it.id to it.finishedAt } == b.map { it.id to it.finishedAt } }
    }.collectAsStateWithLifecycle(emptyList())
    val days by remember { container.stats.observe().map { d -> d.filter { it.day >= LocalDate.now().toEpochDay() } }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(emptyList())
    val goal by container.settings.goalMin.collectAsStateWithLifecycle()
    var moment by remember { mutableStateOf<Moment?>(null) }

    LaunchedEffect(books) {
        val done = prefs.getStringSet("celebrated", null)
        if (done == null) {
            // First run of this version: books finished before do not count.
            prefs.edit().putStringSet("celebrated", books.filter { it.finishedAt > 0 }.map { it.id.toString() }.toSet()).apply()
            return@LaunchedEffect
        }
        val fresh = books.firstOrNull { it.finishedAt > 0 && it.id.toString() !in done && System.currentTimeMillis() - it.finishedAt < 3_600_000 } ?: return@LaunchedEffect
        prefs.edit().putStringSet("celebrated", done + fresh.id.toString()).apply()
        val year = LocalDate.now().year
        val nth = books.count { it.finishedAt > 0 && java.time.Instant.ofEpochMilli(it.finishedAt).atZone(ZoneId.systemDefault()).year == year }
        moment = Moment.Finished(fresh.title, nth)
    }
    LaunchedEffect(days, goal) {
        if (goal <= 0) return@LaunchedEffect
        val today = LocalDate.now().toEpochDay()
        val min = (days.filter { it.day == today }.sumOf { it.ms } / 60_000).toInt()
        if (min >= goal && prefs.getLong("goalDay", -1) != today) {
            prefs.edit().putLong("goalDay", today).apply()
            // Not on the first launch of a day that was already done before this version.
            if (moment == null) moment = Moment.Goal(min)
        }
    }

    val m = moment
    AnimatedVisibility(m != null, enter = fadeIn() + scaleIn(initialScale = 0.85f), exit = fadeOut()) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
                .clickable(remember { MutableInteractionSource() }, null) { moment = null },
            contentAlignment = Alignment.Center,
        ) {
            Confetti()
            val (title, sub) = when (m) {
                is Moment.Finished -> s.t("أنهيت «${m.title}»!", "You finished “${m.title}”!") to
                    s.t("الكتاب رقم ${m.nth} هذا العام. أحسنت!", "Book number ${m.nth} this year. Well done!")
                is Moment.Goal -> s.t("حققت هدف اليوم!", "Today's goal reached!") to
                    s.t("قرأت ${m.minutes} ${s.minAr(m.minutes)} اليوم.", "You read ${m.minutes} minutes today.")
                null -> "" to ""
            }
            Column(
                Modifier.padding(32.dp).fillMaxWidth().shadow(24.dp, RoundedCornerShape(30.dp), spotColor = Color(0xFFE8714F))
                    .clip(RoundedCornerShape(30.dp)).background(Brush.linearGradient(listOf(Color(0xFFE8714F), Color(0xFFF4A259))))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(if (m is Moment.Goal) "🎯" else "🎉", fontSize = 44.sp)
                Text(title, color = Color.White, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text(sub, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                    if (m is Moment.Finished) Text(
                        s.t("شارك", "Share"), color = Color.White, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.22f)).clickable {
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(android.content.Intent.EXTRA_TEXT, s.t("أنهيت قراءة «${m.title}» 📚", "I just finished “${m.title}” 📚"))
                            context.startActivity(android.content.Intent.createChooser(send, null))
                        }.padding(horizontal = 18.dp, vertical = 9.dp),
                    )
                    Text(
                        s.t("رائع", "Great"), color = Color(0xFFE8714F), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(CircleShape).background(Color.White).clickable { moment = null }.padding(horizontal = 22.dp, vertical = 9.dp),
                    )
                }
            }
        }
    }
    LaunchedEffect(m) { if (m != null) { delay(9000); if (moment === m) moment = null } }
}

/** Paper bits falling and turning. */
@Composable
private fun Confetti() {
    val bits = remember { Random(5).let { r -> List(70) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat()) } } }
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(3200, easing = LinearEasing)) }
    val colors = listOf(Color(0xFFE8714F), Color(0xFFF6CF5B), Color(0xFF6CD3C1), Color(0xFFC4A3FF), Color(0xFFFFFFFF), Color(0xFF7FB3FF))
    Canvas(Modifier.fillMaxSize()) {
        bits.forEachIndexed { i, b ->
            val p = (t.value * (0.7f + b[2] * 0.6f) - b[1] * 0.3f).coerceAtLeast(0f)
            if (p <= 0f || p > 1.2f) return@forEachIndexed
            val x = b[0] * size.width + kotlin.math.sin((p * 6 + b[3] * 6).toDouble()).toFloat() * 24 * density
            val y = -20 * density + p * size.height * 1.05f
            rotate(p * 720 * (b[3] - 0.5f), Offset(x, y)) {
                drawRect(colors[i % colors.size], Offset(x - 4 * density, y - 2.5f * density), Size(8 * density, 5 * density))
            }
        }
    }
}
