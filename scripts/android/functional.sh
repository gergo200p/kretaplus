#!/usr/bin/env bash
# Functional on-device test: runs after screenshots.sh on the same emulator (APK installed, demo
# data only). Every check drives the real app the way a user would (taps on the home-screen widget,
# the Quick Settings tile, the alarm page, the system PIN prompt) and verifies the outcome from
# outside: the UI tree, dumpsys, the package manager. Any FAIL fails the CI job.
# Usage: functional.sh out-dir
set -u
OUT="$1"
mkdir -p "$OUT"
PKG=hu.kretaplus.app
ACT=$PKG/.MainActivity
NOW=2026-12-09T10:12
TMP=$(mktemp -d)
REPORT="$OUT/functional.txt"
: > "$REPORT"
FAILS=0

log() { echo "$*" | tee -a "$REPORT"; }
pass() { log "PASS  $*"; }
fail() { log "FAIL  $*"; FAILS=$((FAILS + 1)); }
warn() { log "WARN  $*"; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
# UI tree, one node per line (retries: a ticking widget can keep uiautomator from going idle)
dump() {
  for _ in 1 2 3 4; do
    adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    if adb shell cat /sdcard/ui.xml 2>/dev/null | tr '>' '\n' > "$TMP/ui.txt" && grep -q "bounds=" "$TMP/ui.txt"; then return 0; fi
    sleep 1
  done
  : > "$TMP/ui.txt"; return 1
}
has() { dump; grep -qF -- "$1" "$TMP/ui.txt"; }                     # text or content-desc anywhere on screen
center() { # first node line of the last dump matching an ERE → "x y"
  local b; b=$(grep -E -- "$1" "$TMP/ui.txt" | head -1 | grep -o 'bounds="[^"]*"' | tr -dc '0-9,[]' | tr '[],' '   ')
  [ -n "$b" ] || return 1
  set -- $b; echo "$(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))"
}
tap() { # ERE on a node line; dumps first; retries
  for _ in 1 2 3 4 5; do
    dump; local c; if c=$(center "$1"); then adb shell input tap $c; return 0; fi; sleep 1
  done
  return 1
}
scroll_to() { # scroll the current screen until a node matches the ERE
  for _ in $(seq 1 12); do
    dump; center "$1" >/dev/null && return 0
    adb shell input swipe 540 1700 540 900 250; sleep 1
  done
  return 1
}
resumed() { adb shell dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | head -1; }
launch() { adb shell am start -W -n $ACT "$@" >/dev/null; sleep 3; }
wake() { adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard >/dev/null 2>&1; sleep 1; }

adb wait-for-device
adb shell settings put system screen_off_timeout 1800000
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb logcat -c
wake
log "Kréta+ funkcionális teszt — $(date -u '+%Y-%m-%d %H:%M UTC'), $(adb shell getprop ro.product.model | tr -d '\r'), Android $(adb shell getprop ro.build.version.release | tr -d '\r')"

# ——— 1. Background jobs → real notifications ———
adb shell am force-stop $PKG
launch --ez uitest true --ez demo true --es demoNow $NOW --es startTab today --ez qaServices true
sleep 2
adb shell dumpsys notification --noredact > "$TMP/notif.txt"
for want in "Új jegy:" "Új számonkérés:" "Elmarad:" "Reggeli összefoglaló" "Utána:"; do
  if grep -qF -- "$want" "$TMP/notif.txt"; then pass "értesítés megjelent: „$want…”"; else fail "nincs értesítés: „$want…”"; fi
done
grep -q "pkg=$PKG.*id=4242" "$TMP/notif.txt" && pass "élő óra értesítés (visszaszámláló, folyamatos) fent van" || fail "élő óra értesítés hiányzik"
adb shell cmd statusbar expand-notifications; sleep 2; shot f01-notifications; adb shell cmd statusbar collapse; sleep 1

# ——— 2. Launcher shortcuts (long-press icon / Assistant) ———
adb shell dumpsys shortcut > "$TMP/sc.txt"
for id in next-lesson next-test homework; do
  grep -q "id=$id" "$TMP/sc.txt" && pass "ikon-parancsikon: $id" || fail "hiányzó ikon-parancsikon: $id"
done

# ——— 3. Home-screen widget: tick a homework on the widget itself ———
adb shell am start -W -n $ACT --ez uitest true --ez demo true --es demoNow $NOW --es pinWidget homework >/dev/null
sleep 2
tap 'text="(Add to home screen|Add automatically|Add)"' || warn "nem találtam a widget-hozzáadás gombot"
sleep 3; adb shell input keyevent KEYCODE_HOME; sleep 4
count() { dump; grep -oE '[0-9]+ nyitott' "$TMP/ui.txt" | head -1 | grep -oE '^[0-9]+'; }
n0=$(count)
if [ -z "$n0" ]; then
  fail "a Házi widget nem látszik a kezdőképernyőn"; shot f02-widget-missing
else
  shot f02-widget-before
  r=$(awk '/nyitott/{f=1;next} f && /text="[^"]+ · /{print; exit}' "$TMP/ui.txt" | grep -o 'bounds="[^"]*"' | tr -dc '0-9,[]' | tr '[],' '   ')
  set -- $r; adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); sleep 4
  n1=$(count); shot f03-widget-ticked
  if [ "$n1" = "$((n0 - 1))" ]; then pass "widget: házi kipipálva a kezdőképernyőn ($n0 → $n1 nyitott)"; else fail "widget koppintás: $n0 → ${n1:-?} nyitott (várt: $((n0 - 1)))"; fi
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); sleep 4
  n2=$(count)
  if [ "$n2" = "$n0" ]; then pass "widget: pipa visszavonva ($n1 → $n2)"; else fail "widget visszavonás: $n1 → ${n2:-?} (várt: $n0)"; fi
  adb shell am force-stop $PKG; adb shell input keyevent KEYCODE_HOME; sleep 2
  if tap 'content-desc="Házi"'; then
    sleep 4
    resumed | grep -q MainActivity && pass "widget fejléc megnyitja az appot" || fail "widget fejléc: nem nyílt meg az app ($(resumed))"
  else fail "widget fejléc (Házi, az app saját betűjével rajzolva) nem található"; fi
