#!/usr/bin/env bash
set -x
OUT=screenshots; mkdir -p "$OUT"
PKG=com.piisoft.socialbook
adb install -r "$(find out -name '*.apk' | head -1)"
shot() { sleep "${2:-5}"; adb exec-out screencap -p > "$OUT/$1.png"; }
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
shot 01_home 8
python3 tools/ui.py tap-text "WhatsApp";  shot 02_whatsapp 25; adb shell input keyevent KEYCODE_BACK; sleep 2
python3 tools/ui.py tap-text "Messenger"; shot 03_messenger 20; adb shell input keyevent KEYCODE_BACK; sleep 2
python3 tools/ui.py tap-text "Facebook";  shot 04_facebook 15; adb shell input keyevent KEYCODE_BACK; sleep 2
python3 tools/ui.py tap-text "Telegram";  shot 05_telegram 20; adb shell input keyevent KEYCODE_BACK; sleep 2
ls -la "$OUT"
