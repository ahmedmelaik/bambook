package com.bambook.app.ui.settings

import android.provider.OpenableColumns
import android.widget.Toast
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.runtime.remember
import com.bambook.app.ui.reader.VoiceSheet
import com.bambook.app.widget.ContinueWidget
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bambook.app.AppContainer
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.GlassCard
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.i18n.AppLang
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.tr
import com.bambook.app.ui.library.BamField
import com.bambook.app.ui.library.EditScaffold
import com.bambook.app.data.AppSettings
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.PlayArrow
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.components.soft
import com.bambook.app.speech.Voice
import com.bambook.app.ui.theme.AppStyle
import com.bambook.app.ui.theme.Bam
import com.bambook.app.ui.theme.paletteFor
import com.bambook.app.ui.theme.KufiFamily
import com.bambook.app.ui.theme.UbuntuFamily

@Composable
fun SettingsScreen(container: AppContainer, onBack: () -> Unit) {
    val lang by container.settings.lang.collectAsStateWithLifecycle()
    val fonts by container.settings.userFonts.collectAsStateWithLifecycle()
    val s = LocalStrings.current
    val context = LocalContext.current
    val pickFont = rememberFontPicker(container)

    EditScaffold(tr("الإعدادات", "Settings"), onBack) {
        var name by rememberSaveable { mutableStateOf(container.settings.userName.value) }
        BamField(tr("اسمك (للترحيب بك في الرئيسية)", "Your name (for the greeting on the home screen)"), name) {
            name = it.take(AppSettings.MAX_NAME)
            container.settings.setUserName(name)
        }

        Text(tr("لغة التطبيق", "App language"), style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LangCard("العربية", "من اليمين إلى اليسار", lang == AppLang.AR, Modifier.weight(1f), isAr = true) { container.settings.setLang(AppLang.AR) }
            LangCard("English", "Left to right", lang == AppLang.EN, Modifier.weight(1f), isAr = false) { container.settings.setLang(AppLang.EN) }
        }

        Text(tr("المظهر", "Appearance"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
        val mode by container.settings.themeMode.collectAsStateWithLifecycle()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(s.t("تلقائي حسب الهاتف", "Follow system"), mode == "system") { container.settings.setThemeMode("system") }
            Chip(s.t("فاتح", "Light"), mode == "light") { container.settings.setThemeMode("light") }
            Chip(s.t("ليلي", "Dark"), mode == "dark") { container.settings.setThemeMode("dark") }
        }

        Text(tr("شكل التطبيق", "App style"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
        val style by container.settings.style.collectAsStateWithLifecycle()
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            StyleCard(AppStyle.SOFT, s.t("ناعم", "Soft"), style == AppStyle.SOFT, Modifier.weight(1f)) { container.settings.setStyle(AppStyle.SOFT) }
            StyleCard(AppStyle.MATTE, s.t("مسطّح", "Matte"), style == AppStyle.MATTE, Modifier.weight(1f)) { container.settings.setStyle(AppStyle.MATTE) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            StyleCard(AppStyle.AURORA, s.t("فجر", "Aurora"), style == AppStyle.AURORA, Modifier.weight(1f)) { container.settings.setStyle(AppStyle.AURORA) }
            StyleCard(AppStyle.LOTUS, s.t("لوتس", "Lotus"), style == AppStyle.LOTUS, Modifier.weight(1f)) { container.settings.setStyle(AppStyle.LOTUS) }
        }
        if (style.glass) Text(
            s.t("فجر ولوتس ليليّان دائمًا، فلا يغيّرهما اختيار الوضع الفاتح.", "Aurora and Lotus are always dark; the light setting does not change them."),
            color = Bam.Muted, style = MaterialTheme.typography.bodySmall,
        )

        Text(tr("خطوط القراءة الخاصة بك", "Your reading fonts"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
        Text(
            tr("استورد ملف خط (TTF أو OTF) وسيظهر في إعدادات القارئ.", "Import a font file (TTF or OTF) and it shows up in the reader settings."),
            color = Bam.Muted, style = MaterialTheme.typography.bodyMedium,
        )
        fonts.forEach { f ->
            GlassCard(Modifier.fillMaxWidth(), radius = 18.dp) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.FontDownload, null, tint = Bam.Coral)
                    Text(f.nameWithoutExtension, Modifier.weight(1f).padding(horizontal = 10.dp))
                    Box(Modifier.size(32.dp).clip(CircleShape).clickable { container.settings.deleteFont(f) }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, s.t("حذف", "Delete"), tint = Bam.Muted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        PillButton(tr("استيراد خط", "Import font"), Icons.Rounded.Add, dark = false) { pickFont() }

        com.bambook.app.remind.ReminderSection(container)

        BackupSection(container)

        com.bambook.app.ui.AppLockSection()

        Text(s.t("فتح الكتب", "Opening books"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
        val direct by container.settings.openDirect.collectAsStateWithLifecycle()
        com.bambook.app.ui.reader.Toggle(s.t("ابدأ القراءة مباشرة بدل صفحة الكتاب", "Go straight to reading instead of the book's page"), direct) {
            container.settings.setOpenDirect(it)
        }

        com.bambook.app.ui.reader.VolumeKeysSection()

        Text(tr("ويدجت الشاشة الرئيسية", "Home screen widget"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
        Text(tr("غلاف آخر كتاب وتقدّمك فيه، مع زر للمتابعة.", "The cover of your last book, your progress, and a button to go on."), color = Bam.Muted, style = MaterialTheme.typography.bodyMedium)
        PillButton(tr("إضافة إلى الشاشة الرئيسية", "Add to home screen"), Icons.Rounded.Widgets, dark = false) {
            val m = AppWidgetManager.getInstance(context)
            if (!(m.isRequestPinAppWidgetSupported && m.requestPinAppWidget(ComponentName(context, ContinueWidget::class.java), null, null))) Toast.makeText(
                context, s.t("اضغط مطولًا على الشاشة الرئيسية، ثم اختر الأدوات وPickbook", "Long-press your home screen, then choose Widgets and Pickbook"), Toast.LENGTH_LONG,
            ).show()
        }

        Text(tr("صوت «اقرأ لي»", "Voice of \"Read to me\""), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
        if (Voice.entries.isEmpty()) Text(tr("أساليب قراءة: سرد ومحادثة وشخصيات، وتصحيح نطق الكلمات.", "Reading styles: story, chat and characters, and how words are said."), color = Bam.Muted, style = MaterialTheme.typography.bodyMedium)
        else Text(tr("أصوات طبيعية تعمل بلا إنترنت بعد تنزيلها، وأساليب قراءة: سرد ومحادثة وشخصيات.", "Natural voices that work offline once downloaded, and reading styles: story, chat and characters."), color = Bam.Muted, style = MaterialTheme.typography.bodyMedium)
        var voices by remember { mutableStateOf(false) }
        PillButton(tr("اختيار الصوت", "Choose the voice"), Icons.Rounded.RecordVoiceOver, dark = false) { voices = true }
        if (voices) VoiceSheet { voices = false }

        Text(tr("السلاسل", "Series"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
        Text(
            tr(
                "تُقرأ بيانات السلسلة تلقائيًا من ملفات EPUB وFB2. ويمكنك جمع أي كتب في سلسلة: اضغط مطولًا على كتاب في المكتبة، وحدد بقية الكتب، ثم اختر \"إضافة إلى سلسلة\".",
                "Series info is read from EPUB and FB2 files. To group any books, long-press a book in the library, select the others and choose \"Add to series\".",
            ),
            color = Bam.Muted, style = MaterialTheme.typography.bodyMedium,
        )
        Text("Pickbook " + remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }, color = Bam.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 20.dp))
    }
}

/** Small live sample of one style. */
@Composable
internal fun StyleCard(style: AppStyle, title: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val dark = Bam.palette.dark || style.glass
    val shape = RoundedCornerShape(24.dp)
    Box(modifier.clip(shape)) {
    if (style.glass) com.bambook.app.ui.theme.Backdrop(style, Modifier.matchParentSize())
    Column(
        Modifier.then(if (style.glass) Modifier else Modifier.background(paletteFor(style, dark).cream))
            .border(if (selected) 2.dp else 1.dp, if (selected) Bam.Coral else Bam.Stroke, shape).clickable(onClick = onClick).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(34.dp).soft(Tone.LIGHT, CircleShape, 3.dp, style, dark))
            Box(Modifier.size(34.dp).soft(Tone.HOT, CircleShape, 3.dp, style, dark), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PlayArrow, null, tint = Tone.HOT.look(style, dark).fg, modifier = Modifier.size(18.dp))
            }
        }
        Box(Modifier.fillMaxWidth().height(26.dp).soft(if (style == AppStyle.SOFT || style.glass) Tone.LIGHT else Tone.DEEP, RoundedCornerShape(50), 3.dp, style, dark))
        Text(
            title, style = MaterialTheme.typography.titleSmall,
            color = if (selected) Bam.Coral else if (style.glass) paletteFor(style, true).ink else paletteFor(style, dark).ink,
        )
    }
    }
}

@Composable
private fun LangCard(title: String, sub: String, selected: Boolean, modifier: Modifier, isAr: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.clip(shape).background(if (selected) Bam.Forest else Bam.Paper)
            .border(1.dp, if (selected) Bam.Forest else Bam.Stroke, shape)
            .clickable(onClick = onClick).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title, color = if (selected) Bam.OnDark else Bam.Ink, fontWeight = FontWeight.Bold,
                fontFamily = if (isAr) KufiFamily else UbuntuFamily, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f),
            )
            if (selected) Icon(Icons.Rounded.Check, null, tint = Bam.Coral)
        }
        Text(sub, color = if (selected) Bam.OnDark.copy(alpha = 0.7f) else Bam.Muted, fontFamily = if (isAr) KufiFamily else UbuntuFamily, style = MaterialTheme.typography.bodySmall)
    }
}

/** Returns a function that opens the system picker and imports the chosen font. */
@Composable
fun rememberFontPicker(container: AppContainer): () -> Unit {
    val context = LocalContext.current
    val s = LocalStrings.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: "font.ttf"
            val ok = runCatching { container.settings.importFont(uri, name) }.getOrDefault(false)
            Toast.makeText(
                context,
                if (ok) s.t("تمت إضافة الخط", "Font added") else s.t("الملف ليس خطًا (TTF/OTF)", "Not a font file (TTF/OTF)"),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    return { launcher.launch(arrayOf("*/*")) }
}
