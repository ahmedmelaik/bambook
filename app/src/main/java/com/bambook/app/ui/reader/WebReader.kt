package com.bambook.app.ui.reader

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.bambook.app.data.Book
import com.bambook.app.formats.ReflowBook
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.theme.Bam
import org.json.JSONObject
import java.io.File

data class ReaderTheme(val name: String, val bg: Color, val fg: Color, val bgHex: String, val fgHex: String)

val READER_THEMES = listOf(
    ReaderTheme("فاتح", Color(0xFFFBF8F3), Color(0xFF1C2621), "#FBF8F3", "#1C2621"),
    ReaderTheme("سيبيا", Color(0xFFF1E6D0), Color(0xFF4A3B2A), "#F1E6D0", "#4A3B2A"),
    ReaderTheme("أخضر", Color(0xFFDCE7DF), Color(0xFF17352A), "#DCE7DF", "#17352A"),
    ReaderTheme("ليلي", Color(0xFF141A17), Color(0xFFD9D4CA), "#141A17", "#D9D4CA"),
)

private val FONTS = listOf("الكتاب" to "", "Serif" to "serif", "Sans" to "sans-serif", "Naskh" to "'Noto Naskh Arabic', serif")

class ReaderPrefs(context: Context) {
    private val p = context.getSharedPreferences("reader", Context.MODE_PRIVATE)
    var fontSize: Int get() = p.getInt("font", 110); set(v) = p.edit().putInt("font", v).apply()
    var theme: Int get() = p.getInt("theme", 0); set(v) = p.edit().putInt("theme", v).apply()
    var lineHeight: Float get() = p.getFloat("lh", 1.7f); set(v) = p.edit().putFloat("lh", v).apply()
    var font: Int get() = p.getInt("ff", 0); set(v) = p.edit().putInt("ff", v).apply()
    var comicRtl: Boolean get() = p.getBoolean("comicRtl", false); set(v) = p.edit().putBoolean("comicRtl", v).apply()
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebReader(book: Book, reflow: ReflowBook, onBack: () -> Unit, save: (Float, String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { ReaderPrefs(context) }
    val n = reflow.chapters.size
    val saved = book.position.split(':')
    var chapter by remember { mutableIntStateOf((saved.getOrNull(0)?.toIntOrNull() ?: 0).coerceIn(0, n - 1)) }
    var pendingFraction by remember { mutableFloatStateOf(saved.getOrNull(1)?.toFloatOrNull() ?: 0f) }
    var pendingAnchor by remember { mutableStateOf<String?>(null) }
    var fraction by remember { mutableFloatStateOf(0f) }
    var chrome by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var fontSize by remember { mutableIntStateOf(prefs.fontSize) }
    var themeIdx by remember { mutableIntStateOf(prefs.theme) }
    var lineHeight by remember { mutableFloatStateOf(prefs.lineHeight) }
    var fontIdx by remember { mutableIntStateOf(prefs.font) }
    val theme = READER_THEMES[themeIdx.coerceIn(0, READER_THEMES.size - 1)]

    fun css(): String = buildString {
        append("html{background:${theme.bgHex} !important}")
        append("body{background:${theme.bgHex} !important;color:${theme.fgHex} !important;font-size:$fontSize% !important;")
        append("line-height:$lineHeight !important;margin:0 !important;padding:76px 22px 130px !important;max-width:none !important;overflow-wrap:break-word}")
        append("p,div,span,li,td,th,h1,h2,h3,h4,h5,h6,blockquote,font,em,strong,section,article{color:inherit !important;background-color:transparent !important}")
        append("p{line-height:inherit !important}")
        append("img,svg,video,table{max-width:100% !important;height:auto !important}")
        append("a{color:#F06A4A !important}")
        val ff = FONTS[fontIdx.coerceIn(0, FONTS.size - 1)].second
        if (ff.isNotEmpty()) append("body,p,div,span,li,td,blockquote{font-family:$ff !important}")
        append("#bam-nav{text-align:center;margin:48px 0 0}")
        append("#bam-nav button{background:#F06A4A;color:#fff;border:0;border-radius:999px;padding:12px 30px;font-size:16px;font-family:sans-serif}")
    }

    fun injectJs(isLast: Boolean): String {
        val q = JSONObject.quote(css())
        val next = JSONObject.quote(if (isLast) "" else "الفصل التالي ←")
        return """
            (function(){
              var st=document.getElementById('bam-style');
              if(!st){st=document.createElement('style');st.id='bam-style';(document.head||document.documentElement).appendChild(st);}
              st.textContent=$q;
              ${if (reflow.rtl) "if(!document.documentElement.getAttribute('dir')&&document.body&&!document.body.getAttribute('dir')){document.documentElement.dir='rtl';}" else ""}
              if(!window.__bam){window.__bam=1;
                var t=null;
                window.addEventListener('scroll',function(){if(t)return;t=setTimeout(function(){t=null;
                  var h=document.documentElement.scrollHeight-window.innerHeight;BamApp.onScroll(h>0?window.scrollY/h:1);},250);});
                document.addEventListener('click',function(e){var a=e.target.closest?e.target.closest('a,button'):null;if(a)return;BamApp.toggle();});
                var lbl=$next;
                if(lbl&&document.body){var d=document.createElement('div');d.id='bam-nav';var b=document.createElement('button');b.textContent=lbl;
                  b.onclick=function(){BamApp.next();};d.appendChild(b);document.body.appendChild(d);}
              }
            })();
        """.trimIndent()
    }

    // Keep the latest lambdas reachable from the long-lived WebView callbacks.
    val bridge = remember {
        object {
            var onScroll: (Float) -> Unit = {}
            var toggle: () -> Unit = {}
            var next: () -> Unit = {}
            var finished: (WebView) -> Unit = {}
            var link: (Uri) -> Boolean = { false }
        }
    }
    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.allowFileAccess = true
            @Suppress("DEPRECATION")
            settings.allowFileAccessFromFileURLs = true
            settings.builtInZoomControls = false
            settings.loadWithOverviewMode = false
            settings.useWideViewPort = false
            isVerticalScrollBarEnabled = false
            addJavascriptInterface(object {
                @JavascriptInterface fun onScroll(f: Float) { post { bridge.onScroll(f) } }
                @JavascriptInterface fun toggle() { post { bridge.toggle() } }
                @JavascriptInterface fun next() { post { bridge.next() } }
            }, "BamApp")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) = bridge.finished(view)
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = bridge.link(request.url)
            }
        }
    }
    DisposableEffect(Unit) { onDispose { webView.destroy() } }

    bridge.onScroll = { f ->
        fraction = f
        save(((chapter + f) / n).coerceIn(0f, 1f), "$chapter:$f")
    }
    bridge.toggle = { chrome = !chrome }
    bridge.next = { if (chapter < n - 1) { chapter++; pendingFraction = 0f } }
    bridge.finished = { v ->
        v.evaluateJavascript(injectJs(chapter == n - 1), null)
        val a = pendingAnchor
        val f = pendingFraction
        val js = if (a != null) "setTimeout(function(){var e=document.getElementById(${JSONObject.quote(a)})||document.getElementsByName(${JSONObject.quote(a)})[0];if(e)e.scrollIntoView();},60);"
        else "setTimeout(function(){window.scrollTo(0,$f*(document.documentElement.scrollHeight-window.innerHeight));},60);"
        v.evaluateJavascript(js, null)
        pendingAnchor = null
    }
    bridge.link = { uri ->
        if (uri.scheme == "file") {
            val path = File(uri.path ?: "").canonicalPath
            val idx = reflow.chapters.indexOfFirst { it.file.canonicalPath == path }
            if (idx >= 0) {
                pendingAnchor = uri.fragment
                pendingFraction = 0f
                if (idx == chapter) webView.loadUrl(Uri.fromFile(reflow.chapters[idx].file).toString()) else chapter = idx
            }
            true
        } else if (uri.scheme == "http" || uri.scheme == "https" || uri.scheme == "mailto") {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
            true
        } else true
    }

    LaunchedEffect(chapter) {
        webView.loadUrl(Uri.fromFile(reflow.chapters[chapter].file).toString())
    }
    LaunchedEffect(fontSize, themeIdx, lineHeight, fontIdx) {
        prefs.fontSize = fontSize; prefs.theme = themeIdx; prefs.lineHeight = lineHeight; prefs.font = fontIdx
        webView.setBackgroundColor(android.graphics.Color.parseColor(theme.bgHex))
        webView.evaluateJavascript(injectJs(chapter == n - 1), null)
    }

    Box(Modifier.fillMaxSize().background(theme.bg)) {
        AndroidView({ webView }, Modifier.fillMaxSize())
        val chTitle = reflow.chapters[chapter].title
        ReaderChrome(
            visible = chrome,
            title = book.title,
            subtitle = "$chTitle • ${((chapter + fraction) / n * 100).toInt()}%",
            onBack = onBack,
            actions = {
                IconButton({ showToc = true }) { Icon(Icons.AutoMirrored.Rounded.List, "المحتويات") }
                IconButton({ showSettings = true }) { Icon(Icons.Rounded.TextFields, "الخط") }
            },
            bottom = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ if (chapter > 0) { chapter--; pendingFraction = 0f } }, enabled = chapter > 0) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "السابق", tint = Bam.Cream)
                    }
                    Text("${chapter + 1} / $n", color = Bam.Cream, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    IconButton({ if (chapter < n - 1) { chapter++; pendingFraction = 0f } }, enabled = chapter < n - 1) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "التالي", tint = Bam.Cream)
                    }
                }
            },
        )
    }

    if (showToc) {
        ModalBottomSheet(onDismissRequest = { showToc = false }, containerColor = Bam.Paper) {
            Text("المحتويات", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 20.dp))
            val currentTocIdx = reflow.toc.indexOfLast { it.chapterIndex <= chapter }.coerceAtLeast(0)
            val listState = rememberLazyListState((currentTocIdx - 3).coerceAtLeast(0))
            LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
                itemsIndexed(reflow.toc) { i, t ->
                    val selected = i == currentTocIdx
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            showToc = false
                            pendingAnchor = t.anchor; pendingFraction = 0f
                            if (t.chapterIndex == chapter) webView.loadUrl(Uri.fromFile(reflow.chapters[chapter].file).toString())
                            else chapter = t.chapterIndex
                        }.padding(start = (20 + t.depth * 16).dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (selected) Box(Modifier.size(8.dp).clip(CircleShape).background(Bam.Coral))
                        Text(
                            t.title, modifier = Modifier.padding(start = if (selected) 10.dp else 0.dp).weight(1f),
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }, containerColor = Bam.Paper) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("إعدادات القراءة", style = MaterialTheme.typography.headlineSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("حجم الخط", modifier = Modifier.weight(1f))
                    StepButton("A-") { fontSize = (fontSize - 10).coerceAtLeast(60) }
                    Text("$fontSize%", modifier = Modifier.padding(horizontal = 12.dp))
                    StepButton("A+") { fontSize = (fontSize + 10).coerceAtMost(250) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("تباعد الأسطر", modifier = Modifier.weight(1f))
                    StepButton("−") { lineHeight = (Math.round((lineHeight - 0.1f) * 10) / 10f).coerceAtLeast(1f) }
                    Text("%.1f".format(lineHeight), modifier = Modifier.padding(horizontal = 12.dp))
                    StepButton("+") { lineHeight = (Math.round((lineHeight + 0.1f) * 10) / 10f).coerceAtMost(2.6f) }
                }
                Text("الخلفية")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    READER_THEMES.forEachIndexed { i, t ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.size(46.dp).clip(CircleShape).background(t.bg)
                                    .then(if (i == themeIdx) Modifier.background(t.bg) else Modifier)
                                    .clickable { themeIdx = i },
                                contentAlignment = Alignment.Center,
                            ) { Text("Aa", color = t.fg, fontWeight = if (i == themeIdx) FontWeight.Bold else FontWeight.Normal) }
                            Text(t.name, style = MaterialTheme.typography.labelSmall, color = if (i == themeIdx) Bam.Coral else Bam.Muted)
                        }
                    }
                }
                Text("الخط")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FONTS.forEachIndexed { i, (label, _) -> Chip(label, i == fontIdx) { fontIdx = i } }
                }
            }
        }
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Bam.CreamDeep).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontWeight = FontWeight.SemiBold) }
}
