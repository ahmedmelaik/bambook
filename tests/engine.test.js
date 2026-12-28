// Runs the reader's page engine (the ENGINE constant in WebReader.kt) in headless Chrome.
// Usage: CHROME=/usr/bin/google-chrome node tests/engine.test.js   (needs puppeteer-core)
const fs = require('fs'), os = require('os'), path = require('path'), assert = require('assert');
const puppeteer = require('puppeteer-core');

const kt = fs.readFileSync(path.join(__dirname, '../app/src/main/java/com/bambook/app/ui/reader/WebReader.kt'), 'utf8');
const ENGINE = kt.split('private const val ENGINE = """')[1].split('"""')[0];
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'bam-'));
const W = 412, H = 780;
const AR = 'كان القمر يلمع فوق البحر والريح تهمس بين الأشجار، ومشى الرجل في الطريق الطويل وهو يفكر في أيامه الأولى. ';
const EN = 'The moon was bright over the sea and the wind was low among the trees as he walked the long road home. ';

// The same rules that css() in WebReader.kt writes for turning pages.
const CSS = `html{height:${H}px !important;min-height:0 !important;overflow:hidden !important;margin:0 !important;padding:0 !important}
body{box-sizing:border-box !important;width:auto !important;height:${H}px !important;min-height:0 !important;margin:0 !important;padding:54px 22px 54px !important;
column-width:auto !important;column-count:1 !important;column-gap:44px !important;column-fill:auto !important;overflow:visible !important;font-size:130%;line-height:1.8}`;

function page(rtl, body) {
  return `<!DOCTYPE html><html${rtl ? ' dir="rtl"' : ''}><head><meta charset="utf-8"></head><body>${body}</body></html>`;
}
const paras = (t, n) => Array.from({ length: n }, (_, i) => `<p id="p${i}">${i} ${t.repeat(4)}</p>`).join('\n');

let browser;
async function open(html, { paged = true, rtl = false, ext = 'html', frac = 0, anchor = null } = {}) {
  const p = await browser.newPage();
  await p.setViewport({ width: W, height: H, isMobile: true, hasTouch: true });
  const f = path.join(dir, `t${Date.now()}${Math.random().toString(36).slice(2)}.${ext}`);
  fs.writeFileSync(f, html);
  await p.evaluateOnNewDocument(() => {
    window.calls = [];
    window.BamApp = new Proxy({}, { get: (_, k) => (...a) => { window.calls.push([k, ...a]); } });
  });
  await p.goto('file://' + f);
  await p.evaluate(ENGINE);
  await p.evaluate((css, paged, rtl, frac, anchor) => { BamR.apply(css, paged, rtl, 'Next'); BamR.restore(frac, anchor); }, paged ? CSS : 'body{padding:76px 22px 130px}', paged, rtl, frac, anchor);
  await p.waitForFunction(() => window.BamR.want === null, { timeout: 10000 });
  await new Promise((r) => setTimeout(r, 120));
  return p;
}
const calls = (p, name) => p.evaluate((n) => window.calls.filter((c) => c[0] === n), name);

