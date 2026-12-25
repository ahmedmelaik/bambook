"""Writes docs/privacy-policy.html, the policy page for the web, from the text the app itself shows (AboutPages.kt), the
address in Publish.kt and the languages in assets/i18n. Run it after any change to one of them.

Usage: policy.py          writes the page
       policy.py check    fails when the page is out of date
"""
import html, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "tests"))
sys.dont_write_bytecode = True
from strings import args, read, template

MAIN = os.path.join(HERE, "..", "app", "src", "main")
PAGE = os.path.join(HERE, "..", "docs", "privacy-policy.html")


def source(path):
    return open(os.path.join(MAIN, "java", "com", "bambook", "app", path), encoding="utf8").read()


pub = dict(re.findall(r'const val (\w+) = "?([^"\n]*)"?', source("Publish.kt")))
day = "%s-%02d-%02d" % (pub["POLICY_YEAR"], int(pub["POLICY_MONTH"]), int(pub["POLICY_DAY"]))
mail = '<a href="mailto:{0}">{0}</a>'.format(pub["EMAIL"])

# (code, own name, right to left) of every language, in the app's order.
LANGS = [(c, own, bool(rtl)) for c, own, rtl in re.findall(r'^    [A-Z]{2}\("(\w+)", "([^"]+)"(, true)?\)', source("ui/i18n/Strings.kt"), re.M)]


def sections():
    """The policy as pairs of (Arabic, English): heading and words. What only the owner's edition does is left out."""
    s = source("ui/about/AboutPages.kt")
    out = []
    for part in args(s, s.index("listOfNotNull(", s.index("private fun privacy(")) + len("listOfNotNull")):
        if "Edition.PERSONAL" in part:
            continue
        calls = [[template(a.strip()) for a in args(part, m.end() - 1)] for m in re.finditer(r"\bs\.t\(", part)]
        if calls:
            out.append(calls)
    return out


def article(code, rtl, parts):
    words = {} if code in ("ar", "en") else read(os.path.join(MAIN, "assets", "i18n", code + ".txt"))
    say = lambda pair: pair[0] if code == "ar" else pair[1] if code == "en" else words[pair[1]]

    def fill(pair):
        t = html.escape(say(pair))
        return t.replace("{0}", pub["OWNER"]).replace("{1}", mail) if "{1}" in t else t

    title = html.escape(say(("سياسة الخصوصية", "Privacy policy")))
    when = '<time datetime="%s" data-lang="%s">%s</time>' % (day, code, day)
    rows = ['<article id="p-%s" lang="%s" dir="%s"%s>' % (code, code, "rtl" if rtl else "ltr", "" if code == "en" else " hidden"), "<h1>Pickbook: %s</h1>" % title]
    rows.append('<p class="day">%s</p>' % html.escape(say(("آخر تحديث: {0}", "Last updated: {0}"))).replace("{0}", when))
    for head, body in parts:
        rows += ["<h2>%s</h2>" % fill(head), "<p>%s</p>" % fill(body)]
    return "\n".join(rows + ["</article>"])


def page():
    parts = sections()
    shell = open(os.path.join(HERE, "policy-shell.html"), encoding="utf8").read()
    options = "\n".join('<option value="%s">%s</option>' % (c, own) for c, own, _ in LANGS)
    return shell.replace("<!--options-->", options).replace("<!--articles-->", "\n".join(article(c, rtl, parts) for c, _, rtl in LANGS))


if __name__ == "__main__":
    made = page()
    if sys.argv[1:] == ["check"]:
        same = open(PAGE, encoding="utf8").read() == made
        print("The policy page is up to date." if same else "docs/privacy-policy.html is out of date: run tools/policy.py")
        sys.exit(0 if same else 1)
    with open(PAGE, "w", encoding="utf8") as f:
        f.write(made)
