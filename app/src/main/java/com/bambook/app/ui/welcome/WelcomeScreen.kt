package com.bambook.app.ui.welcome

import androidx.compose.foundation.layout.fillMaxHeight
import com.bambook.app.ui.components.clearSides
import com.bambook.app.ui.components.sideRoom
import com.bambook.app.ui.components.isLow
import com.bambook.app.ui.components.isWide
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bambook.app.AppContainer
import com.bambook.app.data.AppSettings
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.ui.settings.LanguageChips
import com.bambook.app.ui.i18n.currentHour
import com.bambook.app.ui.i18n.tr
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.settings.StyleCard
import com.bambook.app.ui.settings.rememberRestore
import com.bambook.app.ui.theme.AppStyle
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.launch

private val Green = Color(0xFF1D3A30)
private val OnGreen = Color(0xFFF4EEE4)
private val OnGreenSoft = Color(0xFFB9C7BF)
private const val PAGES = 6
private const val NAME_PAGE = 4

/** Shown once, on the first start of a new install: language, what the app does (reading, listening, keeping at it), the reader's name and the look. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WelcomeScreen(container: AppContainer) {
    val pager = rememberPagerState { PAGES }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val typing = WindowInsets.isImeVisible
    var name by rememberSaveable { mutableStateOf(container.settings.userName.value) }

    fun go(page: Int) {
        focus.clearFocus()
        scope.launch { pager.animateScrollToPage(page) }
    }
    fun next() {
        container.settings.setUserName(name)
        if (pager.currentPage < PAGES - 1) go(pager.currentPage + 1) else container.settings.finishWelcome()
    }
    BackHandler(pager.currentPage > 0) { go(pager.currentPage - 1) }

    val side = sideRoom(560.dp)
    val low = isLow()
    Column(Modifier.fillMaxSize().background(Green).imePadding()) {
        Box(Modifier.weight(1f)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !typing) { page ->
                when (page) {
                    0 -> HelloPage(container)
                    1 -> ReadPage()
                    2 -> ListenPage()
                    3 -> KeepPage()
                    NAME_PAGE -> NamePage(name, typing, { name = it.replace("\n", " ").take(AppSettings.MAX_NAME) }) { next() }
                    else -> ThemePage(container)
                }
            }
            if (pager.currentPage in 1 until PAGES - 1) Text(
                tr("تخطٍّ", "Skip"), color = OnGreenSoft, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.align(if (isWide()) Alignment.TopStart else Alignment.TopEnd).statusBarsPadding().clearSides().padding(10.dp).clip(CircleShape).clickable { container.settings.setUserName(name); go(PAGES - 1) }.padding(14.dp, 8.dp),
            )
        }
        Column(Modifier.fillMaxWidth().background(Bam.Cream).navigationBarsPadding().padding(start = 24.dp + side, end = 24.dp + side, top = if (low) 8.dp else 12.dp, bottom = if (low) 8.dp else 20.dp)) {
            if (!typing) Row(Modifier.align(Alignment.CenterHorizontally).padding(bottom = if (low) 8.dp else 22.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                repeat(PAGES) { i ->
                    val on = i == pager.currentPage
                    val w by animateDpAsState(if (on) 24.dp else 7.dp, label = "dot")
                    val c by animateColorAsState(if (on) Bam.Coral else Bam.Muted.copy(alpha = 0.35f), label = "dotColor")
                    Box(Modifier.size(w, 7.dp).clip(CircleShape).background(c))
                }
            }
            PillButton(
                when (pager.currentPage) {
                    0 -> tr("ابدأ", "Start")
                    PAGES - 1 -> tr("ابدأ القراءة", "Start reading")
                    else -> tr("التالي", "Next")
                },
                null, Modifier.fillMaxWidth().height(if (low) 46.dp else 58.dp),
            ) { next() }
        }
    }
}

/** Green panel on top and a rounded sheet under it; [top] is the panel's share of the height. */
@Composable
private fun Page(top: Float, header: @Composable () -> Unit, sheet: @Composable ColumnScope.() -> Unit) {
    if (isWide()) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(0.42f).fillMaxHeight().statusBarsPadding(), contentAlignment = Alignment.Center) { header() }
            Column(
                Modifier.weight(0.58f).fillMaxHeight().clip(RoundedCornerShape(topStart = 40.dp)).background(Bam.Cream)
                    .verticalScroll(rememberScrollState()).statusBarsPadding().clearSides().padding(horizontal = 24.dp, vertical = 16.dp),
                content = sheet,
            )
        }
        return
    }
    val share by animateFloatAsState(top, label = "panel")
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(share).statusBarsPadding(), contentAlignment = Alignment.Center) { header() }
        Column(
            Modifier.fillMaxWidth().weight(1f - share).clip(RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)).background(Bam.Cream)
                .verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 30.dp, bottom = 12.dp),
            content = sheet,
        )
    }
}

