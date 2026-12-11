#!/usr/bin/env bash
# Visual QA: installs the APK on a running emulator and captures every main screen and every
# Wrapped slide in demo mode (fake data only). Usage: screenshots.sh KretaPlus.apk out-dir
set -u
APK="$1"; OUT="$2"
mkdir -p "$OUT"
PKG=hu.kretaplus.app
ACT=$PKG/.MainActivity
NOW=2026-12-09T10:12

adb wait-for-device
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell cmd uimode night yes || true
adb install -r -g "$APK" || exit 1
# Demo-mode status bar (fixed clock, full battery) where the emulator supports it.
adb shell settings put global sysui_demo_allowed 1 || true
adb shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null || true
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1012 >/dev/null || true
adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false >/dev/null || true
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null || true

shot() { # name, extra args...
  local name="$1"; shift
  adb shell am force-stop $PKG
  adb shell am start -W -n $ACT --ez uitest true "$@" >/dev/null
  sleep 4
  adb exec-out screencap -p > "$OUT/$name.png"
  local size; size=$(wc -c < "$OUT/$name.png")
  echo "$name: $size bytes"
}

shot 01-login --ez loginScreen true
shot 02-today --ez demo true --es demoNow $NOW --es startTab today
shot 03-grades --ez demo true --es demoNow $NOW --es startTab grades
shot 04-subject --ez demo true --es demoNow $NOW --es startTab grades --es route subject:matematika
shot 05-tests --ez demo true --es demoNow $NOW --es startTab tests
shot 06-test-detail --ez demo true --es demoNow $NOW --es startTab tests --es route firstTest
shot 07-inbox-homework --ez demo true --es demoNow $NOW --es startTab inbox
shot 08-inbox-absences --ez demo true --es demoNow $NOW --es startTab inbox --es inboxSection Absences
shot 09-inbox-messages --ez demo true --es demoNow $NOW --es startTab inbox --es inboxSection Messages
shot 10-message --ez demo true --es demoNow $NOW --es startTab inbox --es route firstMessage
shot 11-more --ez demo true --es demoNow $NOW --es startTab more
shot 12-debug --ez demo true --es demoNow $NOW --es startTab more --es route debug
for i in $(seq 0 12); do
  shot "$(printf 'w%02d' "$i")-wrapped-year" --ez demo true --es demoNow $NOW --es wrapped year --ei wrappedSlide "$i"
done
shot 13-alarm --ez demo true --es demoNow 2026-12-09T05:50 --ez alarmPreview true
shot 14-lock --ez demo true --es demoNow $NOW --ez lockPreview true
shot w20-wrapped-semester --ez demo true --es demoNow $NOW --es wrapped semester --ei wrappedSlide 0

# Tablet layout (side rail): same emulator at a tablet size and density.
adb shell wm size 1600x2560; adb shell wm density 320
shot t1-tablet-today --ez demo true --es demoNow $NOW --es startTab today
shot t2-tablet-grades --ez demo true --es demoNow $NOW --es startTab grades
adb shell wm size reset; adb shell wm density reset

# Crash check: the app must still be alive after all launches.
adb logcat -d -b crash > "$OUT/../crash.log" 2>/dev/null || true
if grep -q "$PKG" "$OUT/../crash.log"; then echo "App crashed:"; grep -A30 "$PKG" "$OUT/../crash.log" | head -80; exit 1; fi
ls -la "$OUT"
