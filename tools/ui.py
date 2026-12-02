#!/usr/bin/env python3
"""Tiny uiautomator helper for the emulator job.
usage: ui.py tap-text "<text>" | tap-edit <n> | list"""
import re, subprocess, sys, time

def dump():
    subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True)
    return subprocess.run(["adb", "exec-out", "cat", "/sdcard/ui.xml"], capture_output=True, text=True).stdout

def nodes(xml):
    for m in re.finditer(r"<node [^>]*>", xml):
        n = m.group(0)
        g = lambda k: (re.search(k + r'="([^"]*)"', n) or [None, ""])[1]
        b = list(map(int, re.findall(r"\d+", g("bounds")))) or [0, 0, 0, 0]
        yield {"text": g("text"), "desc": g("content-desc"), "cls": g("class"), "id": g("resource-id"), "b": b}

def tap(n):
    x1, y1, x2, y2 = n["b"]
    subprocess.run(["adb", "shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2)])

cmd = sys.argv[1]
for attempt in range(6):
    ns = list(nodes(dump()))
    if cmd == "list":
        for n in ns:
            if n["text"] or n["desc"]: print(n)
        break
    if cmd == "tap-text":
        want = sys.argv[2].lower()
        hit = [n for n in ns if want in (n["text"] + " " + n["desc"]).lower()]
        hit.sort(key=lambda n: 0 if n["cls"].endswith("Button") else 1)
        if hit: tap(hit[0]); print("tapped", hit[0]["text"] or hit[0]["desc"]); break
    if cmd == "tap-id":
        hit = [n for n in ns if n["id"].endswith(":id/" + sys.argv[2])]
        if hit: tap(hit[0]); print("tapped id", sys.argv[2]); break
        subprocess.run(["adb", "shell", "input", "swipe", "540", "1500", "540", "900", "300"])
    if cmd == "tap-exact":
        hit = [n for n in ns if n["text"] == sys.argv[2]]
        if hit: tap(hit[0]); print("tapped", hit[0]["text"]); break
    if cmd == "tap-cls":
        hit = [n for n in ns if sys.argv[2] in n["cls"]]
        if hit: tap(hit[0]); print("tapped", hit[0]["cls"]); break
    if cmd == "tap-edit":
        eds = [n for n in ns if n["cls"] == "android.widget.EditText"]
        i = int(sys.argv[2])
        if len(eds) > i: tap(eds[i]); print("tapped edit", i); break
    time.sleep(3)
else:
    print("not found:", sys.argv[1:])
