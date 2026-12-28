"""tap.py [--find] text...: taps the first of these texts that is on the screen."""
import html, re, subprocess, sys, time
find = sys.argv[1] == "--find"
def screen():
    subprocess.run("rm -f /tmp/u.xml; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml /tmp/u.xml", shell=True)
    try: x = open("/tmp/u.xml", encoding="utf8").read()
    except OSError: return []
    return [(html.unescape(t).strip().lower(), html.unescape(d).strip().lower(), [int(n) for n in re.findall(r"\d+", b)]) for t, d, b in re.findall(r'text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="([^"]*)"', x)]
def tap(b): subprocess.run(["adb", "shell", "input", "tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2)])
for _ in range(3):
    all = screen()
    wait = [b for t, d, b in all if t == "wait"]
    if wait and any("responding" in t for t, d, b in all): tap(wait[0]); time.sleep(3); continue
    for want in sys.argv[2 if find else 1:]:
        for t, d, b in all:
            if want.lower() in (t, d):
                if not find: tap(b)
                print("OK", want); sys.exit()
    if find: break
    time.sleep(1)
print("NOT FOUND", sys.argv[1:], "| on screen:", [t or d for t, d, b in all if t or d][:25]); sys.exit(1)
