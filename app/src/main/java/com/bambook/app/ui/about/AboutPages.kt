package com.bambook.app.ui.about

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.bambook.app.Edition
import com.bambook.app.Publish
import com.bambook.app.speech.Voice
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.i18n.Strings
import com.bambook.app.ui.library.EditScaffold
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

enum class AboutPage { NEWS, PRIVACY, TERMS, LICENCES, CREDITS }

@Composable
fun AboutPageScreen(page: AboutPage, onBack: () -> Unit) {
    val s = LocalStrings.current
    var licence by remember { mutableStateOf<Licence?>(null) }
    licence?.let { l -> androidx.activity.compose.BackHandler { licence = null }; LicenceText(l) { licence = null }; return }
    val title = when (page) {
        AboutPage.NEWS -> s.t("الجديد", "What's new")
        AboutPage.PRIVACY -> s.t("سياسة الخصوصية", "Privacy policy")
        AboutPage.TERMS -> s.t("شروط الاستخدام", "Terms of use")
        AboutPage.LICENCES -> s.t("تراخيص البرمجيات", "Open-source licences")
        AboutPage.CREDITS -> s.t("المصادر والشكر", "Sources and credits")
    }
    EditScaffold(title, onBack) {
        when (page) {
            AboutPage.NEWS -> news(s).forEach { (t, b) -> Note(t, b) }
            AboutPage.PRIVACY, AboutPage.TERMS -> {
                (if (page == AboutPage.PRIVACY) privacy(s) else terms(s)).forEach { (t, b) -> Note(t, b) }
                val day = remember(s) { LocalDate.of(Publish.POLICY_YEAR, Publish.POLICY_MONTH, Publish.POLICY_DAY).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(s.locale)) }
                Text(s.t("آخر تحديث: $day", "Last updated: $day"), color = Bam.Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                if (page == AboutPage.PRIVACY && Publish.POLICY_PAGE.isNotEmpty()) Note(s.t("اقرأها على الويب", "Read it on the web"), Publish.POLICY_PAGE, Publish.POLICY_PAGE)
            }
            AboutPage.LICENCES -> {
                Text(
                    s.t("يعتمد Pickbook على برمجيات وخطوط مفتوحة المصدر. اضغط على أي منها لقراءة ترخيصه.", "Pickbook is built with open-source software and fonts. Tap one to read its licence."),
                    color = Bam.Muted, style = MaterialTheme.typography.bodyMedium,
                )
                licences().forEach { l -> Note(l.name, l.kind) { licence = l } }
            }
            AboutPage.CREDITS -> credits(s).forEach { (t, b, link) -> Note(t, b, link) }
        }
    }
}

/** The newest things first. Kept short: one line for each. */
private fun news(s: Strings): List<Pair<String, String>> = listOf(
    s.t("اقتباسك على صورتك", "Your quote on your photo") to s.t("اختر صورة من هاتفك خلفية للاقتباس، ولون النص، ومربعًا خلفه ليظهر بوضوح.", "Put a quote on a picture from your phone, choose the colour of the words, and a box behind them."),
    s.t("روابط تفتح", "Links that open") to s.t("المس رابطًا في أي كتاب، حتى في ملفات PDF، فيفتح.", "Touch a link in any book, PDF files too, and it opens."),
    s.t("افتح ملفًا دون إضافته", "Open a file without adding it") to s.t("الملف الذي تفتحه من تطبيق آخر لا يدخل مكتبتك إلا حين تختار ذلك.", "A file you open from another app joins your library only when you say so."),
    s.t("رئيسية جديدة", "A new Home") to s.t("كتبك في منتصف الشاشة، وصفحة خاصة بك تجمع اقتباساتك وكلماتك وأهدافك.", "Your books in the middle, and a page of your own for quotes, words and goals."),
    s.t("وضع الورق", "Paper mode") to s.t("زر واحد يحوّل التطبيق كله إلى درجات الرمادي، كأن حبرًا انتشر على الصفحة.", "One button turns the whole app grey, like ink running over the page."),
    s.t("نهار وليل لكل شكل", "Day and night for every look") to s.t("لكل شكل للتطبيق ولكل صفحة قراءة نسخة نهارية وأخرى ليلية.", "Every app style and every reading page has a light and a dark version."),
    s.t("١٢ لغة", "12 languages") to s.t("اختر لغة التطبيق من الإعدادات.", "Choose the app's language in the settings."),
    s.t("الهوامش في مكانها", "Notes in place") to s.t("المس رقم الهامش ليفتح نصه فوق الصفحة.", "Touch a footnote's number and its words open over the page."),
    s.t("رفوف خاصة بك", "Your own shelves") to s.t("رتب كتبك على رفوف تسميها كما تحب.", "Arrange your books on shelves you name yourself."),
    s.t("تذكير بالقراءة", "Reading reminder") to s.t("إشعار يومي في الوقت الذي تختاره.", "One notification a day, at the time you choose."),
    s.t("في السيارة", "In the car") to s.t("كتبك الصوتية في Android Auto.", "Your audiobooks in Android Auto."),
    s.t("اقتباساتك في ملف", "Your quotes in a file") to s.t("احفظ التظليل والملاحظات في ملف نصي أو Markdown.", "Save highlights and notes as a text or Markdown file."),
    s.t("البحث في ملفات PDF", "Search in PDF files") to s.t("البحث والقراءة بصوت مسموع في ملفات PDF على كل الهواتف.", "Search and read-aloud in PDF files, on every phone."),
)