@Composable
private fun PanelTitle(title: String, sub: String?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Text(title, color = OnGreen, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        if (sub != null) Text(sub, color = OnGreenSoft, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun SheetTitle(title: String, sub: String) {
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Bam.Ink)
    Text(sub, color = Bam.Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp, bottom = 20.dp))
}

@Composable
private fun HelloPage(container: AppContainer) {
    Page(0.42f, header = {
        Box(Modifier.fillMaxWidth().height(230.dp), contentAlignment = Alignment.Center) {
            FakeCover(Color(0xFF8A6A52), Color(0xFF5E4636), 78.dp, 9f, Modifier.size(112.dp, 166.dp))
            FakeCover(Color(0xFFE98A68), Color(0xFFC9512F), (-78).dp, -9f, Modifier.size(112.dp, 166.dp))
            FakeCover(Color(0xFF3A7561), Color(0xFF234E40), 0.dp, 0f, Modifier.size(126.dp, 188.dp), Icons.AutoMirrored.Rounded.MenuBook)
        }
    }) {
        SheetTitle(tr("أهلًا بك في Pickbook", "Welcome to Pickbook"), tr("مكتبتك للكتب المقروءة والمسموعة.", "Your library for books you read and listen to."))
        LanguageChips(container)
        val restore = rememberRestore(container) { container.settings.finishWelcome() }
        Text(
            tr("لديّ نسخة احتياطية", "I have a backup"), color = Bam.Coral, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 18.dp).clip(CircleShape).clickable { restore() }.padding(vertical = 8.dp, horizontal = 4.dp),
        )
    }
}

@Composable
private fun FakeCover(from: Color, to: Color, x: Dp, tilt: Float, modifier: Modifier, icon: ImageVector? = null) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier.offset(x = x, y = if (tilt == 0f) 0.dp else 12.dp).rotate(tilt).then(modifier).shadow(12.dp, shape).clip(shape).background(Brush.verticalGradient(listOf(from, to))),
        contentAlignment = Alignment.Center,
    ) { if (icon != null) Icon(icon, null, tint = OnGreen.copy(alpha = 0.9f), modifier = Modifier.size(46.dp)) }
}

@Composable
private fun ReadPage() = Features(tr("اقرأ\nكما تحب", "Read\nyour way")) {
    Feature(Icons.AutoMirrored.Rounded.MenuBook, tr("كل أنواع الكتب", "Every kind of book"), tr("EPUB وPDF وKindle والقصص المصورة", "EPUB, PDF, Kindle and comics"))
    Feature(Icons.Rounded.TextFields, tr("صفحات كما تحبها", "Pages as you like them"), tr("الخطوط والألوان والضوء الدافئ وحركة التقليب", "Fonts, colours, warm light and page turns"))
    Feature(Icons.Rounded.EditNote, tr("ملاحظات دون أن تترك مكانك", "Notes without losing your place"), tr("الهوامش والتظليل والعلامات", "Footnotes, highlights and bookmarks"))
    Feature(Icons.Rounded.Translate, tr("المعنى والترجمة", "Meaning and translation"), tr("اضغط مطولًا على أي كلمة", "Long-press any word"))
}

@Composable
private fun ListenPage() = Features(tr("استمع\nأينما كنت", "Listen\nanywhere")) {
    Feature(Icons.Rounded.Headphones, tr("كتب صوتية", "Audiobooks"), tr("بالفصول والسرعة ومؤقت النوم", "Chapters, speed and a sleep timer"))
    Feature(Icons.Rounded.RecordVoiceOver, tr("اقرأ لي", "Read to me"), tr("أي كتاب نصي بصوت مسموع", "Any text book, read aloud"))
    Feature(Icons.Rounded.Link, tr("الكتاب ونسخته الصوتية معًا", "Book and audiobook together"), tr("انتقل من الصفحة إلى الصوت", "Go from the page to the voice"))
    Feature(Icons.Rounded.DirectionsCar, tr("في السيارة", "In the car"), tr("عبر Android Auto وشاشة القفل", "Android Auto and your lock screen"))
}

