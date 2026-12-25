"""tap.py [--find] text...: taps the first of these texts that is on the screen."""
import html, re, subprocess, sys
find = sys.argv[1] == "--find"
subprocess.run("rm -f /tmp/u.xml; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml /tmp/u.xml", shell=True)
x = open("/tmp/u.xml", encoding="utf8").read()
for want in sys.argv[2 if find else 1:]:
    for t, d, b in re.findall(r'text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="([^"]*)"', x):
        if want.lower() in (html.unescape(t).strip().lower(), html.unescape(d).strip().lower()):
            a, b1, c, e = map(int, re.findall(r"\d+", b))
            if not find: subprocess.run(["adb", "shell", "input", "tap", str((a + c) // 2), str((b1 + e) // 2)])
            print("OK", want); sys.exit()
print("NOT FOUND", sys.argv[1:]); sys.exit(1)