/**
 * The privacy policy. It must say what the app really does: when something new goes online, it is written here, in
 * docs/privacy-policy.html, and in the Data safety form on Google Play.
 */
private fun privacy(s: Strings): List<Pair<String, String>> = listOfNotNull(
    s.t("باختصار", "The short version") to s.t(
        "تبقى كتبك وملاحظاتك وسجل قراءتك على هاتفك. لا يحتاج Pickbook إلى حساب، ولا يعرض إعلانات، ولا يصل إلينا شيء من بياناتك.",
        "Your books, notes and reading history stay on your phone. Pickbook needs no account, shows no ads, and none of your data reaches us.",
    ),
    s.t("متى يتصل Pickbook بالإنترنت", "When Pickbook goes online") to s.t(
        "عندما تطلب ذلك فقط. وكل موقع يتصل به يرى عنوان الإنترنت الخاص بك، كما في أي زيارة لموقع.",
        "Only when you ask for something that needs it. Every site it reaches sees your internet address, as with any visit to a site.",
    ),
    s.t("الأغلفة وبيانات الكتب", "Covers and book details") to s.t(
        "عند البحث عنها يُرسل عنوان الكتاب واسم مؤلفه إلى Google Books وOpen Library وApple. ويمكنك أيضًا فتح صور Google داخل التطبيق.",
        "When you search for them, the book's title and author are sent to Google Books, Open Library and Apple. You can also open Google Images inside the app.",
    ),
    s.t("الكتب المجانية", "Free books") to s.t(
        "تصل كلمات البحث والكتب التي تنزّلها إلى موقع القائمة التي فتحتها. وتُحفظ كلمة مرور القائمة التي تضيفها على هاتفك، ولا تُرسل إلا إليها.",
        "The catalog you open receives your search words and the books you download. The password of a catalog you add is kept on your phone and sent only to that catalog.",
    ),
    s.t("معاني الكلمات", "Word meanings") to s.t(
        "تُرسل الكلمة التي تختارها إلى ويكاموس. وإذا فتحت موقعًا آخر، مثل المعاني أو ترجمة Google، يصل إليه النص الذي حددته.",
        "The word you select is sent to Wiktionary. If you open another site, such as Almaany or Google Translate, it receives the text you selected.",
    ),
    s.t("الترجمة", "Translation") to s.t(
        "تتم الترجمة على هاتفك بأداة ML Kit من Google، ولا يُرسل النص. وقد تجمع Google من هذه الأداة نوع الهاتف وإصدار التطبيق واللغات المختارة ومعرّفًا وبيانات أداء، لتشخيص الأعطال وتحليل الاستخدام.",
        "Texts are translated on your phone by Google's ML Kit and are not sent anywhere. From this tool Google may collect the phone's model, the app's version, the languages chosen, an identifier and performance data, for diagnostics and usage analytics.",
    ),
    if (!Edition.PERSONAL) null else s.t("أصوات Pickbook", "Pickbook's voices") to s.t(
        "تُنزّل الأصوات من GitHub عندما تطلبها، ثم تعمل على هاتفك.", "Voices are downloaded from GitHub when you ask for them, and then run on your phone.",
    ),
    s.t("القراءة بصوت الهاتف", "Reading aloud with the phone's voice") to s.t(
        "يتولاها محرك الصوت المثبت على هاتفك، ولصانعه سياسة خصوصية خاصة به.", "This is done by the voice engine installed on your phone, which has its maker's own privacy policy.",
    ),
    s.t("الأذونات", "Permissions") to s.t(
        "الإشعارات للتشغيل والتذكير، والمجلدات التي تختارها أنت فقط، والإنترنت لما سبق ذكره، والعمل بعد إعادة تشغيل الهاتف لضبط التذكير. أما قفل البصمة فيتولاه هاتفك، ولا يرى Pickbook بصمتك أبدًا.",
        "Notifications for playback and reminders, only the folders you choose, the internet for what is written above, and starting after a restart to set the reminder. The fingerprint lock is your phone's own; Pickbook never sees your fingerprint.",
    ),
    s.t("النسخ الاحتياطية", "Backups") to s.t(
        "ملف النسخة الاحتياطية يُحفظ حيث تختار، ولا يصل إلينا. وإذا كان النسخ الاحتياطي في هاتفك مفعّلًا، فقد يحفظ Android بيانات التطبيق في حسابك على Google.",
        "The backup file is saved where you choose and never reaches us. If your phone's own backup is on, Android may keep the app's data in your Google account.",
    ),
    s.t("حذف بياناتك", "Deleting your data") to s.t(
        "احذف كتابًا من المكتبة، أو امسح بيانات التطبيق، أو أزل التطبيق، فتُحذف بياناته من هاتفك. ولا توجد لدينا نسخة منها لتطلب حذفها.",
        "Remove a book from the library, clear the app's data, or uninstall it, and the data is gone from your phone. We hold no copy that you would need to ask us to delete.",
    ),
    s.t("الأطفال", "Children") to s.t(
        "Pickbook تطبيق عام وليس موجّهًا إلى الأطفال، ولا نجمع عن علم أي بيانات منهم.", "Pickbook is a general app, not directed to children, and we do not knowingly collect any data from them.",
    ),
    s.t("التغييرات والتواصل", "Changes and contact") to s.t(
        "إذا تغيرت هذه السياسة فسننشر نصها الجديد هنا مع تاريخه. لأي سؤال اكتب إلى ${Publish.OWNER} على ${Publish.EMAIL}.",
        "If this policy changes, its new text appears here with its date. For any question, write to ${Publish.OWNER} at ${Publish.EMAIL}.",
    ),
)

