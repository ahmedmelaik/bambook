package com.bambook.app.ui.reader

import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import android.view.ViewGroup
import android.annotation.SuppressLint
import android.net.Uri
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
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
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.view.drawToBitmap
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bambook.app.BambookApp
import com.bambook.app.data.Highlight
import com.bambook.app.data.AudioSync
import com.bambook.app.formats.epub.Clip
import com.bambook.app.formats.epub.MediaOverlay
import androidx.compose.material.icons.rounded.RecordVoiceOver
import java.io.File
import com.bambook.app.data.SyncPoint
import com.bambook.app.data.Words
import com.bambook.app.formats.Sentence
import com.bambook.app.playback.PlayerConnection
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Subtitles
import kotlinx.coroutines.delay
import org.json.JSONArray
import com.bambook.app.formats.ChapterText
import com.bambook.app.formats.ReflowBook
import com.bambook.app.speech.Speech
import com.bambook.app.speech.SpeechBook
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.ui.graphics.vector.ImageVector
import com.bambook.app.ui.components.Chip
import com.bambook.app.ui.components.LitDial
import com.bambook.app.ui.components.PillButton
import com.bambook.app.ui.components.RoundButton
import com.bambook.app.ui.components.Tone
import com.bambook.app.ui.i18n.LocalStrings
import com.bambook.app.ui.settings.rememberFontPicker
import com.bambook.app.ui.theme.Bam
import android.widget.Toast
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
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
var R=window.BamR={paged:false,page:0,pages:1,rtl:false,marks:[]};
function W(){return document.documentElement.clientWidth||window.innerWidth;}
/* Browsers leave out the margin after the last column, so the last page could not be scrolled into place. An empty box makes room. */
R.count=function(){
  var x=window.scrollX,y=window.scrollY,e=document.getElementById('bam-end');if(e)e.remove();
  var n=Math.max(1,Math.round(document.documentElement.scrollWidth/W()));
  if(R.paged&&n>1&&document.body){
    e=document.createElement('div');e.id='bam-end';
    e.style.cssText='position:absolute !important;top:0;width:1px;height:1px;'+(R.rtl?'right':'left')+':'+(n*W()-1)+'px';
    document.documentElement.appendChild(e);
    if(window.scrollX!==x)window.scrollTo(x,y);
  }
  return n;
};
R.goTo=function(k,smooth){
  R.pages=R.count();
  k=Math.max(0,Math.min(R.pages-1,k));R.page=k;
  window.scrollTo({left:(R.rtl?-1:1)*k*W(),top:0,behavior:smooth?'smooth':'auto'});
  BamApp.onPage(k,R.pages,R.rtl);
};
R.fadeTo=function(k){var d=document.documentElement;d.style.transition='opacity .13s ease';d.style.opacity='0';setTimeout(function(){R.goTo(k,false);requestAnimationFrame(function(){d.style.opacity='1';});},130);};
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
  var end=document.getElementById('bam-end');if(end)end.remove();
  if(!paged&&nextLabel&&document.body){
    nav=document.createElement('div');nav.id='bam-nav';
    var b=document.createElement('button');b.textContent=nextLabel;b.onclick=function(e){e.stopPropagation();BamApp.next();};
    nav.appendChild(b);document.body.appendChild(nav);
  }
  return keep;
};
R.restore=function(frac,anchor){
  R.want=frac;R.wantAt=anchor;
  var go=function(){
    R.want=null;R.wantAt=null;
    if(anchor){var e=document.getElementById(anchor)||document.getElementsByName(anchor)[0];if(e){e.scrollIntoView();}}
    if(R.paged){
      R.pages=R.count();
      var k=anchor?Math.round(Math.abs(window.scrollX)/W()):Math.round(frac*(R.pages-1));
      R.goTo(k,false);
    }else{
      if(!anchor){var h=document.documentElement.scrollHeight-window.innerHeight;window.scrollTo(0,frac*h);}
      BamApp.onScroll(R.frac());
    }
    if(R.aim){R.aim();if(!R.aimed)R.aimed=setTimeout(function(){R.aim=null;R.aimed=null;},900);}
  };
  var later=function(){requestAnimationFrame(function(){requestAnimationFrame(go);});};
  if(document.fonts&&document.fonts.ready){document.fonts.ready.then(later);}else{setTimeout(later,60);}
};
R.snippet=function(){
  var el=document.elementFromPoint(W()/2,Math.min(140,window.innerHeight/3));
  var t=el?(el.innerText||el.textContent||''):'';
  return t.replace(/\s+/g,' ').trim().slice(0,110);
};
// ---- text positions: characters counted over all text nodes of the body
function walk(){
  return document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT,{acceptNode:function(x){
    var p=x.parentElement;
    return p&&p.closest('script,style,template,#bam-nav')?NodeFilter.FILTER_REJECT:NodeFilter.FILTER_ACCEPT;}});
}
function offset(c,o){
  var n=0,w=walk(),x,r=document.createRange();r.setStart(c,o);r.collapse(true);
  while((x=w.nextNode())){
    if(x===c)return n+o;
    if(r.comparePoint(x,0)>0)return n;
    n+=x.length;
  }
  return n;
}
R.range=function(s,e){
  var n=0,w=walk(),x,r=document.createRange(),open=false;
  while((x=w.nextNode())){
    if(!open&&n+x.length>s){r.setStart(x,s-n);open=true;}
    if(open&&n+x.length>=e){r.setEnd(x,e-n);return r;}
    n+=x.length;
  }
  return null;
};
R.text=function(){var t='',w=walk(),x;while((x=w.nextNode()))t+=x.data;return t;};
function unwrap(sel){
  var all=document.querySelectorAll(sel);
  for(var i=0;i<all.length;i++){var m=all[i],p=m.parentNode;while(m.firstChild)p.insertBefore(m.firstChild,m);p.removeChild(m);p.normalize();}
}
function wrap(s,e,cls,id){
  var n=0,w=walk(),x,parts=[];
  while((x=w.nextNode())){
    var a=Math.max(0,s-n),b=Math.min(x.length,e-n);
    if(b>a)parts.push([x,a,b]);
    n+=x.length;if(n>=e)break;
  }
  parts.forEach(function(q){
    // Line breaks between paragraphs are text too; marking them would disturb lists and tables.
    if(!q[0].data.slice(q[1],q[2]).trim())return;
    var y=q[0];if(q[2]<y.length)y.splitText(q[2]);if(q[1]>0)y=y.splitText(q[1]);
    var m=document.createElement('mark');m.className='bam '+cls;if(id)m.setAttribute('data-id',id);
    y.parentNode.insertBefore(m,y);m.appendChild(y);
  });
}
R.paint=function(list){
  unwrap('mark.bam-h');
  list.forEach(function(h){wrap(h.s,h.e,'bam-h bam-c'+h.c+(h.n?' bam-n':''),String(h.i));});
};
/* Brings characters s..e into view and marks them with cls ('' = no mark). */
R.show=function(s,e,cls){
  R.unshow();
  var r=R.range(s,e);if(!r)return;
  var b=r.getClientRects()[0]||r.getBoundingClientRect();
  if(R.paged){
    var x=b.left+b.width/2+window.scrollX,k=R.rtl?-Math.floor(x/W()):Math.floor(x/W());
    if(k!==R.page)R.goTo(k,false);
  }else{
    var h=window.innerHeight;
    if(cls!=='bam-s'||b.top<90||b.top>h*0.72)window.scrollTo(0,Math.max(0,b.top+window.scrollY-h*0.3));
  }
  if(cls)wrap(s,e,cls,null);
  if(cls==='bam-f')setTimeout(function(){unwrap('mark.bam-f');},5000);
};
/* The first narrated element on the screen. */
/* Of the table entries in this chapter (anchor ids, '' for its start), the last one already reached. */
R.tocAt=function(ids){
  var last=-1;
  for(var i=0;i<ids.length;i++){
    if(!ids[i]){last=i;continue;}
    var e=document.getElementById(ids[i])||document.getElementsByName(ids[i])[0];if(!e)continue;
    var b=e.getBoundingClientRect(),ok;
    if(R.paged){var x=R.rtl?b.right-1+window.scrollX:b.left+window.scrollX;var k=R.rtl?-Math.floor(x/W()):Math.floor(x/W());ok=k<=R.page;}
    else ok=b.top<window.innerHeight/3;
    if(ok)last=i;
  }
  return last;
};
/* Web and e-mail addresses written in the text without a link get one. The letters stay as they were, so places in the text do not move. WebLinks.kt has the same rule. */
R.linkify=function(){
  if(!document.body)return;
  var ADDRESS=/(?:https?:\/\/|www\.)[^\s<>"'\u00AB\u00BB\u201C\u201D]+|[A-Z0-9._%+-]+@[A-Z0-9-]+(?:\.[A-Z0-9-]+)*\.[A-Z]{2,}/gi,w=walk(),x,all=[];
  while((x=w.nextNode())){if(/www\.|:\/\/|@/i.test(x.data)&&!x.parentElement.closest('a[href],button,svg,math,textarea'))all.push(x);}
  all.forEach(function(x){
    var m,found=[];ADDRESS.lastIndex=0;
    while((m=ADDRESS.exec(x.data))){
      var a=m[0];
      while(/[.,;:!?\u060C\u061B\u061F\u2026]$/.test(a)||/\)$/.test(a)&&a.split(')').length>a.split('(').length||/\]$/.test(a)&&a.split(']').length>a.split('[').length)a=a.slice(0,-1);
      if(/^www\./i.test(a)?a.length>6:!/:\/\/$/.test(a))found.push([m.index,a]);
    }
    for(var i=found.length-1;i>=0;i--){
      var at=found[i][0],s=found[i][1],y=x;
      if(at+s.length<y.length)y.splitText(at+s.length);
      if(at>0)y=y.splitText(at);
      var l=document.createElement('a');l.className='bam-l';l.setAttribute('dir','ltr');
      l.href=/^www\./i.test(s)?'https://'+s:s.indexOf('://')>0?s:'mailto:'+s;
      y.parentNode.insertBefore(l,y);l.appendChild(y);
    }
  });
};
/* A link that points at a note: marked so by the book, or a short number or sign in the middle of the text. */
R.isNote=function(a){
  var h=a.getAttribute('href')||'';if(h.indexOf('#')<0||/^(https?|mailto):/i.test(h))return false;
  var ty=((a.getAttribute('epub:type')||'')+' '+(a.getAttribute('role')||'')).toLowerCase();
  if(/backlink|referrer/.test(ty))return false;
  if(/noteref/.test(ty))return true;
  var t=(a.textContent||'').replace(/\s+/g,'');
  if(!/^[\[({]?([0-9\u0660-\u0669\u06F0-\u06F9]{1,4}|[ivxlc]{1,6}|[a-z]|[*\u2020\u2021\u00A7\u00B6]{1,4})[\])}.]?$/i.test(t))return false;
  // A number that opens its own paragraph is the note pointing back, or a line of a contents list.
  var b=a.closest('p,li,dd,dt,td,aside,div,h1,h2,h3,h4,h5,h6');
  if(b){var r=document.createRange();r.setStart(b,0);r.setEndBefore(a);if(!r.toString().trim())return false;}
  return true;
};
/* The words of note [id], from another file of the book ([html]) or from this page ('' ). Empty when there are none. */
R.noteOf=function(html,id){
  var d=document;
  if(html){
    d=new DOMParser().parseFromString(html,'application/xhtml+xml');
    if(d.getElementsByTagName('parsererror').length)d=new DOMParser().parseFromString(html,'text/html');
  }
  var el=d.getElementById(id)||d.querySelector('[name="'+id.replace(/["\\]/g,'\\$&')+'"]');if(!el)return '';
  // A heading is a chapter, not a note.
  if(el.closest('h1,h2,h3,h4,h5,h6')||/^H[1-6]$/.test((el.firstElementChild||el).tagName.toUpperCase()))return '';
  var BLOCK='aside,li,dd,p,td,blockquote,div,section';
  var b=el.matches(BLOCK)?el:(el.closest(BLOCK)||el);
  function words(node){
    var c=node.cloneNode(true),i,all=c.querySelectorAll('script,style,#bam-nav');
    for(i=0;i<all.length;i++)all[i].remove();
    all=c.querySelectorAll('a[href]');
    for(i=0;i<all.length;i++)if(/^[\[({]?([0-9\u0660-\u0669\u06F0-\u06F9]{1,4}|[*\u2020\u2021]{1,3}|[\u21A9\u2191\u2190\u2934\u21B5^]+\uFE0E?)[\])}.]?$/.test((all[i].textContent||'').replace(/\s+/g,'')))all[i].remove();
    all=c.querySelectorAll('p,br,li,div,dd');
    for(i=0;i<all.length;i++)all[i].parentNode.insertBefore(c.ownerDocument.createTextNode('\n'),all[i].nextSibling);
    return (c.textContent||'').replace(/[ \t\r\f\u00A0]+/g,' ').replace(/ *\n[\s]*/g,'\n').trim();
  }
  var t=words(b);
  if(t.length>6000&&b===el)return '';
  if(t.length>3000&&b!==el){
    // Many notes in one block: from this one's place on.
    var r=d.createRange();r.setStartBefore(el);r.setEndAfter(b.lastChild);t=r.toString().replace(/\s+/g,' ').trim().slice(0,900);
  }
  // Only the number: the words are in the next paragraph.
  if(t.replace(/[\s\d\u0660-\u0669\[\]().:*-]/g,'').length<2&&b.nextElementSibling)t=words(b.nextElementSibling);
  return t.replace(/^[\[({]?[0-9\u0660-\u0669]{1,3}[\])}.]\s*/,'').replace(/^[\s.:)\]\u2013-]+/,'').slice(0,3000);
};
R.firstAlong=function(){
  if(!R.along)return '';
  for(var id in R.along){var el=document.getElementById(id);if(!el)continue;var b=el.getBoundingClientRect();
    if(b.bottom>0&&b.top<window.innerHeight&&b.right>0&&b.left<W())return id;}
  return '';
};
/* Marks the element that the book's narration is reading. */
R.markId=function(id){
  var el=document.getElementById(id);if(!el){R.unshow();return;}
  R.unshow();var r=document.createRange();r.selectNodeContents(el);
  var s=offset(r.startContainer,r.startOffset),e=offset(r.endContainer,r.endOffset);
  if(e>s)R.show(s,e,'bam-s');
};
R.unshow=function(){unwrap('mark.bam-f');unwrap('mark.bam-s');};
function fold(s){
  var o='',at=[];
  for(var i=0;i<s.length;i++){
    var c=s[i],k=s.charCodeAt(i);
    if((k>=0x64B&&k<=0x652)||k===0x640||k===0x670||k===0xAD||(k>=0x200C&&k<=0x200F))continue;
    if('أإآٱ'.indexOf(c)>=0)c='ا';else if(c==='ة')c='ه';else if(c==='ى')c='ي';
    else if(/\s/.test(c))c=' ';else c=c.toLowerCase()[0];
    if(c===' '&&o&&o[o.length-1]===' ')continue;
    at.push(i);o+=c;
  }
  return [o,at];
}
/* The nth place of the searched words, counted like ChapterText.find. */
R.find=function(q,nth){
  var f=fold(R.text()),w=fold(q.trim())[0],from=0,k=-1;
  for(var i=0;i<=nth;i++){k=f[0].indexOf(w,from);if(k<0)return;from=k+w.length;}
  R.show(f[1][k],f[1][k+w.length-1]+1,'bam-f');
};
/* A spoken sentence: trust the position when the words match, else look for them nearby. */
R.speak=function(s,e,words){
  var t=R.text();
  if(t.slice(s,e).replace(/\s+/g,' ')!==words){
    var k=t.indexOf(words.slice(0,40),Math.max(0,s-400));
    if(k<0){R.unshow();return;}
    e=k+(e-s);s=k;
  }
  R.show(s,Math.min(e,t.length),'bam-s');
};
/* First character on the screen, -1 when there is none. */
R.first=function(){
  var y=R.paged?62:86,x=R.rtl?W()-26:26;
  for(var i=0;i<14;i++){
    var r=document.caretRangeFromPoint(x,y+i*18);
    if(r&&r.startContainer.nodeType===3&&document.body.contains(r.startContainer))return offset(r.startContainer,r.startOffset);
  }
  return -1;
};
// ---- selection
var selTimer=null,selOn=false,selOff=0;
function tell(){
  var g=window.getSelection();
  if(!g||g.isCollapsed||!g.rangeCount||!String(g).trim()){
    if(selOn){selOn=false;selOff=Date.now();BamApp.select('',0,0,0);if(R.paged)R.goTo(R.page,false);}
    return;
  }
  var r=g.getRangeAt(0),a=offset(r.startContainer,r.startOffset),b=offset(r.endContainer,r.endOffset),q=r.getBoundingClientRect();
  if(b<=a)return;
  selOn=true;BamApp.select(String(g).trim(),a,b,(q.top+q.bottom)/2/window.innerHeight);
}
document.addEventListener('selectionchange',function(){clearTimeout(selTimer);selTimer=setTimeout(tell,200);});
R.clear=function(){var g=window.getSelection();if(g)g.removeAllRanges();};
var t=null;
/* Dragging a selection handle past the page edge makes the WebView scroll to between two pages: keep the page put. */
window.addEventListener('scroll',function(){
  if(!R.paged)return;var s=window.getSelection();if(!s||s.isCollapsed)return;
  var want=(R.rtl?-1:1)*R.page*W();if(Math.abs(window.scrollX-want)>1)window.scrollTo(want,0);
});
window.addEventListener('scroll',function(){if(R.paged||t)return;t=setTimeout(function(){t=null;BamApp.onScroll(R.frac());},250);});
document.addEventListener('click',function(e){
  var a=e.target.closest?e.target.closest('a[href],button'):null;
  if(a){
    if(!a.hasAttribute('href'))return;
    if(R.isNote(a)){e.preventDefault();BamApp.note(a.href);return;}
    // A place in this same file: the page engine turns there. The browser would stop between two pages.
    if(a.href.split('#')[0]===location.href.split('#')[0]){e.preventDefault();if(a.hash.length>1)BamApp.go(a.href);}
    return;
  }
  // A tap that only closes a selection must not turn the page.
  var g=window.getSelection();if((g&&!g.isCollapsed)||selOn||Date.now()-selOff<350)return;
  var h=e.target.closest?e.target.closest('mark.bam-h'):null;if(h){BamApp.mark(h.getAttribute('data-id'));return;}
  /* Read-aloud books: a touch on narrated text plays from there. */
  if(R.along){for(var x=e.target;x&&x!==document.body;x=x.parentNode){if(x.id&&R.along[x.id]){BamApp.along(x.id);return;}}}
  var c=document.caretRangeFromPoint(e.clientX,e.clientY);
  R.tapAt=(c&&c.startContainer.nodeType===3&&document.body.contains(c.startContainer))?offset(c.startContainer,c.startOffset):-1;
  BamApp.tap(e.clientX/W());
});
window.addEventListener('resize',function(){if(R.paged){var f=(R.want!=null)?R.want:R.frac();R.restore(f,R.wantAt||null);}});
R.linkify();
})();
"""

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun WebReader(host: ReaderHost, reflow: ReflowBook, dir: File? = null) {
    val book = host.book
    val context = LocalContext.current
    val s = LocalStrings.current
    val container = (context.applicationContext as BambookApp).container
    val userFonts by container.settings.userFonts.collectAsStateWithLifecycle()
    val bookmarks by host.bookmarks.collectAsStateWithLifecycle(emptyList())
    val prefs = remember { ReaderPrefs(context) }
    val n = reflow.chapters.size
    val saved = host.openAt?.let { listOf(it.chapter.toString(), "0") } ?: book.position.split(':')
    val highlights by host.highlights.collectAsStateWithLifecycle(emptyList())
    val speech by Speech.state.collectAsStateWithLifecycle()
    val speaking = speech.bookId == book.id
    /** The text follows the linked audiobook. */
    var following by remember { mutableStateOf(false) }
    /** The narration inside an EPUB 3 read-aloud book, while it is open. */
    var along by remember { mutableStateOf<ReadAlong?>(null) }
    var selected by remember { mutableStateOf<Selected?>(null) }
    var openMark by remember { mutableStateOf<Highlight?>(null) }
    var lastColor by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    /** Script that brings a place into view once the next page has been laid out. */
    val aim = remember { mutableStateOf(host.openAt?.let { "BamR.show(${it.start},${it.end},'')" }) }
    var loads by remember { mutableIntStateOf(0) }

    var chapter by remember { mutableIntStateOf((saved.getOrNull(0)?.toIntOrNull() ?: 0).coerceIn(0, n - 1)) }
    var pendingFraction by remember { mutableFloatStateOf(saved.getOrNull(1)?.toFloatOrNull() ?: 0f) }
    var pendingAnchor by remember { mutableStateOf<String?>(null) }
    var fraction by remember { mutableFloatStateOf(0f) }
    var page by remember { mutableIntStateOf(0) }
    var pages by remember { mutableIntStateOf(1) }
    val turnStyle by container.settings.turn.collectAsState()
    var flip by remember { mutableStateOf<Flip?>(null) }
    // How long a page takes this reader: a running average of real page turns, to say what is left of the chapter.
    var perPage by remember { mutableFloatStateOf(ReaderPrefs(context).secondsPerPage) }
    var turnedAt by remember { mutableLongStateOf(0L) }
    var pageRtl by remember { mutableStateOf(reflow.rtl) }
    var chrome by remember { mutableStateOf(false) }
    var navSheet by remember { mutableStateOf<Boolean?>(null) } // null = closed, true = open on bookmarks
    var showSettings by remember { mutableStateOf(false) }
    var viewport by remember { mutableStateOf(IntSize.Zero) } // WebView size in CSS px (dp)
    val density = LocalDensity.current.density
    // Height of the phone's status bar in CSS px (dp).
    val clock = WindowInsets.statusBars.asPaddingValues().calculateTopPadding().value.roundToInt()

    var fontSize by remember { mutableIntStateOf(prefs.fontSize) }
    var themeId by remember { mutableStateOf(prefs.theme) }
    var lineHeight by remember { mutableFloatStateOf(prefs.lineHeight) }
    var fontId by remember { mutableStateOf(prefs.font) }
    var paged by remember { mutableStateOf(prefs.paged) }
    var justify by remember { mutableStateOf(prefs.justify) }
    var pageMode by remember { mutableStateOf(prefs.pageMode) }
    val pageDark = pageMode.dark(Bam.palette.dark)
    val theme = (READER_THEMES.firstOrNull { it.id == themeId } ?: READER_THEMES[0]).look(pageDark)
    PageBars(pageDark)
    val allFonts = ReaderFonts.builtIn + ReaderFonts.user(userFonts)
    val font = allFonts.firstOrNull { it.id == fontId } ?: allFonts[0]
    val pickFont = rememberFontPicker(container)

    val spread = remember { ReaderPrefs(context).spread }
    // Two pages side by side on a wide screen.
    val two = paged && spread && viewport.width > viewport.height && viewport.width >= 600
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
        append("a[href]{color:#F06A4A !important}a.bam-l{text-decoration:underline;overflow-wrap:anywhere;unicode-bidi:isolate}")
        append("mark.bam{background:transparent;color:inherit !important;padding:0;margin:0;border-radius:4px}")
        MARK_COLORS.forEachIndexed { i, c ->
            val rgb = c.toArgb()
            append("mark.bam-c$i{background:rgba(${rgb shr 16 and 255},${rgb shr 8 and 255},${rgb and 255},${if (theme.dark) "0.38" else "0.5"}) !important}")
        }
        append("mark.bam-n{border-bottom:2px dotted #F06A4A}mark.bam-f{background:rgba(240,106,74,0.5) !important}mark.bam-s{background:rgba(240,106,74,0.22) !important}")
        if (font.css.isNotEmpty()) append("body,p,div,span,li,td,blockquote,h1,h2,h3,h4,h5,h6{font-family:${font.css} !important}")
        if (paged) {
            // Side padding P and gap 2P keep one turn exactly one screen wide.
            val side = if (two) 48 else 22
            append("html{height:$vh !important;min-height:0 !important;overflow:hidden !important;margin:0 !important;padding:0 !important}")
            append("body{box-sizing:border-box !important;width:auto !important;height:$vh !important;min-height:0 !important;max-height:none !important;margin:0 !important;padding:${maxOf(54, clock + 10)}px ${side}px ${if (speaking || along != null) 88 else if (following) 120 else 54}px !important;")
            append("column-width:auto !important;column-count:${if (two) 2 else 1} !important;column-gap:${side * 2}px !important;column-fill:auto !important;overflow:visible !important;float:none !important;position:static !important}")
            append("img,svg,video{max-width:100% !important;max-height:calc($vh - 120px) !important;object-fit:contain;break-inside:avoid}")
        } else {
            append("body{margin:0 !important;padding:${maxOf(76, clock + 32)}px 22px 130px !important}")
            // The text goes under a strip of the same paper, not behind the clock. Being fixed, the paper's pattern runs on without a seam.
            append("html{scroll-padding-top:${clock + 10}px !important}")
            append("html::before{content:'' !important;display:block !important;position:fixed !important;top:0 !important;left:0 !important;right:0 !important;width:auto !important;height:${clock}px !important;margin:0 !important;padding:0 !important;border:0 !important;")
            append("z-index:2147483647 !important;pointer-events:none !important;background:${theme.bgCss} !important;background-attachment:fixed !important}")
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
            var gone: () -> Boolean = { false }
            var along: (String) -> Unit = {}
            var finished: (WebView) -> Unit = {}
            var link: (Uri) -> Boolean = { false }
            var note: (Uri) -> Unit = {}
            var swipe: (Float) -> Unit = {}
            var pinch: (Float, Boolean) -> Unit = { _, _ -> }
            var isPaged: () -> Boolean = { false }
            var select: (Selected?) -> Unit = {}
            var selecting = false
            var mark: (Long) -> Unit = {}
        }
    }

    // Goes up when Android stops the WebView's own process (short of memory): a new one takes its place.
    var life by remember { mutableIntStateOf(0) }
    val webView = remember(life) {
        BookWebView(context).apply {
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
                @JavascriptInterface fun along(id: String) { post { bridge.along(id) } }
                // Places in the book only: a script inside a book must not open web pages.
                @JavascriptInterface fun go(href: String) { post { Uri.parse(href).takeIf { it.scheme == "file" }?.let { bridge.link(it) } } }
                @JavascriptInterface fun note(href: String) { post { bridge.note(Uri.parse(href)) } }
                @JavascriptInterface fun mark(id: String) { post { id.toLongOrNull()?.let { bridge.mark(it) } } }
                @JavascriptInterface fun select(text: String, start: Int, end: Int, middle: Float) {
                    post { bridge.selecting = text.isNotEmpty(); bridge.select(if (text.isEmpty()) null else Selected(text, start, end, middle)) }
                }
            }, "BamApp")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) = bridge.finished(view)
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    // A script inside a book must not open web pages by itself, only the reader's touch does.
                    if (request.url.scheme != "file" && !request.hasGesture()) true else bridge.link(request.url)

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean = bridge.gone()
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
                    MotionEvent.ACTION_UP -> if (!multi && !bridge.selecting && bridge.isPaged()) {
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
    DisposableEffect(webView) { onDispose { webView.destroy() } }

    fun goChapter(idx: Int, frac: Float, anchor: String? = null) {
        pendingFraction = frac; pendingAnchor = anchor
        if (idx == chapter) webView.loadUrl(Uri.fromFile(reflow.chapters[idx].file).toString()) else chapter = idx
    }
    fun runJs(js: String) = webView.evaluateJavascript("if(window.BamR){$js}", null)
    /** Open a chapter and then run [js] to find the exact place. */
    fun goTo(idx: Int, js: String) {
        if (idx == chapter && loads > 0) runJs(js) else { aim.value = js; goChapter(idx.coerceIn(0, n - 1), 0f) }
    }
    fun paintJs() = "BamR.paint([" + highlights.filter { it.chapter == chapter }.joinToString(",") { "{i:${it.id},s:${it.start},e:${it.end},c:${it.color.coerceIn(0, MARK_COLORS.size - 1)},n:${if (it.note.isBlank()) 0 else 1}}" } + "])"
    /** Turns to page [k] of this chapter the way the reader chose in the settings. */
    fun turnTo(k: Int, forward: Boolean) {
        when (turnStyle) {
            "none" -> webView.evaluateJavascript("BamR.goTo($k,false)", null)
            "fade" -> webView.evaluateJavascript("BamR.fadeTo($k)", null)
            "page" -> {
                // A picture of the old page turns away like paper over the new one.
                val shot = runCatching { webView.drawToBitmap().asImageBitmap() }.getOrNull()
                if (shot != null) flip = Flip(shot, forward, System.nanoTime())
                webView.evaluateJavascript("BamR.goTo($k,false)", null)
            }
            else -> webView.evaluateJavascript("BamR.goTo($k,true)", null)
        }
    }
    fun nextPage() {
        if (paged && page < pages - 1) turnTo(page + 1, true)
        else if (chapter < n - 1) goChapter(chapter + 1, 0f)
    }
    fun prevPage() {
        if (paged && page > 0) turnTo(page - 1, false)
        else if (chapter > 0) goChapter(chapter - 1, 1f)
    }

    var pinchBase by remember { mutableIntStateOf(fontSize) }
    bridge.isPaged = { paged }
    bridge.onScroll = { f -> fraction = f; host.save(overall(), "$chapter:$f") }
    bridge.onPage = { k, total, rtl ->
        val now = System.currentTimeMillis()
        if (k == page + 1 && turnedAt > 0) {
            val sec = (now - turnedAt) / 1000f
            if (sec in 4f..300f) perPage = perPage * 0.8f + sec * 0.2f
        }
        turnedAt = now
        page = k; pages = total; pageRtl = rtl
        val f = if (total > 1) k.toFloat() / (total - 1) else 0f
        host.save(overall(), "$chapter:$f")
    }
    val titles = remember { List(n) { i -> reflow.toc.lastOrNull { it.chapterIndex <= i }?.title?.ifBlank { null } ?: reflow.chapters[i].title.ifBlank { s.part(i + 1) } } }
    // ---- following the audiobook in the text
    val player by PlayerConnection.state.collectAsStateWithLifecycle()
    var sync by remember { mutableStateOf<AudioSync?>(null) }
    /** Time in the whole audiobook when "Voice is here" was pressed; the next touch says where that is. */
    var fixing by remember { mutableStateOf<Long?>(null) }
    val files = remember { reflow.chapters.map { it.file } }
    val lines = remember { HashMap<Int, Pair<Int, List<Sentence>>>() }
    suspend fun linesOf(i: Int) = lines[i] ?: withContext(Dispatchers.IO) { ChapterText.withBreaks(files[i].readText()).let { (t, b) -> t.length to ChapterText.sentences(t, b) } }.also { lines[i] = it }
    suspend fun makeSync(): AudioSync? {
        val a = host.audio ?: return null
        val tracks = container.audio.getTracks(a.id)
        if (tracks.isEmpty()) return null
        val link = runCatching { container.books.linkTo(book, tracks) }.getOrNull() ?: return null
        val chars = (0 until n).map { linesOf(it).first }
        return AudioSync(chars, tracks.map { it.durationMs }, link::toText, SyncPoints.load(context, book.fileName))
    }
    fun follow() {
        val a = host.audio ?: return
        chrome = false
        Speech.stop(context)
        webView.evaluateJavascript("BamR.first()") { raw ->
            val first = raw?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            container.appScope.launch {
                val made = makeSync() ?: run { Toast.makeText(context, s.t("تعذّر فتح الكتاب الصوتي", "Could not open the audiobook"), Toast.LENGTH_SHORT).show(); return@launch }
                sync = made
                following = true
                host.following = true
                val st = PlayerConnection.state.value
                if (st.bookId == a.id && st.isPlaying) return@launch
                val tracks = container.audio.getTracks(a.id)
                val (t, ms) = made.audioAt(chapter, first)
                container.audio.getBook(a.id)?.let { PlayerConnection.play(context, it, tracks, t, ms) }
            }
        }
    }
    fun unfollow() { following = false; host.following = false; fixing = null; runJs("BamR.unshow()") }
    LaunchedEffect(following, sync, fixing) {
        val map = sync ?: return@LaunchedEffect
        val a = host.audio ?: return@LaunchedEffect
        if (!following || fixing != null) return@LaunchedEffect
        var shown: Pair<Int, Int>? = null
        while (true) {
            val st = PlayerConnection.state.value
            if (st.bookId == a.id) {
                val (ch, at) = map.textAt(st.trackIndex, st.positionMs)
                val line = linesOf(ch).second.let { all -> all.firstOrNull { it.end > at } ?: all.lastOrNull() }
                if (line != null && shown != ch to line.start) {
                    shown = ch to line.start
                    host.touched()
                    goTo(ch, "BamR.speak(${line.start},${line.end},${JSONObject.quote(line.text)})")
                }
            }
            delay(400)
        }
    }

    // ---- "where were you?"
    var recap by remember { mutableStateOf<Recap?>(null) }
    fun askRecap(days: Int) {
        val share = if (paged) (if (pages > 1) page.toFloat() / (pages - 1) else 0f) else fraction
        val ch = chapter
        container.appScope.launch {
            val r = withContext(Dispatchers.Default) { runCatching { recapOf(files, ch, share, titles[ch], days) }.getOrNull() }
            if (r != null) recap = r else if (days == 0) Toast.makeText(context, s.t("لا يوجد نص قبل هذا الموضع", "There is no text before this place"), Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(Unit) {
        val away = System.currentTimeMillis() - book.lastOpenedAt
        if (host.openAt == null && book.lastOpenedAt > 0 && away > RECAP_AFTER_MS && book.progress in 0.01f..0.98f) {
            val ch = (saved.getOrNull(0)?.toIntOrNull() ?: 0).coerceIn(0, n - 1)
            val share = saved.getOrNull(1)?.toFloatOrNull() ?: 0f
            recap = withContext(Dispatchers.Default) { runCatching { recapOf(files, ch, share, titles[ch], (away / 86_400_000L).toInt()) }.getOrNull() }
        }
    }
    recap?.let { r -> RecapSheet(r) { recap = null } }

    // ---- EPUB 3 read-aloud books: the narration inside the book
    var clips by remember { mutableStateOf<List<Clip>>(emptyList()) }
    LaunchedEffect(Unit) {
        val epub = dir?.resolve("epub")?.takeIf { it.isDirectory } ?: return@LaunchedEffect
        clips = withContext(Dispatchers.IO) { runCatching { MediaOverlay.read(epub, files) }.getOrDefault(emptyList()) }
        com.bambook.app.data.ReadAloud.mark(context, book.id, clips.isNotEmpty())
    }
    DisposableEffect(Unit) { onDispose { along?.release(); ReaderPrefs(context).secondsPerPage = perPage } }
    fun alongJs() = along?.let { a -> "BamR.along={" + a.clips.map { it.id }.distinct().joinToString(",") { JSONObject.quote(it) + ":1" } + "}" } ?: "BamR.along=null"
    /** Starts the book's narration at the first sentence on the screen. */
    fun listenAlong() {
        chrome = false
        Speech.stop(context)
        if (following) unfollow()
        if (PlayerConnection.state.value.isPlaying) PlayerConnection.toggle()
        val a = along ?: ReadAlong(context, clips, container.appScope, book.title, book.author, book.coverPath).also { along = it }
        runJs(alongJs())
        webView.evaluateJavascript("BamR.firstAlong()") { raw ->
            val id = raw?.trim('"').orEmpty()
            val here = a.clips.indexOfFirst { it.chapter == chapter && it.id == id }
            a.start(if (here >= 0) here else a.clips.indexOfFirst { it.chapter >= chapter }.coerceAtLeast(0))
        }
    }
    fun closeAlong() { along?.pause(); along?.release(); along = null; runJs("BamR.along=null;BamR.unshow()") }
    val alongAt by (along?.at ?: remember { kotlinx.coroutines.flow.MutableStateFlow(-1) }).collectAsStateWithLifecycle()
    val alongPlaying by (along?.playing ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsStateWithLifecycle()
    val alongRate by (along?.rate ?: remember { kotlinx.coroutines.flow.MutableStateFlow(1f) }).collectAsStateWithLifecycle()
    LaunchedEffect(alongAt, along) {
        val c = along?.clips?.getOrNull(alongAt) ?: return@LaunchedEffect
        host.touched()
        val js = "BamR.markId(${JSONObject.quote(c.id)})"
        if (c.chapter != chapter) goTo(c.chapter, js) else runJs(js)
    }
    bridge.along = { id -> along?.let { a -> a.clips.indexOfFirst { it.chapter == chapter && it.id == id }.takeIf { it >= 0 }?.let { a.start(it) } } }

    bridge.tap = tap@{ x ->
        val at = fixing
        if (at != null) {
            webView.evaluateJavascript("BamR.tapAt") { raw ->
                val off = raw?.toIntOrNull() ?: -1
                val map = sync
                if (off < 0 || map == null) return@evaluateJavascript
                SyncPoints.add(context, book.fileName, SyncPoint(at, map.globalAt(chapter, off)))
                container.appScope.launch {
                    sync = makeSync()
                    fixing = null
                    if (!PlayerConnection.state.value.isPlaying) PlayerConnection.toggle()
                    Toast.makeText(context, s.t("حُفظ. سيتبع النص الصوت من هنا.", "Saved. The text follows the voice from here."), Toast.LENGTH_SHORT).show()
                }
            }
            return@tap
        }
        if (!paged || x !in 0f..1f || x in 0.3f..0.7f) chrome = !chrome
        else if (chrome) chrome = false
        else if ((x < 0.3f) == pageRtl) nextPage() else prevPage()
    }
    bridge.swipe = { dx -> if ((dx > 0) == pageRtl) nextPage() else prevPage() }
    // Selecting text closes the menu bars, so the selection tools (meaning, translate, highlight) are not hidden under them.
    bridge.select = { selected = it; if (it != null) chrome = false }
    bridge.mark = { id -> highlights.firstOrNull { it.id == id }?.let { openMark = it } }
    bridge.gone = {
        // A book that brings it down again and again closes instead of trying for ever.
        if (life >= 3) host.onBack() else {
            pendingFraction = if (paged) (if (pages > 1) page.toFloat() / (pages - 1) else 0f) else fraction
            pendingAnchor = null
            loads = 0
            life++
        }
        true
    }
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
        v.evaluateJavascript(paintJs(), null)
        aim.value?.let { v.evaluateJavascript("BamR.aim=function(){$it};", null) }
        aim.value = null
        selected = null
        bridge.selecting = false
        v.evaluateJavascript("BamR.restore($pendingFraction,${pendingAnchor?.let { JSONObject.quote(it) } ?: "null"})", null)
        v.evaluateJavascript(alongJs(), null)
        pendingAnchor = null
        loads++
    }
    // Where the reader was before each link inside the book; the phone's back button returns there.
    val trail = remember { mutableStateListOf<Pair<Int, Float>>() }
    BackHandler(trail.isNotEmpty()) { val (c, f) = trail.removeAt(trail.lastIndex); goChapter(c, f) }
    bridge.link = { uri ->
        if (uri.scheme == "file") {
            val path = File(uri.path ?: "").canonicalPath
            val idx = reflow.chapters.indexOfFirst { it.file.canonicalPath == path }
            val anchor = uri.fragment?.takeIf { it.isNotEmpty() }
            if (idx >= 0) {
                trail += chapter to (if (paged) (if (pages > 1) page.toFloat() / (pages - 1) else 0f) else fraction)
                if (idx == chapter && anchor != null) runJs("BamR.restore(0,${JSONObject.quote(anchor)})") else goChapter(idx, 0f, anchor)
            } else webAddress(uri.lastPathSegment)?.let { openLink(context, s, it) }
        } else openLink(context, s, uri.toString())
        true
    }

    // ---- notes open over the page instead of leaving it
    var note by remember { mutableStateOf<BookNote?>(null) }
    bridge.note = { uri ->
        val id = uri.fragment.orEmpty()
        val file = runCatching { File(uri.path ?: "").canonicalFile }.getOrNull()
        val here = file?.path == reflow.chapters[chapter].file.canonicalPath
        // Only files of this book are read.
        val mine = file != null && (reflow.chapters.any { it.file.canonicalPath == file.path } || dir != null && file.path.startsWith(dir.canonicalPath + "/"))
        container.appScope.launch {
            val html = if (here || !mine) "" else withContext(Dispatchers.IO) { runCatching { file!!.takeIf { it.length() < 4_000_000 }?.readText() }.getOrNull().orEmpty() }
            if (id.isEmpty() || !here && html.isEmpty()) { bridge.link(uri); return@launch }
            webView.evaluateJavascript("BamR.noteOf(${JSONObject.quote(html)},${JSONObject.quote(id)})") { raw ->
                val text = runCatching { JSONObject("{\"v\":$raw}").getString("v") }.getOrDefault("").trim()
                // A note we cannot read still opens the old way, at its own place.
                if (text.isEmpty()) bridge.link(uri) else note = BookNote(text, uri)
            }
        }
    }
    note?.let { x -> NoteSheet(x, onGo = if (reflow.chapters.none { it.file.canonicalPath == File(x.uri.path ?: "").canonicalPath }) null else ({ note = null; chrome = false; bridge.link(x.uri) }), onDismiss = { note = null }) }

    LaunchedEffect(chapter, webView) { webView.loadUrl(Uri.fromFile(reflow.chapters[chapter].file).toString()) }
    LaunchedEffect(webView, fontSize, themeId, pageMode, pageDark, lineHeight, fontId, paged, justify, userFonts, viewport, clock, speaking, following, along != null) {
        prefs.fontSize = fontSize; prefs.theme = themeId; prefs.pageMode = pageMode; prefs.lineHeight = lineHeight
        prefs.font = fontId; prefs.paged = paged; prefs.justify = justify
        webView.setBackgroundColor(theme.bg.toArgb())
        webView.evaluateJavascript("if(window.BamR){var k=${applyJs()};BamR.restore(k,null);}", null)
    }

    LaunchedEffect(highlights) { if (loads > 0) runJs(paintJs()) }

    // ---- reading aloud: follow the voice through the book
    LaunchedEffect(speaking, speech.chapter, speech.sentence, loads) {
        val line = speech.sentence
        if (!speaking || line == null) { if (loads > 0) runJs("BamR.unshow()"); return@LaunchedEffect }
        host.touched()
        goTo(speech.chapter, "BamR.speak(${line.start},${line.end},${JSONObject.quote(line.text)})")
    }
    fun readAloud() {
        chrome = false
        webView.evaluateJavascript("BamR.first()") { at ->
            val files = reflow.chapters.map { it.file }
            Speech.start(
                context, SpeechBook(book.id, book.title, n, book.fileName, book.coverPath, { titles[it] }) { i -> ChapterText.withBreaks(files[i].readText()).let { (text, breaks) -> ChapterText.sentences(text, breaks) } },
                chapter, at?.toIntOrNull()?.coerceAtLeast(0) ?: 0,
            )
        }
    }
    var saying by remember { mutableStateOf<String?>(null) }
    var quote by remember { mutableStateOf<Quote?>(null) }
    saying?.let { w -> SayingSheet(w) { saying = null } }
    quote?.let { q -> QuoteImageSheet(q, onText = { shareText(context, "«${q.text}»\n— ${q.title}") }) { quote = null } }
    /** A word that was looked up goes to "My words" with its sentence. */
    fun learn(sel: Selected) {
        val file = reflow.chapters[chapter].file
        container.appScope.launch {
            val line = withContext(Dispatchers.Default) {
                runCatching { ChapterText.withBreaks(file.readText()).let { (text, breaks) -> ChapterText.sentences(text, breaks) }.firstOrNull { it.end > sel.start }?.text }.getOrNull()
            }
            Words.load(context)
            if (Words.add(context, sel.text, book.title, line.orEmpty().take(300))) Toast.makeText(context, s.t("حُفظت في «كلماتي»", "Saved to My words"), Toast.LENGTH_SHORT).show()
        }
    }
    VolumeTurns { next ->
        when {
            paged -> if (next) nextPage() else prevPage()
            next && fraction > 0.995f -> nextPage()
            !next && fraction < 0.005f -> prevPage()
            else -> runJs("window.scrollBy({top:${if (next) "" else "-"}window.innerHeight*0.85,behavior:'smooth'})")
        }
    }
    val search = remember { BookSearch(n, { i -> ChapterText.of(reflow.chapters[i].file.readText()) }, { titles[it] }) }

    // Several entries can point into one chapter file: ask the page which of their anchors it has reached.
    val inChapter = remember(chapter) { reflow.toc.indices.filter { reflow.toc[it].chapterIndex == chapter } }
    var reached by remember(chapter) { mutableStateOf(-1) }
    LaunchedEffect(chapter, page, pages, (fraction * 40).toInt(), inChapter) {
        if (inChapter.size < 2) return@LaunchedEffect
        delay(400)
        val ids = JSONArray(inChapter.map { reflow.toc[it].anchor.orEmpty() }).toString()
        webView.evaluateJavascript("BamR.tocAt($ids)") { raw -> reached = raw?.toIntOrNull() ?: -1 }
    }
    val tocIdx = inChapter.getOrNull(reached) ?: inChapter.firstOrNull()?.takeIf { inChapter.size > 1 }
        ?: reflow.toc.indexOfLast { it.chapterIndex <= chapter }.coerceAtLeast(0)
    val chTitle = reflow.toc.getOrNull(tocIdx)?.title?.ifBlank { null } ?: reflow.chapters[chapter].title.ifBlank { s.part(chapter + 1) }
    LaunchedEffect(chTitle) { host.openedChapter(chTitle) }
    val position = "$chapter:${if (paged) (if (pages > 1) page.toFloat() / (pages - 1) else 0f) else fraction}"
    val marked = bookmarks.any { it.position.substringBefore(':') == chapter.toString() && abs(it.progress - overall()) < 0.002f }

    Box(Modifier.fillMaxSize().background(theme.bg)) {
        key(webView) {
            AndroidView(
                { webView },
                Modifier.fillMaxSize().onSizeChanged {
                    val v = IntSize((it.width / density).roundToInt(), (it.height / density).roundToInt())
                    if (v.width > 0 && v.height > 0 && v != viewport) viewport = v
                },
            )
        }
        flip?.let { f -> PageFlip(f, pageRtl) { if (flip === f) flip = null } }
        if (two) Spine(theme, Modifier.align(Alignment.Center))
        if (paged && !chrome && !speaking && !following) {
            Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp, start = 24.dp, end = 24.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (two) 48.dp else 0.dp)) {
                Text(chTitle, color = theme.fg.copy(alpha = 0.45f), style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.weight(1f))
                Text("${leftInChapter(s, pages - 1 - page, perPage)}  •  ${pct(s, overall())}", color = theme.fg.copy(alpha = 0.45f), style = MaterialTheme.typography.labelSmall,
                    // Each line stays under its own page.
                    textAlign = if (two) TextAlign.End else null, modifier = if (two) Modifier.weight(1f) else Modifier,
                )
            }
        }
        if (along != null && !chrome && selected == null) ReadAlongBar(
            alongPlaying, alongRate, onPlay = { along?.toggle() }, onStep = { along?.step(it) }, onRate = { along?.cycleRate() }, onClose = { closeAlong() },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 8.dp, start = 12.dp, end = 12.dp),
        )
        if (following && !chrome && selected == null) FollowBar(
            player.isPlaying && player.bookId == host.audio?.id, fixing != null,
            onPlay = { val a = host.audio; if (a != null && player.bookId == a.id) PlayerConnection.toggle() else follow() },
            onFix = {
                val map = sync
                if (fixing != null) { fixing = null; PlayerConnection.toggle() } else if (map != null && player.bookId == host.audio?.id) {
                    if (player.isPlaying) PlayerConnection.toggle()
                    fixing = map.globalMs(player.trackIndex, player.positionMs)
                }
            },
            onClose = { unfollow() },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 8.dp, start = 12.dp, end = 12.dp),
        )
        if (speaking && !chrome && selected == null) SpeechBar(speech, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 8.dp))
        selected?.let { sel ->
            fun mark(color: Int) = Highlight(
                bookId = book.id, chapter = chapter, start = sel.start, end = sel.end, quote = sel.text.replace(Regex("\\s+"), " "), color = color, label = chTitle, progress = overall(),
            )
            fun done() { selected = null; runJs("BamR.clear()") }
            SelectionBar(
                sel.text, onColor = { c -> lastColor = c; host.saveHighlight(mark(c)); done() }, onNote = { openMark = mark(lastColor); done() }, onDone = { done() },
                onLookUp = { learn(sel) }, onSay = { saying = sel.text.trim(); done() }, onShare = { quote = Quote(sel.text.replace(Regex("\\s+"), " "), book.title, book.author, book.coverPath); done() },
                modifier = Modifier.align(if (sel.middle < 0.5f) Alignment.BottomCenter else Alignment.TopCenter).navigationBarsPadding().statusBarsPadding(),
            )
        }
        if (marked) Icon(Icons.Rounded.Bookmark, null, tint = Bam.Coral, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 4.dp, end = 18.dp).size(26.dp))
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
                ChromeIcon(if (pageDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, if (pageDark) s.t("صفحة نهارية", "Day page") else s.t("صفحة ليلية", "Night page")) {
                    pageMode = if (pageDark) PageMode.DAY else PageMode.NIGHT
                }
                ChromeIcon(Icons.Rounded.Share, s.t("مشاركة", "Share")) { host.share(context, s) }
            },
            detail = {
                ChapterTrack(
                    overall(), n, Modifier.fillMaxWidth().padding(top = 6.dp),
                    left = if (paged) leftInChapter(s, pages - 1 - page, perPage) else "",
                    pageText = pct(s, overall()),
                ) { v ->
                    val ch = (v * n).toInt().coerceIn(0, n - 1)
                    goChapter(ch, (v * n - ch).coerceIn(0f, 0.999f))
                }
            },
            tools = {
                RoundButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, s.t("الفصل السابق", "Previous chapter"), tone = Tone.NIGHT, enabled = chapter > 0) { goChapter(chapter - 1, 0f) }
                Chip(s.t("الفصول", "Chapters"), false, icon = Icons.AutoMirrored.Rounded.List, tone = Tone.NIGHT) { navSheet = false }
                Chip(s.t("الخط", "Text"), false, icon = Icons.Rounded.TextFields, tone = Tone.NIGHT) { showSettings = true }
                RoundButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, s.t("الفصل التالي", "Next chapter"), tone = Tone.NIGHT, enabled = chapter < n - 1) { goChapter(chapter + 1, 0f) }
            },
            more = {
                Chip(s.t("بحث", "Search"), false, icon = Icons.Rounded.Search, tone = Tone.NIGHT) { searching = true }
                Chip(
                    if (speaking) s.t("إيقاف القراءة", "Stop reading") else s.t("اقرأ لي", "Read to me"), false, icon = Icons.AutoMirrored.Rounded.VolumeUp, tone = Tone.NIGHT,
                ) { if (speaking) { chrome = false; Speech.stop(context) } else readAloud() }
                if (clips.isNotEmpty()) Chip(
                    if (along != null) s.t("إغلاق الاستماع", "Close listening") else s.t("استمع بصوت الكتاب", "Listen with the book's voice"), along == null,
                    icon = Icons.Rounded.RecordVoiceOver, tone = Tone.NIGHT,
                ) { if (along != null) closeAlong() else listenAlong() }
                // Following the audiobook in the text is an experiment for the personal edition.
                if (host.audio != null && com.bambook.app.Edition.PERSONAL) Chip(
                    if (following) s.t("إيقاف المتابعة", "Stop following") else s.t("تابع مع الصوت", "Follow the audio"), false, icon = Icons.Rounded.Subtitles, tone = Tone.NIGHT,
                ) { if (following) unfollow() else follow() }
                Chip(s.t("أين توقفت؟", "Where was I?"), false, icon = Icons.Rounded.History, tone = Tone.NIGHT) { chrome = false; askRecap(0) }
                if (host.audio != null) Chip(s.t("استماع", "Listen"), false, icon = Icons.Rounded.Headphones, tone = Tone.NIGHT) { host.listen(context, chapter, if (paged) (if (pages > 1) page.toFloat() / (pages - 1) else 0f) else fraction) }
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
            highlights = highlights,
            onHighlight = { h -> navSheet = null; chrome = false; goTo(h.chapter, "BamR.show(${h.start},${h.end},'')") },
            onEditHighlight = { h -> navSheet = null; openMark = h },
        )
    }
    openMark?.let { h ->
        HighlightSheet(
            h, book.title, book.author, book.coverPath, onSave = { openMark = null; host.saveHighlight(it) },
            onDelete = if (h.id == 0L) null else ({ openMark = null; host.deleteHighlight(h) }), onDismiss = { openMark = null },
        )
    }
    if (searching) SearchSheet(
        search, onOpen = { m -> searching = false; chrome = false; goTo(m.chapter, "BamR.find(${JSONObject.quote(search.query)},${m.nth})") }, onDismiss = { searching = false },
    )
    if (speaking) speech.error?.let { e -> SpeechErrorDialog(e) { Speech.stop(context) } }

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
                ComfortOptions()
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PageMode.entries.forEach { m -> Chip(s.t(m.ar, m.en), m == pageMode) { pageMode = m } }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(READER_THEMES) { t ->
                        val sel = t.id == themeId
                        val look = t.look(pageDark)
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { themeId = t.id }) {
                            Box(
                                Modifier.size(52.dp).clip(CircleShape).background(look.bg)
                                    .border(if (sel) 3.dp else 1.dp, if (sel) Bam.Coral else Bam.Stroke, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { Text("Aa", color = look.fg, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal) }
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

/** WebView whose own copy menu stays hidden, because [SelectionBar] takes its place. */
private class BookWebView(context: android.content.Context) : WebView(context) {
    override fun startActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? = super.startActionMode(callback?.let { Quiet(it) }, type)

    private class Quiet(val inner: ActionMode.Callback) : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean = inner.onCreateActionMode(mode, menu).also { menu.clear() }
        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean { inner.onPrepareActionMode(mode, menu); menu.clear(); return true }
        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean = false
        override fun onDestroyActionMode(mode: ActionMode) = inner.onDestroyActionMode(mode)
    }
}

@Composable
private fun StepButton(icon: ImageVector, label: String, onClick: () -> Unit) = RoundButton(icon, label, size = 44.dp, onClick = onClick)
