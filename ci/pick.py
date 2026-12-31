"""Taps the first photo in the system photo picker."""
import re, subprocess
subprocess.run("adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml /tmp/u.xml", shell=True)
x = open("/tmp/u.xml", encoding="utf8").read()
for d, b in re.findall(r'content-desc="([^"]*)"[^>]*?bounds="([^"]*)"', x):
    if re.search(r"(Photo|Media|صورة).*(20\d\d|taken)", d):
        a, t, c, e = map(int, re.findall(r"\d+", b))
        subprocess.run(["adb", "shell", "input", "tap", str((a + c) // 2), str((t + e) // 2)]); print("OK picked", d); break
else:
    subprocess.run(["adb", "shell", "input", "tap", "180", "1250"]); print("picked by place")
