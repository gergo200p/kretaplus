# Kréta+ Android visual QA screenshots

Build: 94bf88f6f3267ffd5d0e1180f0ab5b11bfd412ca · run 48780782895 · 2026-12-11T12:37Z · demo mode, fake data

### 01-login.png
<img src="01-login.png" width="300">

### 02-today.png
<img src="02-today.png" width="300">

### 03-grades.png
<img src="03-grades.png" width="300">

### 04-subject.png
<img src="04-subject.png" width="300">

### 05-tests.png
<img src="05-tests.png" width="300">

### 06-test-detail.png
<img src="06-test-detail.png" width="300">

### 07-inbox-homework.png
<img src="07-inbox-homework.png" width="300">

### 08-inbox-absences.png
<img src="08-inbox-absences.png" width="300">

### 09-inbox-messages.png
<img src="09-inbox-messages.png" width="300">

### 10-message.png
<img src="10-message.png" width="300">

### 11-more.png
<img src="11-more.png" width="300">

### 12-debug.png
<img src="12-debug.png" width="300">

### 13-alarm.png
<img src="13-alarm.png" width="300">

### 14-lock.png
<img src="14-lock.png" width="300">

### 15-widget-1-nexttest.png
<img src="15-widget-1-nexttest.png" width="300">

### 15-widget-2-homework.png
<img src="15-widget-2-homework.png" width="300">

### 15-widget-3-today.png
<img src="15-widget-3-today.png" width="300">

### t1-tablet-today.png
<img src="t1-tablet-today.png" width="300">

### t2-tablet-grades.png
<img src="t2-tablet-grades.png" width="300">

### w00-wrapped-year.png
<img src="w00-wrapped-year.png" width="300">

### w01-wrapped-year.png
<img src="w01-wrapped-year.png" width="300">

### w02-wrapped-year.png
<img src="w02-wrapped-year.png" width="300">

### w03-wrapped-year.png
<img src="w03-wrapped-year.png" width="300">

### w04-wrapped-year.png
<img src="w04-wrapped-year.png" width="300">

### w05-wrapped-year.png
<img src="w05-wrapped-year.png" width="300">

### w06-wrapped-year.png
<img src="w06-wrapped-year.png" width="300">

### w07-wrapped-year.png
<img src="w07-wrapped-year.png" width="300">

### w08-wrapped-year.png
<img src="w08-wrapped-year.png" width="300">

### w09-wrapped-year.png
<img src="w09-wrapped-year.png" width="300">

### w10-wrapped-year.png
<img src="w10-wrapped-year.png" width="300">

### w11-wrapped-year.png
<img src="w11-wrapped-year.png" width="300">

### w12-wrapped-year.png
<img src="w12-wrapped-year.png" width="300">

### w20-wrapped-semester.png
<img src="w20-wrapped-semester.png" width="300">

## Functional test (on the emulator)

```
Kréta+ funkcionális teszt — 2026-12-11 12:31 UTC, sdk_gphone64_x86_64, Android 14
PASS  értesítés megjelent: „Új jegy:…”
PASS  értesítés megjelent: „Új számonkérés:…”
PASS  értesítés megjelent: „Elmarad:…”
PASS  értesítés megjelent: „Reggeli összefoglaló…”
PASS  értesítés megjelent: „Utána:…”
PASS  élő óra értesítés (visszaszámláló, folyamatos) fent van
PASS  ikon-parancsikon: next-lesson
PASS  ikon-parancsikon: next-test
PASS  ikon-parancsikon: homework
      kezdőképernyő: com.google.android.apps.nexuslauncher (alaphelyzetbe állítva)
      widget sor koppintás: 289,322 (fejléc alja: 266)
PASS  widget: házi kipipálva a kezdőképernyőn (10 → 9 nyitott)
PASS  widget: pipa visszavonva (9 → 10)
PASS  widget fejléc az app saját betűjével (kép, akadálymentes felirattal: Házi)
PASS  widget fejléc megnyitja az appot
WARN  a csempe nem az első oldalon látszik
PASS  csempe koppintás megnyitja a Ma nézetet
Uid mode: USE_FULL_SCREEN_INTENT: allow
PASS  ébresztő beütemezve az AlarmManagerben
PASS  képernyő kikapcsolva
PASS  ébresztő: a telefon felébredt
PASS  ébresztő értesítés szól (csatorna: alarm, ismétlődő hang)
PASS  teljes képernyős ébresztő oldal a zár fölött
PASS  szundi: elhallgatott
PASS  szundi: új ébresztés 5 perc múlva
PASS  szundi ébresztés bent van az AlarmManagerben
PASS  ikoncsere: a kezdőképernyőn a Papír ikon (LauncherPaper )
PASS  ikoncsere vissza: Tinta
PASS  zárolás bekapcsolva (a rendszer PIN-kérése után)
PASS  zárolás: hidegindításkor zárva, a rendszer PIN-t kér
PASS  zárolás: helyes PIN-nel feloldva, az app tartalma látszik
PASS  ujjlenyomat regisztrálva az emulátorban
PASS  zárolás: hidegindításkor zárva (ujjlenyomat-kérés)
PASS  zárolás: ujjlenyomattal feloldva
WARN  élő KRÉTA: az iskolalista nem érhető el erről a gépről (az app a kézi kód mezőt kínálja)
PASS  belépés: iskola kiválasztva, jön a felhasználónév/jelszó
PASS  belépés: a hibát érthetően kiírja és felkínálja a KRÉTA saját oldalát
WARN  élő KRÉTA válasz: text="A háttérben nem sikerült belépni (Network(detail=java.net.SocketTimeoutException: failed to connect to idp.e-kreta.hu/84.206.125.44 (port 443) from /10.0.2.16 (port 39604) after 20000ms)). Lépj be a KRÉTA saját oldalán — lent a gomb."
PASS  a KRÉTA saját belépőoldala megnyílt az appban (WebView)
PASS  nem volt összeomlás

Összesen: 34 PASS, 0 FAIL, 3 WARN
```

### functional/f01-notifications.png
<img src="functional/f01-notifications.png" width="300">

### functional/f02-widget-before.png
<img src="functional/f02-widget-before.png" width="300">

### functional/f03-widget-ticked.png
<img src="functional/f03-widget-ticked.png" width="300">

### functional/f04-qs-tile.png
<img src="functional/f04-qs-tile.png" width="300">

### functional/f05-alarm-ringing.png
<img src="functional/f05-alarm-ringing.png" width="300">

### functional/f06-icon-paper-drawer.png
<img src="functional/f06-icon-paper-drawer.png" width="300">

### functional/f07-lock-enable-prompt.png
<img src="functional/f07-lock-enable-prompt.png" width="300">

### functional/f08-lock-prompt.png
<img src="functional/f08-lock-prompt.png" width="300">

### functional/f09-unlocked.png
<img src="functional/f09-unlocked.png" width="300">

### functional/f10-fingerprint-enroll.png
<img src="functional/f10-fingerprint-enroll.png" width="300">

### functional/f11-fingerprint-prompt.png
<img src="functional/f11-fingerprint-prompt.png" width="300">

### functional/f12-fingerprint-unlocked.png
<img src="functional/f12-fingerprint-unlocked.png" width="300">

### functional/f13-login-live.png
<img src="functional/f13-login-live.png" width="300">

### functional/f14-kreta-page.png
<img src="functional/f14-kreta-page.png" width="300">

