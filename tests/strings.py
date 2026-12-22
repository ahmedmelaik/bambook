"""Finds every sentence of the app's screens in the Kotlin code (the English half of t(…), tr(…)), as templates: "Books: {0}".

Usage: strings.py list            prints the templates
       strings.py check           fails when a language in assets/i18n lacks one, or has a different number of {0}
"""
import glob, os, re, sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src")
CALL = re.compile(r"\b(\w+)\(")
SAY = ("tr", "t", "text")
AR = re.compile(r"[\u0600-\u06FF]")
PLAIN = re.compile(r'\s*"(?:[^"\\]|\\.)*"\s*(?:\+\s*"(?:[^"\\]|\\.)*"\s*)*$')


def skip_string(s, i):
    """i is at an opening quote; returns the place after the closing one."""
    if s.startswith('"""', i):
        return s.index('"""', i + 3) + 3
    i += 1
    while s[i] != '"':
        if s[i] == "\\":
            i += 2
        elif s.startswith("${", i):
            i = block(s, i + 1)
        else:
            i += 1
    return i + 1


def block(s, i):
    """i is at an opening bracket; returns the place after the one that closes it."""
    depth = 0
    while True:
        c = s[i]
        if c == '"':
            i = skip_string(s, i)
            continue
        if c == "'":
            i = s.index("'", i + (3 if s[i + 1] == "\\" else 2)) + 1
            continue
        if s.startswith("//", i):
            i = s.index("\n", i)
            continue
        if c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
            if depth == 0:
                return i + 1
        i += 1


def args(s, i):
    """The arguments of the call whose bracket is at i."""
    end = block(s, i)
    out, start, k = [], i + 1, i + 1
    while k < end - 1:
        c = s[k]
        if c == '"':
            k = skip_string(s, k)
        elif c in "([{":
            k = block(s, k)
        elif s.startswith("//", k):
            k = s.index("\n", k)
        elif c == ",":
            out.append(s[start:k]); k += 1; start = k
        else:
            k += 1
    last = s[start:end - 1]
    if last.strip():
        out.append(last)
    return out


ESC = {"n": "\n", "t": "\t", '"': '"', "\\": "\\", "$": "$", "'": "'"}


def template(lit):
    """The text of a string literal with {0}, {1} for what is put into it."""
    s, out, n, i = lit[1:-1], "", 0, 0
    while i < len(s):
        if s[i] == "\\":
            if s[i + 1] == "u":
                out += chr(int(s[i + 2:i + 6], 16)); i += 6
            else:
                out += ESC[s[i + 1]]; i += 2
        elif s.startswith("${", i):
            i = block(s, i + 1); out += "{%d}" % n; n += 1
        elif s[i] == "$" and i + 1 < len(s) and (s[i + 1].isalpha() or s[i + 1] == "_"):
            i += 1
            while i < len(s) and (s[i].isalnum() or s[i] == "_"):
                i += 1
            out += "{%d}" % n; n += 1
        else:
            out += s[i]; i += 1
    return out


def literals(arg):
    """The sentences an argument can be: "a", if (x) "a" else "b", "a" + x + "b"."""
    out, i = [], 0
    while i < len(arg):
        c = arg[i]
        if c == '"':
            e = skip_string(arg, i); out.append(template(arg[i:e])); i = e
        elif c == "(":  # the condition of an if holds no sentences
            i = block(arg, i) if re.search(r"\bif\s*$", arg[:i]) else i + 1
        else:
            i += 1
    return out


# Not for the screen: words the app looks for in books, font files, and the sentence a voice is tried with.
SKIP = {"the", "introduction", "The sea was unusually calm that night, and the lighthouse turned its beam slowly."}


def find():
    seen, odd = {}, []
    for f in sorted(glob.glob(ROOT + "/main/**/*.kt", recursive=True) + glob.glob(ROOT + "/full/**/*.kt", recursive=True) + glob.glob(ROOT + "/store/**/*.kt", recursive=True)):
        s = open(f, encoding="utf8").read()
        for m in CALL.finditer(s):
            if re.search(r"fun\s+$", s[:m.start()][-6:]):
                continue
            try:
                a = args(s, m.end() - 1)
            except (ValueError, IndexError, KeyError):
                continue
            if m.group(1) in SAY:
                if len(a) < 2 or not AR.search(a[0]):
                    continue
                got = literals(a[1])
                if not got:
                    odd.append((os.path.basename(f), s[:m.start()].count("\n") + 1, a))
            else:  # Error("عربي", "English"), an enum entry with both names, and the like
                got = ["".join(literals(y)) for x, y in zip(a, a[1:]) if PLAIN.match(x) and PLAIN.match(y) and AR.search(x) and not AR.search(y)]
            for t in got:
                if re.search(r"[A-Za-z]{2}", re.sub(r"\{\d\}", "", t)):
                    seen.setdefault(t, os.path.basename(f))
        for m in re.finditer(r'const val \w+_EN = ((?:\s*\+?\s*"(?:[^"\\]|\\.)*")+)', s):
            seen.setdefault("".join(literals(m.group(1))), os.path.basename(f))
    for k in [k for k in seen if k in SKIP or k.endswith(".ttf")]:
        del seen[k]
    return seen, odd


def read(path):
    out = {}
    for line in open(path, encoding="utf8"):
        line = line.rstrip("\n")
        if line and "\t" in line:
            a, b = line.split("\t", 1)
            out[a.replace("\\n", "\n")] = b.replace("\\n", "\n")
    return out


if __name__ == "__main__":
    seen, odd = find()
    if sys.argv[1:] == ["check"]:
        bad = 0
        files = sorted(glob.glob(ROOT + "/main/assets/i18n/*.txt"))
        for p in files:
            have = read(p)
            for t in seen:
                holes = lambda x: sorted(set(re.findall(r"\{\d\}", x)))
                if t not in have:
                    print(os.path.basename(p), "lacks:", repr(t)); bad += 1
                elif holes(t) != holes(have[t]):
                    print(os.path.basename(p), "has other places:", repr(t), repr(have[t])); bad += 1
        print(len(seen), "sentences,", len(files), "languages,", bad, "problems")
        sys.exit(1 if bad or not files else 0)
    for t, f in seen.items():
        print(t.replace("\n", "\\n"))
    for o in odd:
        print("ODD", o[0], o[1], str(o[2])[:200], file=sys.stderr)
