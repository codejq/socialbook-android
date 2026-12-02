#!/usr/bin/env bash
set -x
OUT=screenshots; mkdir -p "$OUT"
PKG=com.piisoft.socialbook
adb install -r "$(find out -name '*.apk' | head -1)"
shot() { sleep "${2:-5}"; adb exec-out screencap -p > "$OUT/$1.png"; }
openit() { adb shell am force-stop "$PKG"; adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1; sleep 6; python3 tools/ui.py tap-text "$1"; }
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
shot 01_home 8
openit "Facebook";  shot 02_facebook 20
openit "Telegram";  shot 03_telegram 25
openit "Messenger"; shot 04_messenger 25
openit "WhatsApp";  shot 05_whatsapp 40
ls -la "$OUT"