private fun terms(s: Strings): List<Pair<String, String>> = listOf(
    s.t("استخدام Pickbook", "Using Pickbook") to s.t(
        "يمكنك استخدام Pickbook لقراءة كتبك والاستماع إليها. وباستخدامه فإنك توافق على هذه الشروط.", "You may use Pickbook to read and listen to your books. By using it you agree to these terms.",
    ),
    s.t("كتبك", "Your books") to s.t(
        "أضف الكتب التي يحق لك استخدامها فقط. لا يفتح Pickbook الكتب المحمية من النسخ، ولا يساعد على فك حمايتها.",
        "Add only books you have the right to use. Pickbook does not open copy-protected books or help remove their protection.",
    ),
    s.t("الكتب المجانية والمواقع الأخرى", "Free books and other sites") to s.t(
        "تأتي الكتب المجانية والأغلفة والمعاني من مواقع لا نديرها. وتختلف حقوق النشر من بلد إلى آخر، فتحقق من قانون بلدك قبل التنزيل.",
        "Free books, covers and meanings come from sites we do not run. Copyright differs from country to country, so check the law where you live before you download.",
    ),
    s.t("مشاركة الاقتباسات", "Sharing quotes") to s.t(
        "أنت المسؤول عما تشاركه من الكتب. احترم حقوق مؤلفيها.", "You are responsible for what you share from books. Respect the rights of their authors.",
    ),
    s.t("بلا ضمان", "No warranty") to s.t(
        "يُقدَّم التطبيق كما هو. نبذل جهدنا ليعمل جيدًا، ولا نضمن خلوّه من الأخطاء ولا دقة الترجمة والمعاني. واحتفظ بنسخة من ملفاتك المهمة. ولا يحد هذا من الحقوق التي يمنحك إياها قانون بلدك.",
        "The app is provided as it is. We do our best to make it work well, but we do not promise that it is free of errors or that translations and meanings are right. Keep a copy of files that matter to you. This does not limit rights the law of your country gives you.",
    ),
    s.t("التغييرات والتواصل", "Changes and contact") to s.t(
        "قد تتغير هذه الشروط مع التطبيق، ويظهر نصها الجديد هنا مع تاريخه. لأي سؤال اكتب إلى ${Publish.EMAIL}.",
        "These terms may change with the app; the new text appears here with its date. For any question, write to ${Publish.EMAIL}.",
    ),
)