fi

# ——— 4. Quick Settings tile ———
adb shell am force-stop $PKG; adb shell input keyevent KEYCODE_HOME; sleep 1
adb shell cmd statusbar add-tile $PKG/.TimetableTileService >/dev/null 2>&1
adb shell cmd statusbar expand-settings; sleep 3
if has "Mai órarend"; then pass "gyorsbeállítás-csempe látszik (Mai órarend)"; else warn "a csempe nem az első oldalon látszik"; fi
shot f04-qs-tile
adb shell cmd statusbar click-tile $PKG/.TimetableTileService; sleep 5
resumed | grep -q MainActivity && pass "csempe koppintás megnyitja a Ma nézetet" || fail "csempe koppintás: nem nyílt meg az app ($(resumed))"
adb shell cmd statusbar collapse

# ——— 5. Smart alarm: rings with the screen off, snooze works ———
adb shell am force-stop $PKG
adb shell appops get $PKG USE_FULL_SCREEN_INTENT | tee -a "$REPORT"
launch --ez uitest true --ez demo true --es demoNow 2026-12-09T05:50 --es startTab today --ei qaAlarmIn 25
adb shell dumpsys alarm > "$TMP/alarm.txt"
grep -q "$PKG.ALARM" "$TMP/alarm.txt" && pass "ébresztő beütemezve az AlarmManagerben" || fail "ébresztő nincs az AlarmManagerben"
adb shell input keyevent KEYCODE_HOME; sleep 1
adb shell input keyevent KEYCODE_SLEEP; sleep 2
adb shell dumpsys power | grep -q "mWakefulness=Asleep" && pass "képernyő kikapcsolva" || warn "képernyő nem aludt el"
sleep 32
adb shell dumpsys power | grep -q "mWakefulness=Awake" && pass "ébresztő: a telefon felébredt" || fail "ébresztő: a képernyő nem kapcsolt be"
adb shell dumpsys notification --noredact > "$TMP/notif.txt"
grep -q "pkg=$PKG.*id=5151" "$TMP/notif.txt" && pass "ébresztő értesítés szól (csatorna: alarm, ismétlődő hang)" || fail "nincs ébresztő értesítés"
sleep 2
resumed | grep -q AlarmActivity && pass "teljes képernyős ébresztő oldal a zár fölött" || fail "nem jelent meg az ébresztő oldal ($(resumed))"
shot f05-alarm-ringing
adb logcat -c
if tap '="Szundi 5 perc"'; then
  sleep 3
  adb shell dumpsys notification --noredact | grep -q "pkg=$PKG.*id=5151" && fail "szundi után is szól" || pass "szundi: elhallgatott"
  adb logcat -d -s KretaPlus | grep -E "alarm scheduled in (29[0-9]|30[0-9]) s" > /dev/null && pass "szundi: új ébresztés 5 perc múlva" || fail "szundi: nincs újraütemezés ($(adb logcat -d -s KretaPlus | tail -2 | tr '\n' ' '))"
  adb shell dumpsys alarm | grep -q "$PKG.ALARM" && pass "szundi ébresztés bent van az AlarmManagerben" || fail "szundi ébresztés hiányzik"
