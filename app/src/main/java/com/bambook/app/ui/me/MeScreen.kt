package com.bambook.app.ui.me

import com.bambook.app.ui.components.sideRoom
import com.bambook.app.ui.components.isWide
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.bambook.app.AppContainer
import com.bambook.app.data.StatsMath
import com.bambook.app.data.Wishes
import com.bambook.app.data.Words
import com.bambook.app.ui.Routes
import com.bambook.app.ui.components.LineRow
import com.bambook.app.ui.components.LitDial
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.home.RandomPickDialog
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.stats.minutes
import com.bambook.app.ui.stats.perDay
import com.bambook.app.ui.stats.short
import com.bambook.app.ui.theme.Bam
import java.time.LocalDate

/** Everything that is the reader's own: today's goal, the week, quotes, words, wishes and favourites. */
@Composable
fun MeScreen(container: AppContainer, nav: NavController) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val books by remember { container.books.observeAll() }.collectAsStateWithLifecycle(emptyList())
    val quotes by remember { container.books.observeAllHighlights() }.collectAsStateWithLifecycle(emptyList())
    val words by Words.all.collectAsStateWithLifecycle()
    val wishes by Wishes.all.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        Words.load(context)
        Wishes.load(context)
    }
    var picking by remember { mutableStateOf(false) }
    if (picking) RandomPickDialog(container, nav) { picking = false }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp + sideRoom(if (isWide()) 1000.dp else 640.dp)).padding(top = 12.dp, bottom = 180.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.t("صفحتي", "My page"), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            RoundButton(Icons.Rounded.Settings, s.t("الإعدادات", "Settings"), size = 44.dp) { nav.navigate(Routes.SETTINGS) }
        }

        val week: @Composable () -> Unit = {
            WeekCard(container, nav, reading = books.count { it.progress > 0.005f && it.progress < 0.98f }, finished = books.count { it.progress >= 0.98f }, s)
        }
        val lists: @Composable () -> Unit = {
            Group {
                val due = words.count { it.due <= System.currentTimeMillis() }
                LineRow(Icons.Rounded.FormatQuote, s.t("اقتباساتي", "My quotes"), "${quotes.size}") { nav.navigate(Routes.QUOTES) }
                Divide()
                LineRow(Icons.Rounded.Spellcheck, s.t("كلماتي", "My words"), if (due > 0) s.t("للمراجعة: $due", "To practise: $due") else "${words.size}") { nav.navigate(Routes.WORDS) }
                Divide()
                LineRow(Icons.Rounded.BookmarkAdd, s.t("أريد قراءته", "Want to read"), "${wishes.size}") { nav.navigate(Routes.WISHES) }
                Divide()
                LineRow(Icons.Rounded.Favorite, s.t("المفضلة", "Favorites"), "${books.count { it.favorite }}") { nav.navigate(Routes.library("fav")) }
            }

            Group {
                LineRow(Icons.Rounded.Casino, s.t("كتاب عشوائي", "A random book"), "") { picking = true }
                Divide()
                val paper by container.settings.paper.collectAsStateWithLifecycle()
                LineRow(Icons.Rounded.Contrast, s.t("وضع الورق", "Paper mode"), "", end = {
                    Switch(paper, { container.settings.setPaper(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Bam.Coral), modifier = Modifier.height(24.dp))
                }) { container.settings.setPaper(!paper) }
            }
        }
        if (isWide()) Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1f)) { week() }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) { lists() }
        } else {
            week()
            lists()
        }
    }
}

/** Today's goal, the last seven days as small bars, and the way to the full statistics. */
@Composable
private fun WeekCard(container: AppContainer, nav: NavController, reading: Int, finished: Int, s: Strings) {
    val times by remember { container.stats.observe() }.collectAsStateWithLifecycle(emptyList())
    val goal by container.settings.goalMin.collectAsStateWithLifecycle()
    val perDay = remember(times) { times.perDay() }
    val today = LocalDate.now()
    val done = minutes(perDay[today.toEpochDay()] ?: 0)
    val streak = StatsMath.streak(perDay, goal * 60_000L, today.toEpochDay())
    Column(Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(30.dp), 7.dp).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LitDial((done.toFloat() / goal).coerceIn(0f, 1f), Modifier.size(86.dp)) { Text("$done", style = MaterialTheme.typography.headlineSmall) }
            Column(Modifier.weight(1f).padding(start = 18.dp)) {
                Text(if (done >= goal) s.t("أكملت هدف اليوم", "Today's goal is done") else s.t("هدف اليوم", "Today's goal"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(s.t("$done من $goal ${s.minAr(goal)}", "$done of $goal min"), color = Bam.Muted, style = MaterialTheme.typography.bodyMedium)
                if (streak > 0) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LocalFireDepartment, null, tint = Bam.Coral, modifier = Modifier.size(19.dp))
                    val row = if (streak == 1) s.t("يوم واحد", "1 day")
                    else s.t(if (streak == 2) "يومان متتاليان" else if (streak <= 10) "$streak أيام متتالية" else "$streak يومًا متتاليًا", "$streak days in a row")
                    Text(row, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 5.dp))
                }
            }
        }

        val week = (6L downTo 0L).map { today.minusDays(it) }
        val spent = week.map { perDay[it.toEpochDay()] ?: 0L }
        val top = maxOf(spent.max(), goal * 60_000L).toFloat()
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp).clearAndSetSemantics { contentDescription = week.indices.joinToString(s.comma) { "${short(week[it].dayOfWeek, s.locale)}: ${minutes(spent[it])}" } },
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom,
        ) {
            week.forEachIndexed { i, day ->
                val now = i == week.lastIndex
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 6.dp).height((4 + 60 * (spent[i] / top)).dp).clip(RoundedCornerShape(8.dp)).background(if (now) Bam.Coral else Bam.Coral.copy(alpha = 0.3f)))
                    Text(
                        short(day.dayOfWeek, s.locale), color = if (now) Bam.Ink else Bam.Muted, style = MaterialTheme.typography.labelSmall, fontWeight = if (now) FontWeight.Bold else null,
                        maxLines = 1, softWrap = false, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Count(s.t("قيد القراءة", "Reading"), reading, Modifier.weight(1f)) { nav.navigate(Routes.library("reading")) }
            Count(s.t("المكتملة", "Finished"), finished, Modifier.weight(1f)) { nav.navigate(Routes.library("done")) }
        }
        Text(
            s.t("كل الإحصائيات", "All statistics"), color = Bam.Coral, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(50)).clickable { nav.navigate(Routes.STATS) }.padding(vertical = 8.dp),
        )
    }
}

@Composable
private fun Count(label: String, n: Int, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(Bam.Stroke.copy(alpha = 0.45f)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.weight(1f))
        Text("$n", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(26.dp), 6.dp)) { content() }
}

@Composable
private fun Divide() = Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(Bam.Stroke))