const tests = {
  async 'pages fill the screen and turn by whole screens, in both directions'() {
    for (const rtl of [true, false]) {
      const p = await open(page(rtl, paras(rtl ? AR : EN, 40)), { rtl });
      const r = await p.evaluate(() => ({ pages: BamR.pages, rtl: BamR.rtl, h: document.body.getBoundingClientRect().height }));
      assert(r.pages > 8 && r.pages < 200, `pages ${r.pages}`);
      assert.strictEqual(r.rtl, rtl);
      assert.strictEqual(Math.round(r.h), H);
      for (const k of [1, 5, r.pages - 1]) {
        const x = await p.evaluate((k) => { BamR.goTo(k, false); return window.scrollX; }, k);
        assert.strictEqual(Math.round(Math.abs(x)), k * W, `page ${k} rtl ${rtl}`);
        assert.strictEqual(x < 0, rtl);
      }
      await p.close();
    }
  },
  async 'the saved place comes back, and an anchor opens its own page'() {
    const p = await open(page(true, paras(AR, 40)), { rtl: true, frac: 0.5 });
    const r = await p.evaluate(() => [BamR.page, BamR.pages]);
    assert(Math.abs(r[0] - Math.round(0.5 * (r[1] - 1))) <= 1, String(r));
    await p.close();
    const q = await open(page(true, paras(AR, 40)), { rtl: true, anchor: 'p30' });
    const seen = await q.evaluate(() => { const b = document.getElementById('p30').getClientRects()[0]; return b.left >= 0 && b.right <= innerWidth; });
    assert(seen, 'anchor on screen');
    await q.close();
  },
  async 'a screen that changes size while the book opens keeps the place'() {
    const p = await open(page(true, paras(AR, 40)), { rtl: true });
    await p.evaluate(() => { BamR.restore(0, 'p30'); window.dispatchEvent(new Event('resize')); });
    await p.waitForFunction(() => window.BamR.want === null);
    await new Promise((r) => setTimeout(r, 200));
    const seen = await p.evaluate(() => { const b = document.getElementById('p30').getClientRects()[0]; return b.left >= 0 && b.right <= innerWidth; });
    assert(seen, 'still on screen');
    await p.close();
  },
  async 'scrolling shows a button for the next chapter'() {
    const p = await open(page(true, paras(AR, 10)), { rtl: true, paged: false });
    assert(await p.evaluate(() => !!document.querySelector('#bam-nav button')));
    await p.close();
  },
  async 'marks are found again at the same letters'() {
    const p = await open(page(true, paras(AR, 12)), { rtl: true });
    const r = await p.evaluate(() => {
      const t = BamR.text(), s = t.indexOf('الريح', 900);
      BamR.paint([{ s, e: s + 5, c: 1, n: 0, i: 7 }]);
      const once = document.querySelector('mark.bam-h').textContent;
      const same = BamR.text() === t;
      BamR.paint([]);
      return { once, same, left: document.querySelectorAll('mark').length };
    });
    assert.deepStrictEqual(r, { once: 'الريح', same: true, left: 0 });
    await p.close();
  },
  async 'search ignores Arabic marks and letter shapes'() {
    const p = await open(page(true, paras(AR, 30) + '<p>وَقَفَ أحمدُ عند المَدرَسَةِ.</p>'), { rtl: true });
    const r = await p.evaluate(() => { BamR.find('احمد عند المدرسه', 0); const m = document.querySelectorAll('mark.bam-f'); return { t: Array.from(m).map((x) => x.textContent).join(''), page: BamR.page }; });
    assert(r.t.startsWith('أحمد'), r.t);
    assert(r.page > 3);
    await p.close();
  },
  async 'a selection never leaves the page between two pages'() {
    const p = await open(page(true, paras(AR, 40)), { rtl: true });
    const x = await p.evaluate(async () => {
      BamR.goTo(2, false);
      const n = document.getElementById('p5').firstChild, r = document.createRange(); r.setStart(n, 2); r.setEnd(n, 40); getSelection().addRange(r);
      scrollTo(-innerWidth * 2.5, 0); await new Promise((r) => setTimeout(r, 200)); return Math.round(scrollX);
    });
    assert.strictEqual(x, -2 * W);
    await p.close();
  },
  async 'the entry being read is known in the table of contents'() {
    const p = await open(page(false, paras(EN, 40)));
    const r = await p.evaluate(() => { const a = BamR.tocAt(['', 'p20', 'p39']); BamR.goTo(BamR.pages - 1, false); return [a, BamR.tocAt(['', 'p20', 'p39'])]; });
    assert.deepStrictEqual(r, [0, 2]);
    await p.close();
  },
  async 'links to notes are told from other links'() {
    const p = await open(page(true, `
      <p>نص طويل<sup><a class="y" href="notes.xhtml#n1">1</a></sup> ثم<a class="y" href="#n2">[٢]</a> ثم<a class="y" href="#n3">*</a>
      وكلمة <a class="y" epub:type="noteref" href="#n4">الهامش الرابع</a> و<a class="n" href="ch2.xhtml#s">الفصل الثاني</a> و<a class="n" href="ch2.xhtml">2</a>
      و<a class="n" href="https://x.org/#1">3</a> و<a class="n" epub:type="backlink" href="#r1">4</a></p>
      <p><a class="n" href="#r2">٢</a> هذا هو الهامش نفسه</p><ol><li><a class="n" href="ch1.xhtml#a">1</a></li></ol>`), { rtl: true });
    const r = await p.evaluate(() => Array.from(document.querySelectorAll('a')).map((a) => [a.className, BamR.isNote(a), a.textContent]));
    for (const [want, got, t] of r) assert.strictEqual(got, want === 'y', t);
    await p.evaluate(() => document.querySelector('a.y').click());
    const c = await calls(p, 'note');
    assert.strictEqual(c.length, 1);
    assert(c[0][1].endsWith('notes.xhtml#n1'), c[0][1]);
    assert.strictEqual((await calls(p, 'tap')).length, 0);
    await p.close();
  },
  async 'the words of a note are read from every usual shape'() {
    const p = await open(page(true, '<p>نص</p><aside id="here"><p><a href="#r">1</a>. هامش في الصفحة نفسها. <a href="#r">↩</a></p></aside>'), { rtl: true });
    const of = (html, id) => p.evaluate((h, i) => BamR.noteOf(h, i), html, id);
    const x = (b) => `<?xml version="1.0" encoding="utf-8"?><!DOCTYPE html><html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>n</title></head><body>${b}</body></html>`;
    assert.strictEqual(await of('', 'here'), 'هامش في الصفحة نفسها.');
    assert.strictEqual(await of(x('<ol><li id="a"><p>First note. <a href="c.xhtml#r1">↩</a></p></li><li id="b"><p>Second.</p><p>More of it.</p></li></ol>'), 'a'), 'First note.');
    assert.strictEqual(await of(x('<ol><li id="b"><p>Second.</p><p>More of it.</p></li></ol>'), 'b'), 'Second.\nMore of it.');
    assert.strictEqual(await of(x('<p><a id="c" href="t.xhtml#r">[12]</a> انظر كتاب الأغاني، ج ٣.</p><p>غيره</p>'), 'c'), 'انظر كتاب الأغاني، ج ٣.');
    assert.strictEqual(await of(x('<p><a id="d"/></p><p>Its words are below.</p>'), 'd'), 'Its words are below.');
    assert.strictEqual(await of('<html><body><p>one<p><a name="old">(3)</a> An old book.<br>Second line.</body></html>', 'old'), 'An old book.\nSecond line.');
    assert.strictEqual(await of(x('<h2 id="e">الفصل الثاني</h2><p>نص الفصل</p>'), 'e'), '');
    assert.strictEqual(await of(x('<p>x</p>'), 'missing'), '');
    await p.close();
  },
  async 'addresses in the text become links, and the letters stay where they were'() {
    const p = await open(page(true, '<p>زر الموقع (https://example.com/a_(b)), أو www.site.org. أو اكتب إلى me@mail.example.com، شكرًا</p><p><a href="x.html">https://old.example</a> a@b 3.5www</p>' + paras(AR, 4)), { rtl: true });
    const r = await p.evaluate(() => ({ l: Array.from(document.querySelectorAll('a.bam-l')).map((a) => [a.textContent, a.getAttribute('href')]), t: BamR.text().slice(0, 95), n: document.querySelectorAll('a').length }));
    assert.deepStrictEqual(r.l, [['https://example.com/a_(b)', 'https://example.com/a_(b)'], ['www.site.org', 'https://www.site.org'], ['me@mail.example.com', 'mailto:me@mail.example.com']]);
    assert(r.t.startsWith('زر الموقع (https://example.com/a_(b)), أو www.site.org. أو اكتب إلى me@mail.example.com، شكرًا'), r.t);
    assert.strictEqual(r.n, 4);
    await p.close();
  },
  async 'a link to a place in the same file is left to the app'() {
    const p = await open(page(true, '<p><a id="in" href="#p30">إلى الفقرة</a> <a id="none" href="#">لا شيء</a></p>' + paras(AR, 40)), { rtl: true });
    await p.evaluate(() => { document.getElementById('none').click(); document.getElementById('in').click(); });
    const went = await calls(p, 'go');
    assert.strictEqual(went.length, 1);
    assert(went[0][1].endsWith('#p30'));
    assert.strictEqual(await p.evaluate(() => window.scrollX), 0);
    assert.strictEqual((await calls(p, 'tap')).length, 0);
    await p.close();
  },
  async 'a touch at the side is told as a share of the width'() {
    const p = await open(page(false, paras(EN, 10)));
    await p.mouse.click(W * 0.9, 300);
    const c = await calls(p, 'tap');
    assert.strictEqual(c.length, 1);
    assert(Math.abs(c[0][1] - 0.9) < 0.02);
    await p.close();
  },
};

(async () => {
  browser = await puppeteer.launch({ executablePath: process.env.CHROME || '/usr/bin/google-chrome', args: ['--no-sandbox', '--allow-file-access-from-files'] });
  let bad = 0;
  for (const [name, t] of Object.entries(tests)) {
    try { await t(); console.log('ok   ' + name); } catch (e) { bad++; console.log('FAIL ' + name + '\n     ' + (e.stack || e)); }
  }
  await browser.close();
  fs.rmSync(dir, { recursive: true, force: true });
  console.log(bad ? `${bad} failed` : 'all passed');
  process.exit(bad ? 1 : 0);
})();