else
  fail "nincs Szundi gomb"
fi
wake

# ——— 6. Alternate app icon (Beállítások → Alkalmazásikon) ———
adb shell am force-stop $PKG
launch --ez uitest true --ez demo true --es demoNow $NOW --es startTab more
launchers() { adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER $PKG | grep -o "Launcher[A-Za-z]*" | tr '\n' ' '; }
if scroll_to '="Papír"' && tap '="Papír"'; then
  sleep 3; l=$(launchers)
  [ "$l" = "LauncherPaper " ] && pass "ikoncsere: a kezdőképernyőn a Papír ikon ($l)" || fail "ikoncsere: aktív launcher-ek: $l"
  adb shell input keyevent KEYCODE_HOME; sleep 2; adb shell input swipe 540 2000 540 600 300; sleep 3; shot f06-icon-paper-drawer
  adb shell input keyevent KEYCODE_HOME; sleep 1
  launch --ez uitest true --ez demo true --es demoNow $NOW --es startTab more
  scroll_to '="Tinta"' && tap '="Tinta"'; sleep 3; l=$(launchers)
  [ "$l" = "LauncherInk " ] && pass "ikoncsere vissza: Tinta" || fail "ikon visszaállítás: $l"
else
  fail "nem találom az Alkalmazásikon választót"
fi

# ——— 7. Lock with the phone's PIN (BiometricPrompt: fingerprint/face, PIN fallback) ———
adb shell locksettings set-pin 1234 >/dev/null
adb shell am force-stop $PKG
launch --ez uitest true --ez demo true --es demoNow $NOW --es startTab more
if scroll_to '="Zárolás ujjlenyomattal / PIN-kóddal' && tap '="Zárolás ujjlenyomattal / PIN-kóddal'; then
  sleep 3; shot f07-lock-enable-prompt
  adb shell input text 1234; adb shell input keyevent 66; sleep 3
  # Cold start like a user: no test flags → the app locks and asks right away.
  adb shell am force-stop $PKG
  adb shell am start -W -n $ACT >/dev/null; sleep 4
  shot f08-lock-prompt
  if has "ZÁROLVA"; then pass "zárolás: hidegindításkor zárva, a rendszer PIN-t kér"; else fail "zárolás: nem zárt le indításkor"; fi
  adb shell input text 1234; adb shell input keyevent 66; sleep 4
  shot f09-unlocked
  if has "ZÁROLVA"; then fail "zárolás: helyes PIN után is zárva"; else pass "zárolás: helyes PIN-nel feloldva"; fi

  # Fingerprint: enroll a virtual finger in the emulator's Settings, then unlock with a touch.
  adb shell am start -a android.settings.FINGERPRINT_ENROLL >/dev/null 2>&1 || adb shell am start -a android.settings.SECURITY_SETTINGS >/dev/null
  sleep 3
  enrolled=0
  for i in $(seq 1 40); do
    if adb shell dumpsys fingerprint 2>/dev/null | grep -qE '"count":[1-9]'; then enrolled=1; break; fi
    dump
    if grep -qiE 'password="true"|Re-enter your PIN|Confirm your PIN|Enter your PIN' "$TMP/ui.txt" && ! grep -qiE 'text="(Touch|Lift|Put your finger|Keep)' "$TMP/ui.txt"; then
      adb shell input text 1234; adb shell input keyevent 66; sleep 2; continue
    fi
    tapped=0
    for b in "Done" "I agree" "Agree" "More" "Next" "Start" "Continue" "OK"; do
      if c=$(center "text=\"$b\""); then adb shell input tap $c; tapped=1; break; fi
    done
    adb -e emu finger touch 1 >/dev/null 2>&1; sleep 1
    [ "$tapped" = 1 ] && sleep 1
  done
  shot f10-fingerprint-enroll
  if [ "$enrolled" = 1 ]; then
    pass "ujjlenyomat regisztrálva az emulátorban"
    adb shell input keyevent KEYCODE_HOME
    adb shell am force-stop $PKG
    adb shell am start -W -n $ACT >/dev/null; sleep 4
    shot f11-fingerprint-prompt
    if has "ZÁROLVA"; then pass "zárolás: hidegindításkor zárva (ujjlenyomat-kérés)"; else fail "zárolás: nem zárt le (ujjlenyomat)"; fi
    adb -e emu finger touch 1 >/dev/null 2>&1; sleep 4
    shot f12-fingerprint-unlocked
    if has "ZÁROLVA"; then fail "ujjlenyomat: nem oldotta fel"; else pass "zárolás: ujjlenyomattal feloldva"; fi
  else
    warn "ujjlenyomat: a regisztráció az emulátor Beállításaiban nem sikerült, csak a PIN-út tesztelt"
  fi
  launch --ez uitest true --ez demo true --es demoNow $NOW --es startTab more
  scroll_to '="Zárolás ujjlenyomattal / PIN-kóddal' && tap '="Zárolás ujjlenyomattal / PIN-kóddal'; sleep 1