private fun credits(s: Strings): List<Triple<String, String, String>> = listOfNotNull(
    Triple("Open Library, Google Books, Apple Books", s.t("الأغلفة وبيانات الكتب", "Covers and book details"), "https://openlibrary.org"),
    Triple("Wiktionary", s.t("معاني الكلمات، برخصة CC BY-SA", "Word meanings, under CC BY-SA"), "https://en.wiktionary.org"),
    Triple("Wikisource", s.t("نصوص عربية حرة", "Free Arabic texts"), "https://ar.wikisource.org"),
    Triple("Standard Ebooks", s.t("كلاسيكيات محررة بعناية", "Classics, carefully made"), "https://standardebooks.org"),
    Triple("Unglue.it", s.t("كتب برخص مفتوحة", "Books under open licences"), "https://unglue.it"),
    if (Edition.PERSONAL) Triple("Project Gutenberg", s.t("أكثر من ٧٠ ألف كتاب كلاسيكي", "Over 70,000 classics"), "https://www.gutenberg.org") else null,
    Voice.entries.mapNotNull { it.credit.ifEmpty { null } }.let { v -> if (v.isEmpty()) null else Triple(s.t("أصوات Pickbook", "Pickbook's voices"), v.joinToString("\n"), "https://github.com/k2-fsa/sherpa-onnx") },
    Triple(s.t("الترجمة", "Translation"), "Google ML Kit", "https://developers.google.com/ml-kit"),
    Triple(
        s.t("أسماء وعلامات", "Names and marks"),
        s.t("الأسماء والعلامات المذكورة ملك لأصحابها، ولا تربطهم صلة بـ Pickbook.", "The names and marks mentioned belong to their owners, who are not connected with Pickbook."), "",
    ),
)

/** [file] is the licence's text in assets/licences. */
class Licence(val name: String, val kind: String, val file: String)

private fun licences(): List<Licence> = listOfNotNull(
    Licence("AndroidX, Jetpack Compose, Room, Media3", "Apache License 2.0 • The Android Open Source Project", "apache-2.0.txt"),
    Licence("Kotlin, kotlinx.coroutines", "Apache License 2.0 • JetBrains", "apache-2.0.txt"),
    Licence("Material Icons", "Apache License 2.0 • Google", "apache-2.0.txt"),
    Licence("Coil", "Apache License 2.0 • Coil Contributors", "apache-2.0.txt"),
    Licence("PdfBox-Android", "Apache License 2.0 • Tom Roush, The Apache Software Foundation", "apache-2.0.txt"),
    Licence("Bouncy Castle", "MIT License • The Legion of the Bouncy Castle Inc.", "bouncycastle.txt"),
    Licence("Apache Commons Compress", "Apache License 2.0 • The Apache Software Foundation", "apache-2.0.txt"),
    Licence("XZ for Java", "BSD Zero Clause License • The XZ for Java authors", "0bsd.txt"),
    Licence("junrar", "UnRar License • Edmund Wagner, Alexander Roshal", "unrar.txt"),
    Licence("Google ML Kit", "ML Kit Terms of Service • Google", "mlkit.txt"),
    Licence("Noto Kufi Arabic, Noto Naskh Arabic, Amiri, Scheherazade New, Lateef, Cairo, Tajawal, Lora, Literata", "SIL Open Font License 1.1", "ofl-1.1.txt"),
    Licence("Ubuntu", "Ubuntu Font Licence 1.0 • Canonical Ltd.", "ufl-1.0.txt"),
    if (!Edition.PERSONAL) null else Licence("sherpa-onnx", "Apache License 2.0 • Xiaomi Corporation, k2-fsa", "apache-2.0.txt"),
    if (!Edition.PERSONAL) null else Licence("ONNX Runtime", "MIT License • Microsoft Corporation", "onnxruntime.txt"),
    if (!Edition.PERSONAL) null else Licence("eSpeak NG", "GNU General Public License 3", "gpl-3.0.txt"),
    if (!Edition.PERSONAL) null else Licence("libtashkeel", "MIT License • Musharraf Omer", "libtashkeel.txt"),
)

@Composable
private fun LicenceText(l: Licence, onBack: () -> Unit) {
    val context = LocalContext.current
    var parts by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(l) {
        parts = withContext(Dispatchers.IO) { runCatching { context.assets.open("licences/${l.file}").bufferedReader().use { it.readText() } }.getOrDefault(l.kind) }.split(Regex("\\n\\s*\\n"))
    }
    EditScaffold(l.name, onBack) {
        Text(l.kind, color = Bam.Muted, style = MaterialTheme.typography.bodyMedium)
        // Paragraph by paragraph: one very long Text is slow to lay out.
        parts.forEach { p ->
            SelectionContainer { Text(p, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.SansSerif, textDirection = TextDirection.Ltr, textAlign = TextAlign.Left), modifier = Modifier.fillMaxWidth()) }
        }
    }
}
