#!/usr/bin/env bash
set -x
OUT=screenshots; mkdir -p "$OUT"
PKG=com.piisoft.socialbook
adb install -r "$(find out -name '*.apk' | head -1)"
shot() { sleep "${2:-5}"; adb exec-out screencap -p > "$OUT/$1.png"; }
openit() { adb shell am force-stop "$PKG"; adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1; sleep 6; python3 tools/ui.py tap-text "$1"; }
for pkg in $(adb shell ime list -s | tr -d '
' | cut -d/ -f1); do adb shell pm disable-user --user 0 "$pkg"; done
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
shot 01_home 8

openit "Facebook";  shot 02_facebook 20
openit "Telegram";  shot 03_telegram 25
openit "Messenger"; shot 04_messenger 25
openit "WhatsApp";  shot 05_whatsapp 40
adb shell am force-stop "$PKG"; adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1; sleep 5
# App lock: set PIN 1234 and self-destruct PIN 9999, then relaunch to show the lock screen.
python3 tools/ui.py tap-cls ImageButton; sleep 1; python3 tools/ui.py tap-exact "App lock"; sleep 2; shot 06_lock_settings 1
python3 tools/ui.py tap-exact "Set PIN"; sleep 1; python3 tools/ui.py tap-edit 0; adb shell input text 1234; python3 tools/ui.py tap-edit 1; adb shell input text 1234; python3 tools/ui.py tap-exact "Save"; sleep 2
python3 tools/ui.py tap-exact "Set self-destruct PIN"; sleep 1; python3 tools/ui.py tap-edit 0; adb shell input text 9999; python3 tools/ui.py tap-edit 1; adb shell input text 9999; python3 tools/ui.py tap-exact "Save"; sleep 2
shot 07_lock_settings_on 1
adb shell am force-stop "$PKG"; adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1; shot 08_lock_screen 5
adb shell input text 1111; python3 tools/ui.py tap-exact "Unlock"; shot 09_wrong_pin 2
adb shell input text 1234; python3 tools/ui.py tap-exact "Unlock"; sleep 3
ls -la "$OUT"
