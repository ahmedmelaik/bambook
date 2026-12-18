package com.bambook.app.ui.library

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.activity.compose.BackHandler
import coil.compose.AsyncImage
import com.bambook.app.data.CoverHit
import com.bambook.app.data.CoverSearch
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.EmptyState
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.theme.Bam
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONArray

private sealed interface Found {
    data object Loading : Found
    data object Offline : Found
    data class Hits(val list: List<CoverHit>) : Found
}

/**
 * Full-screen cover search: results from book sites, or Google Images inside the app for books those sites do not know
 * (many Arabic ones). [square] shows audiobook-shaped tiles. [onPick] gets a local picture.
 */
@Composable
fun CoverSearchScreen(title: String, author: String, square: Boolean, onDismiss: () -> Unit, startWeb: Boolean = false, onPick: (Uri) -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(listOf(title.trim(), author.trim()).filter { it.isNotEmpty() }.joinToString(" ")) }
    var query by remember { mutableStateOf(text) }
    var attempt by remember { mutableIntStateOf(0) }
    var web by remember { mutableStateOf(startWeb) }
    var found by remember { mutableStateOf<Found>(Found.Loading) }
    // What the user tapped: null picture while it downloads.
    var picking by remember { mutableStateOf(false) }
    var picture by remember { mutableStateOf<Uri?>(null) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(query, attempt) {
        if (query.isBlank()) { found = Found.Hits(emptyList()); return@LaunchedEffect }
        found = Found.Loading
        found = try { Found.Hits(CoverSearch.search(query, square, shorter = title.trim().takeIf { it.isNotEmpty() && it != query && query.startsWith(it) })) } catch (e: CancellationException) { throw e } catch (_: Exception) { Found.Offline }
    }
    fun submit() { focus.clearFocus(); query = text.trim(); attempt++ }
    fun take(load: suspend () -> Uri?) {
        if (picking) return
        picking = true; failed = false
        scope.launch { picture = load(); failed = picture == null; picking = false }
    }

    BackHandler { if (picture != null) picture = null else onDismiss() }
    run {
        Box(Modifier.fillMaxSize().background(Bam.Cream)) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, s.t("رجوع", "Back"), onClick = onDismiss)
                    Text(s.t("بحث عن غلاف", "Find a cover"), color = Bam.Ink, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(end = 42.dp))
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        text, { text = it }, singleLine = true, modifier = Modifier.weight(1f), shape = RoundedCornerShape(50),
                        placeholder = { Text(s.t("اسم الكتاب والمؤلف", "Book and author")) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { submit() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Bam.Paper, unfocusedContainerColor = Bam.Paper, focusedBorderColor = Bam.Coral, unfocusedBorderColor = Bam.Stroke,
                            focusedTextColor = Bam.Ink, unfocusedTextColor = Bam.Ink,
                        ),
                    )
                    RoundButton(Icons.Rounded.Search, s.t("بحث", "Search"), size = 50.dp) { submit() }
                }
                Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Chip(s.t("مواقع الكتب", "Book sites"), !web) { web = false }
                    Chip(s.t("صور Google", "Google Images"), web, icon = Icons.Rounded.ImageSearch) { web = true }
                }
                if (failed) {
                    Text(s.t("تعذّر تنزيل هذه الصورة، جرّب صورة أخرى", "Couldn't download this picture, try another"), color = Bam.Coral, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp))
                }
                if (web) {
                    Text(
                        s.t("اضغط مطولًا على الصورة التي تعجبك. لجودة أعلى، افتحها أولًا.", "Long-press the picture you like. Open it first for better quality."),
                        color = Bam.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 10.dp),
                    )
                    ImageWeb("https://www.google.com/search?udm=2&q=" + Uri.encode("$query " + s.t("غلاف كتاب", "book cover")), Modifier.weight(1f).fillMaxWidth()) { link -> take { CoverSearch.fetch(context, link) } }
                } else {
                    when (val f = found) {
                        Found.Loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Bam.Coral) }
                        Found.Offline -> Column(Modifier.weight(1f).fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            EmptyState(Icons.Rounded.WifiOff, s.t("لا يوجد اتصال", "No connection"), s.t("تحقق من اتصالك بالإنترنت وحاول مرة أخرى", "Check the internet and try again"))
                            PillButton(s.t("إعادة المحاولة", "Try again"), Icons.Rounded.Search, Modifier.padding(top = 14.dp)) { attempt++ }
                        }
                        is Found.Hits -> if (f.list.isEmpty()) {
                            Column(Modifier.weight(1f).fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                EmptyState(Icons.Rounded.ImageSearch, s.t("لم نجد غلافًا", "No cover found"), s.t("جرّب اسمًا أقصر، أو ابحث في صور Google", "Try a shorter name, or Google Images"))
                                PillButton(s.t("صور Google", "Google Images"), Icons.Rounded.ImageSearch, Modifier.padding(top = 14.dp)) { web = true }
                            }
                        } else {
                            LazyVerticalGrid(
                                GridCells.Adaptive(104.dp), Modifier.weight(1f), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                items(f.list, key = { it.full }) { hit ->
                                    Column(Modifier.clickable { take { CoverSearch.fetch(context, hit) } }) {
                                        AsyncImage(
                                            hit.thumb, hit.title, contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxWidth().aspectRatio(if (square) 1f else 0.68f).clip(RoundedCornerShape(16.dp)).background(Bam.CreamDeep),
                                        )
                                        Text(hit.title, color = Bam.Ink, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                                        if (hit.author.isNotBlank()) Text(hit.author, color = Bam.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (picking) LinearProgressIndicator(Modifier.align(Alignment.TopCenter).statusBarsPadding().fillMaxWidth(), color = Bam.Coral, trackColor = Bam.Stroke)
            picture?.let { pic ->
                Column(
                    Modifier.fillMaxSize().background(Bam.Cream).clickable(enabled = false) {}.statusBarsPadding().navigationBarsPadding().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterVertically),
                ) {
                    AsyncImage(pic, s.t("الغلاف", "Cover"), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth(if (square) 1f else 0.75f).heightIn(max = 480.dp).clip(RoundedCornerShape(24.dp)))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PillButton(s.t("صورة أخرى", "Another"), Icons.Rounded.Close, Modifier.weight(1f), dark = false) { picture = null }
                        PillButton(s.t("استخدام هذه", "Use this"), Icons.Rounded.Check, Modifier.weight(1f), dark = true) { onPick(pic); onDismiss() }
                    }
                }
            }
        }
    }
}

/** A small browser; long-pressing any picture hands its link to [onImage]. */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
private fun ImageWeb(url: String, modifier: Modifier, onImage: (String) -> Unit) {
    var loading by remember { mutableStateOf(true) }
    Box(modifier) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    webViewClient = object : WebViewClient() {
                        // Stay in the page: no jumping out to other apps.
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.url.scheme != "https" && request.url.scheme != "http"
                        override fun onPageStarted(view: WebView, u: String, icon: Bitmap?) { loading = true }
                        override fun onPageFinished(view: WebView, u: String) { loading = false }
                    }
                    var x = 0f
                    var y = 0f
                    setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_DOWN) { x = e.x; y = e.y }; false }
                    setOnLongClickListener {
                        val direct = hitTestResult.takeIf { it.type == WebView.HitTestResult.IMAGE_TYPE || it.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE }?.extra
                        // Pictures are often covered by a transparent link, so look through everything under the finger.
                        evaluateJavascript("$FIND_IMAGE(${x / width}, ${y / height})") { raw ->
                            val link = runCatching { JSONArray("[$raw]").optString(0) }.getOrNull()?.takeIf { it.startsWith("http") || it.startsWith("data:image") } ?: direct
                            if (link != null) onImage(link)
                        }
                        true
                    }
                }
            },
            update = { if (it.tag != url) { it.tag = url; it.loadUrl(url) } },
            onRelease = { it.destroy() },
            modifier = Modifier.fillMaxSize(),
        )
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Bam.Coral, trackColor = Bam.Stroke)
    }
}

private const val FIND_IMAGE = "(function(fx,fy){var v=window.visualViewport,x=(v?v.offsetLeft+fx*v.width:fx*innerWidth),y=(v?v.offsetTop+fy*v.height:fy*innerHeight);" +
    "var l=document.elementsFromPoint(x,y);for(var i=0;i<l.length;i++){if(l[i].tagName=='IMG'&&l[i].width>40)return l[i].currentSrc||l[i].src;}return '';})"