@Composable
private fun KeepPage() = Features(tr("داوم على\nالقراءة", "Keep\nreading")) {
    Feature(Icons.Rounded.CollectionsBookmark, tr("رفوف وسلاسل", "Shelves and series"), tr("مكتبتك بالترتيب الذي تريده", "Your library, arranged your way"))
    Feature(Icons.Rounded.LocalFireDepartment, tr("هدف يومي وتذكير", "Daily goal and reminder"), tr("وتابع أيامك المتتالية", "And see your days in a row"))
    Feature(Icons.Rounded.FormatQuote, tr("اقتباسات في صور", "Quotes as pictures"), tr("شاركها أو احفظها في ملف", "Share them or save them to a file"))
    Feature(Icons.Rounded.Lock, tr("لك وحدك", "Yours alone"), tr("بلا حساب، وكتبك تبقى على هاتفك", "No account. Your books stay on your phone"))
}

@Composable
private fun Features(title: String, list: @Composable () -> Unit) = Page(0.3f, header = { PanelTitle(title, null) }) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(bottom = 12.dp)) { list() }
}

@Composable
private fun Feature(icon: ImageVector, title: String, sub: String) {
    Row(Modifier.fillMaxWidth().soft(Tone.CARD, RoundedCornerShape(24.dp)).padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).soft(Tone.LIGHT, CircleShape, 3.dp), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Bam.Coral, modifier = Modifier.size(23.dp)) }
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Bam.Ink)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Bam.Muted, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun NamePage(name: String, typing: Boolean, onName: (String) -> Unit, onDone: () -> Unit) {
    Page(if (typing) 0.38f else 0.5f, header = {
        Column(Modifier.padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(LocalStrings.current.greeting(currentHour()), color = OnGreen, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            if (name.isNotBlank()) Text(
                name.trim(), color = Color(0xFFF2876A), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }) {
        SheetTitle(tr("ما اسمك؟", "What is your name?"), tr("للترحيب بك فقط، ويبقى على هاتفك.", "Only used to greet you. It stays on your phone."))
        val style = MaterialTheme.typography.titleMedium.copy(color = if (Bam.style == AppStyle.SOFT) Bam.Ink else Tone.LIGHT.colors.fg)
        BasicTextField(
            name, onName, singleLine = true, textStyle = style, cursorBrush = SolidColor(Bam.Coral),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { onDone() }),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { field ->
                Box(
                    Modifier.fillMaxWidth().height(60.dp).soft(if (Bam.style == AppStyle.SOFT) Tone.SELECTED else Tone.LIGHT, RoundedCornerShape(24.dp)).padding(horizontal = 22.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (name.isEmpty()) Text(tr("اكتب اسمك", "Type your name"), color = Bam.Muted, style = style.copy(color = Bam.Muted, fontWeight = FontWeight.Normal))
                    field()
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemePage(container: AppContainer) {
    val style by container.settings.style.collectAsStateWithLifecycle()
    val mode by container.settings.themeMode.collectAsStateWithLifecycle()
    Page(0.28f, header = { PanelTitle(tr("اختر ما يناسبك", "Make it yours"), tr("يمكنك تغييره لاحقًا من الإعدادات.", "You can change this later in the settings.")) }) {
        Text(tr("الشكل", "Style"), style = MaterialTheme.typography.titleMedium, color = Bam.Ink, modifier = Modifier.padding(bottom = 12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            StyleCard(AppStyle.SOFT, tr("ناعم", "Soft"), style == AppStyle.SOFT, Modifier.weight(1f)) { container.settings.setStyle(AppStyle.SOFT) }
            StyleCard(AppStyle.MATTE, tr("مسطّح", "Matte"), style == AppStyle.MATTE, Modifier.weight(1f)) { container.settings.setStyle(AppStyle.MATTE) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 14.dp)) {
            StyleCard(AppStyle.AURORA, tr("فجر", "Aurora"), style == AppStyle.AURORA, Modifier.weight(1f)) { container.settings.setStyle(AppStyle.AURORA) }
            StyleCard(AppStyle.LOTUS, tr("لوتس", "Lotus"), style == AppStyle.LOTUS, Modifier.weight(1f)) { container.settings.setStyle(AppStyle.LOTUS) }
        }
        Text(tr("المظهر", "Appearance"), style = MaterialTheme.typography.titleMedium, color = Bam.Ink, modifier = Modifier.padding(top = 24.dp, bottom = 12.dp))
        FlowRow(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Chip(tr("تلقائي حسب الهاتف", "Follow system"), mode == "system") { container.settings.setThemeMode("system") }
            Chip(tr("فاتح", "Light"), mode == "light") { container.settings.setThemeMode("light") }
            Chip(tr("ليلي", "Dark"), mode == "dark") { container.settings.setThemeMode("dark") }
        }
    }
}
