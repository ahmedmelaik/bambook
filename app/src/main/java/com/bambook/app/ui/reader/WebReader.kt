package com.bambook.app.ui.reader

import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import android.view.ViewGroup
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bambook.app.BambookApp
import com.bambook.app.formats.ReflowBook
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.ui.graphics.vector.ImageVector
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.LitDial
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.ProgressLine
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.settings.rememberFontPicker
import com.bambook.app.ui.theme.Bam
import org.json.JSONObject
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/** JS engine injected in every chapter: theme CSS, pagination, taps, progress. */
private const val ENGINE = """
(function(){
if(window.BamR) return;
(function(){
  var m=document.querySelector('meta[name=viewport]');
  if(!m){m=document.createElement('meta');m.name='viewport';(document.head||document.documentElement).appendChild(m);}
  m.setAttribute('content','width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no');
})();
var R=window.BamR={paged:false,page:0,pages:1,rtl:false};
function W(){return document.documentElement.clientWidth||window.innerWidth;}
R.count=function(){return Math.max(1,Math.round(document.documentElement.scrollWidth/W()));};
R.goTo=function(k,smooth){
  R.pages=R.count();
  k=Math.max(0,Math.min(R.pages-1,k));R.page=k;
  window.scrollTo({left:(R.rtl?-1:1)*k*W(),top:0,behavior:smooth?'smooth':'auto'});
  BamApp.onPage(k,R.pages,R.rtl);
};
R.frac=function(){
  if(R.paged){return R.pages>1?R.page/(R.pages-1):0;}
  var h=document.documentElement.scrollHeight-window.innerHeight;return h>0?window.scrollY/h:0;
};
R.apply=function(css,paged,rtlHint,nextLabel){
  var keep=R.frac();
  var st=document.getElementById('bam-style');
  if(!st){st=document.createElement('style');st.id='bam-style';(document.head||document.documentElement).appendChild(st);}
  st.textContent=css;
  if(rtlHint&&!document.documentElement.getAttribute('dir')&&document.body&&!document.body.getAttribute('dir')){document.documentElement.dir='rtl';}
  R.rtl=getComputedStyle(document.body||document.documentElement).direction==='rtl';
  if(paged){document.documentElement.dir=R.rtl?'rtl':'ltr';}
  R.paged=paged;
  var nav=document.getElementById('bam-nav');
  if(nav)nav.remove();
  if(!paged&&nextLabel&&document.body){
    nav=document.createElement('div');nav.id='bam-nav';
    var b=document.createElement('button');b.textContent=nextLabel;b.onclick=function(e){e.stopPropagation();BamApp.next();};
    nav.appendChild(b);document.body.appendChild(nav);
  }
  return keep;
};
R.restore=function(frac,anchor){
  R.want=frac;
  var go=function(){
    R.want=null;
    if(anchor){var e=document.getElementById(anchor)||document.getElementsByName(anchor)[0];if(e){e.scrollIntoView();}}
    if(R.paged){
      R.pages=R.count();
      var k=anchor?Math.round(Math.abs(window.scrollX)/W()):Math.round(frac*(R.pages-1));
      R.goTo(k,false);
    }else{
      if(!anchor){var h=document.documentElement.scrollHeight-window.innerHeight;window.scrollTo(0,frac*h);}
      BamApp.onScroll(R.frac());
    }
  };
  var later=function(){requestAnimationFrame(function(){requestAnimationFrame(go);});};
  if(document.fonts&&document.fonts.ready){document.fonts.ready.then(later);}else{setTimeout(later,60);}
};
R.snippet=function(){
  var el=document.elementFromPoint(W()/2,Math.min(140,window.innerHeight/3));
  var t=el?(el.innerText||el.textContent||''):'';
  return t.replace(/\s+/g,' ').trim().slice(0,110);
};
var t=null;
window.addEventListener('scroll',function(){if(R.paged||t)return;t=setTimeout(function(){t=null;BamApp.onScroll(R.frac());},250);});
document.addEventListener('click',function(e){
  var a=e.target.closest?e.target.closest('a[href],button'):null;if(a)return;
  BamApp.tap(e.clientX/W());
});
window.addEventListener('resize',function(){if(R.paged){var f=(R.want!=null)?R.want:R.frac();R.restore(f,null);}});
})();
"""

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun WebReader(host: ReaderHost, reflow: ReflowBook) {
    val book = host.book
    val context = LocalContext.current
    val s = LocalStrings.current
    val container = (context.applicationContext as BambookApp).container
    val userFonts by container.settings.userFonts.collectAsStateWithLifecycle()
    val bookmarks by host.bookmarks.collectAsStateWithLifecycle(emptyList())
    val prefs = remember { ReaderPrefs(context) }
    val n = reflow.chapters.size
    val saved = book.position.split(':')

    var chapter by remember { mutableIntStateOf((saved.getOrNull(0)?.toIntOrNull() ?: 0).coerceIn(0, n - 1)) }
    var pendingFraction by remember { mutableFloatStateOf(saved.getOrNull(1)?.toFloatOrNull() ?: 0f) }
    var pendingAnchor by remember { mutableStateOf<String?>(null) }
    var fraction by remember { mutableFloatStateOf(0f) }
    var page by remember { mutableIntStateOf(0) }
    var pages by remember { mutableIntStateOf(1) }
    var pageRtl by remember { mutableStateOf(reflow.rtl) }
    var chrome by remember { mutableStateOf(false) }
    var navSheet by remember { mutableStateOf<Boolean?>(null) } // null = closed, true = open on bookmarks
    var showSettings by remember { mutableStateOf(false) }
    var viewport by remember { mutableStateOf(IntSize.Zero) } // WebView size in CSS px (dp)
    val density = LocalDensity.current.density

    var fontSize by remember { mutableIntStateOf(prefs.fontSize) }
    var themeId by remember { mutableStateOf(prefs.theme) }
    var lineHeight by remember { mutableFloatStateOf(prefs.lineHeight) }
    var fontId by remember { mutableStateOf(prefs.font) }
    var paged by remember { mutableStateOf(prefs.paged) }
    var justify by remember { mutableStateOf(prefs.justify) }
    val theme = READER_THEMES.firstOrNull { it.id == themeId } ?: READER_THEMES[0]
    val allFonts = ReaderFonts.builtIn + ReaderFonts.user(userFonts)
    val font = allFonts.firstOrNull { it.id == fontId } ?: allFonts[0]
    val pickFont = rememberFontPicker(container)

    fun css(): String = buildString {
        // Real viewport size in CSS px. "100vh" is unreliable inside an embedded WebView and collapsed pages to one line.
        val vh = if (viewport.height > 0) "${viewport.height}px" else "100vh"
        append(ReaderFonts.fontFaceCss(font))
        append("html{background:${theme.bgCss} !important;background-attachment:fixed !important}")
        append("body{background:transparent !important;color:${theme.fgHex} !important;font-size:$fontSize% !important;")
        append("line-height:$lineHeight !important;max-width:none !important;overflow-wrap:break-word;-webkit-tap-highlight-color:transparent}")
        append("p,div,span,li,td,th,h1,h2,h3,h4,h5,h6,blockquote,font,em,strong,section,article,i,b{color:inherit !important;background-color:transparent !important}")
        append("p{line-height:inherit !important}")
        if (justify) append("p{text-align:justify !important}")
        append("a{color:#F06A4A !important}")
        if (font.css.isNotEmpty()) append("body,p,div,span,li,td,blockquote,h1,h2,h3,h4,h5,h6{font-family:${font.css} !important}")
        if (paged) {
            append("html{height:$vh !important;min-height:0 !important;overflow:hidden !important;margin:0 !important;padding:0 !important}")
            append("body{box-sizing:border-box !important;width:auto !important;height:$vh !important;min-height:0 !important;max-height:none !important;margin:0 !important;padding:54px 22px 54px !important;")
            append("column-width:auto !important;column-count:1 !important;column-gap:44px !important;column-fill:auto !important;overflow:visible !important;float:none !important;position:static !important}")
            append("img,svg,video{max-width:100% !important;max-height:calc($vh - 120px) !important;object-fit:contain;break-inside:avoid}")
        } else {
            append("body{margin:0 !important;padding:76px 22px 130px !important}")
            append("img,svg,video,table{max-width:100% !important;height:auto !important}")
            append("#bam-nav{text-align:center;margin:48px 0 0}")
            append("#bam-nav button{background:#F06A4A;color:#fff;border:0;border-radius:999px;padding:12px 30px;font-size:16px}")
        }
    }

    fun applyJs(): String {
        val next = if (chapter < n - 1) s.t("الفصل التالي", "Next chapter") else ""
        return "BamR.apply(${JSONObject.quote(css())},$paged,${reflow.rtl},${JSONObject.quote(next)})"
    }

    fun overall(): Float = ((chapter + (if (paged) (if (pages > 1) page.toFloat() / (pages - 1) else 0f) else fraction)) / n).coerceIn(0f, 1f)

    // Callbacks from the long-lived WebView go through this holder so they always see fresh state.
    val bridge = remember {
        object {
            var onScroll: (Float) -> Unit = {}
            var onPage: (Int, Int, Boolean) -> Unit = { _, _, _ -> }
            var tap: (Float) -> Unit = {}
            var next: () -> Unit = {}
            var finished: (WebView) -> Unit = {}
            var link: (Uri) -> Boolean = { false }
            var swipe: (Float) -> Unit = {}
            var pinch: (Float, Boolean) -> Unit = { _, _ -> }
            var isPaged: () -> Boolean = { false }
        }
    }

    val webView = remember {
        WebView(context).apply {
            // Fixed size: with WRAP_CONTENT the WebView sizes its viewport from the content, which breaks paging.
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            settings.javaScriptEnabled = true
            settings.allowFileAccess = true
            // Books must never load anything from the internet (trackers in EPUB files).
            settings.blockNetworkLoads = true
            @Suppress("DEPRECATION")
            settings.allowFileAccessFromFileURLs = true
            settings.builtInZoomControls = false
            settings.setSupportZoom(false)
            // Lay pages out at the real screen width (a wide 980px viewport broke pagination and tap zones).
            settings.useWideViewPort = false
            settings.loadWithOverviewMode = false
            settings.textZoom = 100
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = WebView.OVER_SCROLL_NEVER
            addJavascriptInterface(object {
                @JavascriptInterface fun onScroll(f: Float) { post { bridge.onScroll(f) } }
                @JavascriptInterface fun onPage(k: Int, total: Int, rtl: Boolean) { post { bridge.onPage(k, total, rtl) } }
                @JavascriptInterface fun tap(x: Float) { post { bridge.tap(x) } }
                @JavascriptInterface fun next() { post { bridge.next() } }
            }, "BamApp")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) = bridge.finished(view)
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = bridge.link(request.url)
            }

            // Pinch = font size, horizontal swipe = turn page.
            var downX = 0f; var downY = 0f; var multi = false
            val scale = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                var acc = 1f
                override fun onScaleBegin(d: ScaleGestureDetector): Boolean { acc = 1f; bridge.pinch(1f, false); return true }
                override fun onScale(d: ScaleGestureDetector): Boolean { acc *= d.scaleFactor; bridge.pinch(acc, false); return true }
                override fun onScaleEnd(d: ScaleGestureDetector) { bridge.pinch(acc, true) }
            })
            val swipeMin = 48 * resources.displayMetrics.density
            setOnTouchListener { v, ev ->
                scale.onTouchEvent(ev)
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { downX = ev.x; downY = ev.y; multi = false }
                    MotionEvent.ACTION_POINTER_DOWN -> if (!multi) {
                        multi = true
                        val c = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                        (v as WebView).onTouchEvent(c); c.recycle()
                    }
                    MotionEvent.ACTION_UP -> if (!multi && bridge.isPaged()) {
                        val dx = ev.x - downX; val dy = ev.y - downY
                        if (abs(dx) > swipeMin && abs(dx) > abs(dy) * 1.2f) {
                            val c = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                            (v as WebView).onTouchEvent(c); c.recycle()
                            bridge.swipe(dx)
                            return@setOnTouchListener true
                        }
                    }
                }
                multi
            }
        }
    }
    DisposableEffect(Unit) { onDispose { webView.destroy() } }

    fun goChapter(idx: Int, frac: Float, anchor: String? = null) {
        pendingFraction = frac; pendingAnchor = anchor
        if (idx == chapter) webView.loadUrl(Uri.fromFile(reflow.chapters[idx].file).toString()) else chapter = idx
    }
    fun nextPage() {
        if (paged && page < pages - 1) webView.evaluateJavascript("BamR.goTo(${page + 1},true)", null)
        else if (chapter < n - 1) goChapter(chapter + 1, 0f)
    }
    fun prevPage() {
        if (paged && page > 0) webView.evaluateJavascript("BamR.goTo(${page - 1},true)", null)
        else if (chapter > 0) goChapter(chapter - 1, 1f)
    }

    var pinchBase by remember { mutableIntStateOf(fontSize) }
    bridge.isPaged = { paged }
    bridge.onScroll = { f -> fraction = f; host.save(overall(), "$chapter:$f") }
    bridge.onPage = { k, total, rtl ->
        page = k; pages = total; pageRtl = rtl
        val f = if (total > 1) k.toFloat() / (total - 1) else 0f
        host.save(overall(), "$chapter:$f")
    }
    bridge.tap = { x ->
        if (!paged || x !in 0f..1f || x in 0.3f..0.7f) chrome = !chrome
        else if (chrome) chrome = false
        else if ((x < 0.3f) == pageRtl) nextPage() else prevPage()
    }
    bridge.swipe = { dx -> if ((dx > 0) == pageRtl) nextPage() else prevPage() }
    bridge.next = { goChapter(chapter + 1, 0f) }
    bridge.pinch = { factor, end ->
        if (factor == 1f && !end) pinchBase = fontSize
        else {
            val target = ((pinchBase * factor / 5f).roundToInt() * 5).coerceIn(60, 300)
            if (target != fontSize) fontSize = target
        }
    }
    bridge.finished = { v ->
        v.evaluateJavascript(ENGINE, null)
        v.evaluateJavascript(applyJs(), null)
        v.evaluateJavascript("BamR.restore($pendingFraction,${pendingAnchor?.let { JSONObject.quote(it) } ?: "null"})", null)
        pendingAnchor = null
    }
    bridge.link = { uri ->
        when (uri.scheme) {
            "file" -> {
                val path = File(uri.path ?: "").canonicalPath
                val idx = reflow.chapters.indexOfFirst { it.file.canonicalPath == path }
                if (idx >= 0) goChapter(idx, 0f, uri.fragment)
                true
            }
            "http", "https", "mailto" -> { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }; true }
            else -> true
        }
    }

    LaunchedEffect(chapter) { webView.loadUrl(Uri.fromFile(reflow.chapters[chapter].file).toString()) }
    LaunchedEffect(fontSize, themeId, lineHeight, fontId, paged, justify, userFonts, viewport) {
        prefs.fontSize = fontSize; prefs.theme = themeId; prefs.lineHeight = lineHeight
        prefs.font = fontId; prefs.paged = paged; prefs.justify = justify
        webView.setBackgroundColor(theme.bg.toArgb())
        webView.evaluateJavascript("if(window.BamR){var k=${applyJs()};BamR.restore(k,null);}", null)
    }

    val tocIdx = reflow.toc.indexOfLast { it.chapterIndex <= chapter }.coerceAtLeast(0)
    val chTitle = reflow.toc.getOrNull(tocIdx)?.title?.ifBlank { null } ?: reflow.chapters[chapter].title.ifBlank { s.part(chapter + 1) }
    val position = "$chapter:${if (paged) (if (pages > 1) page.toFloat() / (pages - 1) else 0f) else fraction}"
    val marked = bookmarks.any { it.position.substringBefore(':') == chapter.toString() && abs(it.progress - overall()) < 0.002f }

    Box(Modifier.fillMaxSize().background(theme.bg)) {
        AndroidView(
            { webView },
            Modifier.fillMaxSize().onSizeChanged {
                val v = IntSize((it.width / density).roundToInt(), (it.height / density).roundToInt())
                if (v.width > 0 && v.height > 0 && v != viewport) viewport = v
            },
        )
        if (paged && !chrome) {
            Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp, start = 24.dp, end = 24.dp).fillMaxWidth()) {
                Text(chTitle, color = theme.fg.copy(alpha = 0.45f), style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.weight(1f))
                Text("${page + 1} / $pages  •  ${(overall() * 100).toInt()}%", color = theme.fg.copy(alpha = 0.45f), style = MaterialTheme.typography.labelSmall)
            }
        }
        if (marked) Icon(Icons.Rounded.Bookmark, null, tint = Bam.Coral, modifier = Modifier.align(Alignment.TopEnd).padding(top = 30.dp, end = 18.dp).size(26.dp))
        ReaderChrome(
            visible = chrome,
            title = book.title,
            heading = chTitle,
            subtitle = if (paged) s.t("صفحة ${page + 1} من $pages • فصل ${chapter + 1} من $n", "Page ${page + 1} of $pages • chapter ${chapter + 1} of $n")
            else s.t("فصل ${chapter + 1} من $n", "Chapter ${chapter + 1} of $n"),
            progress = overall(),
            onBack = host.onBack,
            actions = {
                ChromeIcon(if (marked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, s.t("علامة", "Bookmark"), if (marked) Bam.Coral else Tone.FLOAT.colors.fg) {
                    val ov = overall(); val pos = position
                    webView.evaluateJavascript("BamR.snippet()") { raw ->
                        val snip = runCatching { JSONObject("{\"v\":$raw}").getString("v") }.getOrDefault("")
                        host.addBookmark(pos, snip.ifBlank { chTitle }, ov)
                    }
                }
                ChromeIcon(Icons.Rounded.Share, s.t("مشاركة", "Share")) { host.share(context, s) }
            },
            detail = {
                ProgressLine(
                    if (paged) (page + 1f) / pages.coerceAtLeast(1) else fraction,
                    Modifier.fillMaxWidth().padding(top = 8.dp), track = Color.White.copy(alpha = 0.18f),
                )
            },
            tools = {
                RoundButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, s.t("الفصل السابق", "Previous chapter"), tone = Tone.NIGHT, enabled = chapter > 0) { goChapter(chapter - 1, 0f) }
                Chip(s.t("الفصول", "Chapters"), false, icon = Icons.AutoMirrored.Rounded.List, tone = Tone.NIGHT) { navSheet = false }
                Chip(s.t("الخط", "Text"), false, icon = Icons.Rounded.TextFields, tone = Tone.NIGHT) { showSettings = true }
                RoundButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, s.t("الفصل التالي", "Next chapter"), tone = Tone.NIGHT, enabled = chapter < n - 1) { goChapter(chapter + 1, 0f) }
            },
        )
    }

    navSheet?.let { onMarks ->
        NavSheet(
            toc = reflow.toc, currentToc = tocIdx, bookmarks = bookmarks, startOnBookmarks = onMarks,
            onToc = { t -> navSheet = null; chrome = false; goChapter(t.chapterIndex, 0f, t.anchor) },
            onBookmark = { b ->
                navSheet = null; chrome = false
                val p = b.position.split(':')
                goChapter(p.getOrNull(0)?.toIntOrNull()?.coerceIn(0, n - 1) ?: 0, p.getOrNull(1)?.toFloatOrNull() ?: 0f)
            },
            onDeleteBookmark = { host.deleteBookmark(it) },
            onDismiss = { navSheet = null },
        )
    }

    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }, containerColor = Bam.Paper) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(s.t("إعدادات القراءة", "Reading settings"), style = MaterialTheme.typography.headlineSmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    StepButton(Icons.Rounded.Remove, s.t("تصغير الخط", "Smaller text")) { fontSize = (fontSize - 10).coerceAtLeast(60) }
                    LitDial((fontSize - 60) / 240f, Modifier.padding(horizontal = 18.dp).size(160.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$fontSize", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Light)
                            Text(s.t("حجم الخط %", "Font size %"), color = Bam.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    StepButton(Icons.Rounded.Add, s.t("تكبير الخط", "Larger text")) { fontSize = (fontSize + 10).coerceAtMost(300) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(s.t("تقليب صفحات", "Page turn"), Icons.Rounded.AutoStories, Modifier.weight(1f), dark = paged) { paged = true }
                    PillButton(s.t("تمرير", "Scroll"), Icons.Rounded.SwapVert, Modifier.weight(1f), dark = !paged) { paged = false }
                }
                Text(s.t("نصيحة: كبّر الخط أو صغّره بإصبعين على الصفحة.", "Tip: pinch the page with two fingers to resize text."), color = Bam.Muted, style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.t("تباعد الأسطر", "Line spacing"), modifier = Modifier.weight(1f))
                    StepButton(Icons.Rounded.Remove, s.t("أقل", "Less")) { lineHeight = (Math.round((lineHeight - 0.1f) * 10) / 10f).coerceAtLeast(1f) }
                    Text("%.1f".format(lineHeight), modifier = Modifier.padding(horizontal = 12.dp))
                    StepButton(Icons.Rounded.Add, s.t("أكثر", "More")) { lineHeight = (Math.round((lineHeight + 0.1f) * 10) / 10f).coerceAtMost(2.6f) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.t("محاذاة النص للطرفين", "Justify text"), modifier = Modifier.weight(1f))
                    Switch(justify, { justify = it }, colors = SwitchDefaults.colors(checkedTrackColor = Bam.Coral))
                }
                Text(s.t("الخلفية", "Background"), style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(READER_THEMES) { t ->
                        val sel = t.id == themeId
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { themeId = t.id }) {
                            Box(
                                Modifier.size(52.dp).clip(CircleShape).background(t.bg)
                                    .border(if (sel) 3.dp else 1.dp, if (sel) Bam.Coral else Bam.Stroke, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { Text("Aa", color = t.fg, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal) }
                            Text(s.t(t.ar, t.en), style = MaterialTheme.typography.labelSmall, color = if (sel) Bam.Coral else Bam.Muted)
                        }
                    }
                }
                Text(s.t("الخط", "Font"), style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(allFonts) { f -> Chip(if (f.id == "book") s.t("خط الكتاب", "Book font") else f.label, f.id == fontId) { fontId = f.id } }
                    item {
                        Row(
                            Modifier.clip(RoundedCornerShape(50)).background(Bam.CoralSoft).clickable { pickFont() }.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = Bam.Coral, modifier = Modifier.size(16.dp))
                            Text(s.t(" استيراد خط", " Import font"), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Box(Modifier.size(1.dp))
            }
        }
    }
}

@Composable
private fun StepButton(icon: ImageVector, label: String, onClick: () -> Unit) = RoundButton(icon, label, size = 44.dp, onClick = onClick)