else
  fail "nem találom a zárolás kapcsolót"
fi
adb shell locksettings clear --old 1234 >/dev/null
wake

# ——— 8. Real KRÉTA login screen against the live servers (made-up account) ———
adb shell am force-stop $PKG
launch --ez uitest true --ez loginScreen true
sleep 6
if tap '="Iskola neve, városa vagy azonosítója"'; then
  adb shell input text Budapest; sleep 3
  dump
  if c=$(center 'Budapest · [A-Za-z0-9]+'); then adb shell input tap $c; picked=1
  elif b=$(grep -E '="Budapest"' "$TMP/ui.txt" | head -1 | grep -o 'bounds="[^"]*"' | tr -dc '0-9,[]' | tr '[],' '   ') && [ -n "$b" ]; then
    set -- $b; adb shell input tap 540 $(( $4 + 90 )); picked=1   # first result row, right under the search field
  else picked=0; fi
  if [ "$picked" = 1 ]; then
    sleep 2
    tap '="Felhasználónév \(oktatási azonosító\)"' && adb shell input text "kretaplus-probe-$RANDOM"
    adb shell input keyevent KEYCODE_BACK; sleep 1
    tap '="Jelszó"' && adb shell input text "Probe$RANDOM$RANDOM"
    adb shell input keyevent 66
    verdict=""
    for _ in $(seq 1 20); do
      sleep 2; dump
      if grep -q "hibás a felhasználónév" "$TMP/ui.txt"; then verdict=ok; break; fi
      if grep -q "nem sikerült belépni" "$TMP/ui.txt"; then verdict=$(grep -o 'text="A háttérben[^"]*"' "$TMP/ui.txt" | head -1); break; fi
    done
    shot f13-login-live
    if [ "$verdict" = ok ]; then pass "élő KRÉTA: az appból indított belépés végigment, a KRÉTA a kitalált jelszót utasította el"
    else warn "élő KRÉTA belépés: ${verdict:-nincs válasz 40 s alatt} (lehet földrajzi szűrés a CI gépre)"; fi
    if tap '="Belépés a KRÉTA saját oldalán'; then sleep 10; shot f14-kreta-page
      resumed | grep -q MainActivity && pass "a KRÉTA saját belépőoldala megnyílt az appban" || fail "KRÉTA oldal: az app nem fut"
    fi
  else
    warn "élő KRÉTA: nem jött meg az iskolalista ($(grep -o 'text="Az iskolalista[^"]*"' "$TMP/ui.txt" | head -1))"; shot f13-login-live
  fi
else
  fail "a belépőképernyő nem jelent meg"
fi

# ——— Crash check ———
adb logcat -d -b crash > "$TMP/crash.log" 2>/dev/null || true
if grep -q "$PKG" "$TMP/crash.log"; then fail "összeomlás:"; grep -A20 "$PKG" "$TMP/crash.log" | head -40 | tee -a "$REPORT"; else pass "nem volt összeomlás"; fi

log ""
log "Összesen: $(grep -c '^PASS' "$REPORT") PASS, $FAILS FAIL, $(grep -c '^WARN' "$REPORT") WARN"
[ "$FAILS" -eq 0 ]
