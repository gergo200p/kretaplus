# Kréta+

A native iOS client — and an Android twin ([Android](#android-apk)) — for the Hungarian KRÉTA school system, built to feel like a premium consumer app, with two Wrapped editions: **Év Wrapped** and **Félév Wrapped**. The UI is in Hungarian.

The design concept is **Füzetmixtape**: a school notebook crossed with a mixtape. It uses grid and lined paper, red-pen circled grades, correction tape for substitutions, highlighter for "now", washi tape and grain. See [DESIGN.md](DESIGN.md) and [MOTION.md](MOTION.md).

## Screenshots

Demo mode, from the CI simulator run (full set on the [`screenshots`](../../tree/screenshots) branch).

| <img src="docs/screenshots/01-today.jpg" width="190" alt="Ma"> | <img src="docs/screenshots/03-today-timetable.jpg" width="190" alt="Órarend"> | <img src="docs/screenshots/04-grades.jpg" width="190" alt="Jegyek"> | <img src="docs/screenshots/06-grade-detail.jpg" width="190" alt="Tantárgy + mi lenne, ha"> |
|---|---|---|---|
| Ma | Órarend | Jegyek | Tantárgy + mi lenne, ha |

| <img src="docs/screenshots/08-tests.jpg" width="190" alt="Számonkérés-radar"> | <img src="docs/screenshots/10-homework.jpg" width="190" alt="Házi"> | <img src="docs/screenshots/11-absences.jpg" width="190" alt="Hiányzás"> | <img src="docs/screenshots/00-login.jpg" width="190" alt="Bejelentkezés"> |
|---|---|---|---|
| Számonkérés-radar | Házi | Hiányzás | Bejelentkezés |

### Wrapped

| <img src="docs/screenshots/w01-intro.jpg" width="190" alt="Év Wrapped intro"> | <img src="docs/screenshots/w02-lessons.jpg" width="190" alt="Órák"> | <img src="docs/screenshots/w04-mainCharacter.jpg" width="190" alt="Főszereplő"> | <img src="docs/screenshots/w07-streak.jpg" width="190" alt="Ötös-sorozat"> |
|---|---|---|---|
| Év Wrapped intro | Órák | Főszereplő | Ötös-sorozat |

| <img src="docs/screenshots/w08-hellWeek.jpg" width="190" alt="Pokoli hét"> | <img src="docs/screenshots/w12-personality.jpg" width="190" alt="Személyiség"> | <img src="docs/screenshots/w13-summary-scratched.jpg" width="190" alt="Összegzés (kaparós)"> | <img src="docs/screenshots/w-semester-01-intro.jpg" width="190" alt="Félév Wrapped"> |
|---|---|---|---|
| Pokoli hét | Személyiség | Összegzés (kaparós) | Félév Wrapped |


### Android

Demo mode on the CI emulator (full set on the [`screenshots-android`](../../tree/screenshots-android) branch).

| <img src="docs/screenshots-android/a-today.jpg" width="190" alt="Ma"> | <img src="docs/screenshots-android/a-grades.jpg" width="190" alt="Jegyek"> | <img src="docs/screenshots-android/a-widget.jpg" width="190" alt="Widgetek: dolgozat, házi"> | <img src="docs/screenshots-android/a-alarm.jpg" width="190" alt="Okos ébresztő"> |
|---|---|---|---|
| Ma | Jegyek | Widgetek: dolgozat, házi | Okos ébresztő |

| <img src="docs/screenshots-android/a-w-intro.jpg" width="190" alt="Év Wrapped"> | <img src="docs/screenshots-android/a-w-personality.jpg" width="190" alt="Személyiség"> | <img src="docs/screenshots-android/a-tests.jpg" width="190" alt="Számonkérés"> | <img src="docs/screenshots-android/a-tablet.jpg" width="190" alt="Tablet"> |
|---|---|---|---|
| Év Wrapped | Személyiség | Számonkérés-radar | Tablet (oldalsáv) |


## Repository layout

| Path | What |
|---|---|
| `KretaKit/` | Swift package: models, KRÉTA API + IdP client, `AuthManager` (token refresh, silent relogin), `SyncEngine`, Keychain store, averages and revision-plan logic, demo school year, Wrapped engine and copy. Unit tests run on Linux and macOS. |
| `App/KretaPlus/` | SwiftUI app (iOS 26): features, design system (`Design/`), Metal shaders, services (notifications, Live Activity, AlarmKit, EventKit, Face ID), App Intents. |
| `Widgets/` | Widget extension: home/lock/StandBy widgets, an interactive homework widget, a Control Center control and the Live Activity / Dynamic Island UI. |
| `Shared/` | Code compiled into both the app and the widget extension (App Group store, subject palette, intents, activity attributes). |
| `UITests/` | XCUITest screenshot suite for the visual QA loop (demo mode). |
| `project.yml` | XcodeGen spec. The `.xcodeproj` is generated in CI and never committed. |
| `android/` | Android app (Kotlin, Jetpack Compose). `kretakit/` is the Kotlin port of KretaKit (pure JVM, same fake-KRÉTA tests); `app/` is the Compose UI with the same Füzetmixtape design. |
| `.github/workflows/ci.yml` | Linux KretaKit tests → macOS (Xcode 26) KretaKit tests + unsigned IPA → simulator screenshots pushed to the `screenshots` branch. In parallel: Android core tests → signed APK (release `android-latest`) → emulator screenshots pushed to the `screenshots-android` branch. |

## Features

Status legend: ✅ built · ⚠️ built with a limitation (explained) · ⏭️ skipped (reason).

| # | SPEC feature | Status | Where / notes |
|---|---|---|---|
| 1 | Login with school search, Keychain, token refresh | ✅ | `LoginView`, `InstituteDirectory.search` (accent-insensitive, all words), manual institute code fallback. Headless PKCE login against `idp.e-kreta.hu`, plus a fallback login on KRÉTA's own page (`WebLoginView`); `KeychainCredentialStore`; `AuthManager` |
| 1 | Demo mode with a full fake school year | ✅ | `DemoData`: deterministic fake student, 13 subjects, two school years of lessons, grades, tests (incl. a hell week), homework, absences (flu week), messages, notes, class averages, substitutions and cancellations |
| 1 | Debug screen, copyable request/response log, passwords redacted | ✅ | `DebugView` + `DebugLog`/`Redactor` (unit-tested) |
| — | Sync must never die | ✅ | See *How sync stays alive* above. Stale/failing warning on Today, with the reason in the Debug log |
| 2 | Today: current/next lesson, room, live countdown | ✅ | `NowCard` with a live countdown; breaks shown as "szünet" |
| 2 | Timetable with substitutions and cancellations | ✅ | Correction tape over substitutions, red-pen strike-through on cancelled lessons |
| 2 | Next test, new grades since last open | ✅ | `NextTestSlip`, `NewGradesRow` (grades newer than the previous open) |
| 3 | Weighted averages per subject | ✅ | `Averages.weighted` (weight %, only `countsInAverage` grades) |
| 3 | Trend charts (Swift Charts) | ✅ | Subject detail: running weighted average line + grade points, plus overview sparklines |
| 3 | Class average | ✅ | `OsztalyAtlagok` endpoint; shown on the subject detail screen and in the list when available |
| 3 | (extra) what-if calculator | ✅ | "Ha kapnék egy…" on the subject detail screen |
| 4 | Test radar with day countdowns | ✅ | `RadarStrip` + list |
| 4 | Auto revision plan before each test | ✅ | `RevisionPlanner`: spreads topic review, practice and a dry run over the days left, with check-offs. Today shows a **Mai tanulás** list (`StudyAgenda`): today's step for every upcoming test, the latest missed step carried over as "elmaradt", tomorrow previewed; ticks are shared with the test page |
| 4 | Photos/notes attached to a test | ✅ | PhotosPicker; files kept in the App Group container, notes in `LocalState` |
| 5 | Homework inbox, local done-checks | ✅ | Shared with the interactive widget through the App Group |
| 5 | Export to Apple Reminders | ✅ | EventKit, into your default Reminders list, due at 18:00 the evening before |
| 5 | Absences overview | ✅ | Per subject, justified vs. unjustified, lates |
| 5 | Teacher messages inbox | ✅ | eUgyintézés postaláda list + detail (HTML → text) |
| 6 | Home, lock screen and StandBy widgets | ✅ | `TodayWidget` (small/medium/large + accessory inline/circular/rectangular; StandBy uses systemSmall), `NextTestWidget` |
| 6 | Interactive homework widget | ✅ | `HomeworkWidget` with `Button(intent: ToggleHomeworkIntent)` |
| 6 | Control Center control opening today's timetable | ✅ | `TimetableControl` (`ControlWidgetButton` + `OpenTimetableIntent`, `openAppWhenRun`) |
| 6 | App Group data sharing | ✅ | `group.hu.kretaplus.shared`, `widget.json` snapshot |
| 7 | Live Activity + Dynamic Island | ✅ | `LessonLiveActivity`: current lesson + time left (`Text(timerInterval:)`), then the next one. Started and updated locally on sync/foreground (no push server) |
| 8 | App Intents / Siri: "Mi a következő órám?", "Mikor lesz a következő dolgozat?", "Mi a házi holnapra?" | ⚠️ | All three intents and App Shortcuts exist. Apple requires the app name in every phrase, so you say e.g. "Mi a következő órám a Kréta+-ban?" |
| 9 | Smart alarm (AlarmKit) from tomorrow's first lesson | ✅ | `AlarmService`: rings N minutes (default 75) before the first non-cancelled lesson of the next school day |
| 9 | Morning brief notification | ✅ | Scheduled after each sync for the next school day (default 6:30) |
| 9 | Notifications for new grades, new tests, cancelled lessons | ✅ | Diffed on every sync (`Notifier`); local notifications only, so they arrive when a (background) sync runs |
| 10 | Offline cache, instant open | ✅ | The snapshot is cached per account in the App Group; the UI renders it before the network sync |
| 10 | Optional Face ID lock | ✅ | `BiometricLock` (LocalAuthentication, passcode fallback) |
| 10 | Multiple accounts | ✅ | Account switcher in Több; each account has its own Keychain item and cache |
| 10 | Calendar export | ✅ | Upcoming tests (with an evening-before alert) and optionally the next 2 weeks of lessons, into your default calendar; write-only access |
| 10 | Grade reveal (blurred until tapped/scratched) | ✅ | `ScratchReveal` on new grades (toggle in Több) |
| 10 | Countdowns to breaks and end of year | ✅ | `CountdownStrip` on Today (`BreakCountdown` uses the KRÉTA school calendar when present) |
| 10 | iPad sidebar layout | ✅ | `TabView` with `.sidebarAdaptable` |
| 10 | Alternate icons and accent colors | ✅ | 3 icons (Tinta, Papír, Szövegkiemelő) and 4 accents |
| 11 | Év Wrapped + Félév Wrapped, one engine | ✅ | `WrappedEngine` / `WrappedCopy` in KretaKit (unit-tested); always openable in demo mode |
| 11 | Story UI: tap right/left, hold to pause, segmented progress, swipe down to close | ✅ | `WrappedStoryView` |
| 11 | All 13 slides (intro … summary + share) | ✅ | intro, lessons, grades, main character, comeback, boss fight, streak, hell week heatmap, teacher, early bird, absences, personality (6 archetypes, each with its own drawn artwork), summary |
| 11 | 9:16 export of every slide and the summary, with a Kréta+ mark | ✅ | `ImageRenderer` at 1080×1920 |
| 11 | Previous school year in Év Wrapped | ⚠️ | KRÉTA's student API serves **only the current school year**, so Év Wrapped covers January 1 → today *as far as the synced data goes*. The intro slide states the exact period honestly. In demo mode the fake data covers the whole calendar year |


## Install (sideload)

1. Download the latest build as a plain `.ipa`: <https://github.com/gergo200p/kretaplus/releases/download/latest/KretaPlus.ipa> (every green CI run replaces it). On an iPhone, on-device signers such as Feather can import this URL directly.
2. Alternatively, open the latest green **CI** run and download the artifact **`KretaPlus.ipa`**. GitHub delivers artifacts as a zip, and the iOS Files app sometimes fails to unzip it ("Bad message"). In that case use the release link above.
3. Sideload it with a tool that re-signs it, such as AltStore, SideStore, Sideloadly or a signing service. The IPA is **unsigned** and contains the app and the widget extension (`PlugIns/KretaPlusWidgets.appex`).
4. When re-signing:
   - Keep the App Group `group.hu.kretaplus.shared`, or replace it consistently in both the app and the extension. Widgets, the homework widget's check-off button, the Control Center control and Siri answers all read the shared snapshot through it.
   - Free Apple IDs may drop App Groups or extensions. In that case the app still works, but widgets show placeholder data.
5. Open Kréta+, search for your school, and log in with your KRÉTA user name and password. To look around without an account, tap **Demó mód**.

Your credentials are stored only in the iPhone Keychain (`AfterFirstUnlockThisDeviceOnly`). Nothing is sent anywhere except to KRÉTA's own servers.

## Android (APK)

Install straight from the phone, no computer needed:

1. On the Android phone, open <https://github.com/gergo200p/kretaplus/releases/download/android-latest/KretaPlus.apk> (every green CI run replaces it).
2. When the download finishes, tap it. Android asks to allow installs from this source (Chrome / Files): allow it once, then tap **Telepítés / Install**. Play Protect may warn about an unknown developer, because the app is not from the Play Store: choose **Install anyway**.
3. Open Kréta+, search for your school and log in (or tap **Demó mód**). New builds install over the old one as an update, keeping your login.

Requires Android 8.0 or newer. Credentials are encrypted with a key held in the Android Keystore and kept in app-private storage that is excluded from backups; they only ever go to KRÉTA's own servers.

What the Android version has — the same features as the iPhone app, with the closest Android equivalent where the platform differs:

| iOS | Android |
|---|---|
| Ma / Jegyek / Számonkérés / Füzet / Több, study list, revision plans, what-if grades, test radar, notes and photos per test, homework check-off, absences, messages, multiple accounts, demo mode, debug log | Same screens, same Füzetmixtape design and fonts |
| Headless login + login on KRÉTA's own page, silent re-login, Keychain | Same flows; credentials encrypted with an Android Keystore key, excluded from backups |
| Év / Félév Wrapped, 13 slides, gestures, 9:16 export | Same, shared as a 1080×1920 PNG |
| Home / lock screen / StandBy widgets, interactive homework widget | Home-screen widgets: **Kréta+ ma** (live countdown, today's lessons), **Következő számonkérés**, interactive **Házi** (tap to tick) |
| Control Center control "Mai órarend" | Quick Settings tile **Mai órarend** (shows the next lesson) |
| Siri / App Shortcuts (next lesson, next test, homework for tomorrow) | Long-press the app icon: three shortcuts whose labels carry the current answer |
| Live Activity / Dynamic Island | Ongoing notification with a live countdown to the end of the lesson |
| AlarmKit smart alarm | Built-in alarm (exact alarm clock, rings over the lock screen with snooze), re-planned after every sync |
| Morning brief, grade/test/cancellation notifications | Same (brief at the exact chosen time) |
| Face ID lock | Fingerprint / face / PIN lock |
| Alternate icons, accent colours | Same 3 icons (Tinta, Papír, Szövegkiemelő) and 4 accents |
| Calendar export, Reminders export | `.ics` export of tests/lessons, and homework as evening-before reminders, opened in the calendar app |
| iPad sidebar | Side rail on tablets and unfolded foldables |

### How the Android build is verified

Besides the 48 core tests and the screenshots, every CI run executes [`scripts/android/functional.sh`](scripts/android/functional.sh) on an Android 14 emulator. It drives the real release APK with taps and checks the results from outside, through the UI tree, `dumpsys` and the package manager. Any failure fails the build. It covers:

| Check | How |
|---|---|
| Notifications | runs the background jobs, then reads `dumpsys notification`: new grade, new test, cancelled lesson, morning brief, live lesson countdown (ongoing) |
| Launcher shortcuts | `dumpsys shortcut`: next lesson / next test / homework |
| Interactive widget | pins **Házi** on the home screen, taps a row: "10 nyitott" → "9 nyitott", taps again → back to 10. The header (drawn in the app font) opens the app |
| Quick Settings tile | adds **Mai órarend**, clicks it, and the app opens on Ma |
| Smart alarm | schedules a real alarm, turns the screen off, waits. The phone wakes, the alarm notification rings, the full-screen page shows over the lock screen. It taps **Szundi 5 perc**: the ringing stops and a new alarm is in AlarmManager 5 minutes later |
| App icon | taps **Papír** in Több, and the launcher lists only the Papír alias. Then back to **Tinta** |
| Lock | sets a phone PIN, turns the lock on through the system prompt, cold-starts: locked, system PIN prompt, PIN → unlocked. Then enrolls a virtual fingerprint in the emulator's Settings, cold-starts and unlocks with a finger touch |
| Login screen | searches for a school, enters a made-up username and password, submits, and expects a clear answer (and the "KRÉTA saját oldalán" fallback) |
| Stability | no crash in the whole run |

The report (`functional.txt`), screenshots and UI trees are pushed to the [`screenshots-android`](https://github.com/gergo200p/kretaplus/tree/screenshots-android) branch. They contain demo data only. The system PIN and fingerprint prompts are secure windows, so their screenshots come out black. The UI trees show them.

**A real KRÉTA login can't be tested in CI.** A separate probe (`LiveProbeTests`) runs the whole login against the live servers with a made-up account. From GitHub's US machines, `idp.e-kreta.hu` does not accept connections (connect timeout) and the public school list answers 404, so KRÉTA filters non-Hungarian traffic. The login code is covered by the fake-KRÉTA tests and is the same protocol as the iOS app. The first real login happens on your phone. If it fails, the error and the "Belépés a KRÉTA saját oldalán" button are on screen, and the debug log has the details.


## Sending a debug log

**Több → Debug napló** lists every request and response (method, URL, status, timing, body excerpt), plus the sync history and token-recovery events.

- **Másolás** copies the whole log. **Megosztás** shares it as a `.txt` file.
- Passwords, tokens, refresh tokens, PKCE verifiers, authorization codes, `__RequestVerificationToken`, `Bearer` headers and anything shaped like a JWT are replaced with `‹redacted›` **before** an entry is stored. They never reach the log file.
- Your name and grades do appear in response bodies. Skim the log before posting it publicly.

## How sync stays alive

This addresses the "Firka stops syncing until you log out" problem.

- Every rotated refresh token is written to the Keychain **before** the new access token is used. The write is atomic: tokens are stored as a single JSON item.
- Token refresh is single-flight. Concurrent API calls share one refresh, so a single-use refresh token is never spent twice.
- If a refresh fails (`invalid_grant`, 400/401, or a malformed response), `AuthManager` silently runs the full headless login again with the stored credentials, persists the new tokens and retries the call.
- The login screen appears **only** when the IdP rejects the password itself, or when silent re-login is impossible (an account that logged in on KRÉTA's own page has no stored password, and a background login that breaks for a non-password reason). Network errors keep the tokens and simply mark sync as failing.
- Sync runs on launch, on every foreground and on pull-to-refresh. A `BGAppRefreshTask` handles background sync on a best-effort basis.
- The Today header shows "Szinkron: X perce". It turns into a red-pen warning strip when sync is stale (older than 6 hours) or failing. Tap it to open the Debug log, which shows the reason.
- Unit tests cover:
  - an expired token being refreshed, with the rotated token persisted
  - repeated rotations
  - concurrent single refresh
  - a failed refresh followed by silent relogin
  - a 401 followed by refresh and then relogin
  - a changed password leading to the login screen
  - a network error keeping the tokens
  - an expired token with a dead refresh token on an API call

## Decisions log

These are calls made autonomously, as the SPEC asked:

- **Headless login instead of a web view.** This uses the same PKCE flow as the official app and current open-source clients (Firka, refilc forks, kreta.js). Because the app holds the credentials, it can silently log in again when a refresh token dies, which is the core of "sync must never die". See [docs/KRETA_API.md](docs/KRETA_API.md).
- **API details come from open-source clients, not live calls.** KRÉTA blocks non-Hungarian IPs, so all tests use a fake KRÉTA (`FakeKreta`) with rotating single-use refresh tokens. Fixtures use invented names ("Teszt Elek", "Minta Tanár").
- **KretaKit builds on Linux too.** It uses pure-Swift SHA-256/HMAC for PKCE and Keychain only behind `#if canImport(Security)`, so the fast test job runs on Ubuntu in about a minute before the macOS job starts.
- **Dark mode first, light mode not themed.** The app forces dark appearance; the notebook "paper" surfaces provide the light accents.
- **One display face:** Bricolage Grotesque (OFL, from google/fonts). Four static instances are renamed "Kreta Display" and bundled. `scripts/fonts/verify_glyphs.py` checks ő/ű/Ő/Ű in CI. Body text uses the system font.
- **Grain is an overlay layer, not a shader on the content.** Applying shader effects to views that contain scroll views or text fields renders placeholders.
- **Background refresh is best-effort** (`BGAppRefreshTask`, 45 min earliest). New-grade, test and cancellation notifications are local, generated by diffing snapshots; there is no push server.
- **The Live Activity is updated locally** on sync and foreground, with a `staleDate` at the end of the lesson. `Text(timerInterval:)` keeps the countdown ticking without updates.
- **The Wrapped "school year" range** is Sep 1 – Aug 31. Semester end comes from the KRÉTA school calendar (`TanevRendje`), or falls back to January 23.
- **Wrapped autoplay is off under UI tests** (`-uitest`) so screenshots are deterministic; `-demoNow` pins "now" to a fixed morning.
- **The IPA is unsigned** with entitlements left in place for re-signing tools. Bundle IDs are `hu.kretaplus.app` and `hu.kretaplus.app.widgets`.
- **The project file is never committed.** `xcodegen generate` runs in CI.

- **CI uses `macos-26-intel` by default.** The first arm64 `macos-26` job was never picked up: GitHub reported "capacity constraints … not acquired by Runner". The image is the same macOS 26 with Xcode 26. To go back to Apple silicon, set the repository variable `MACOS_RUNNER` to `macos-26`.
- **"Main character" uses a credibility-weighted average:** `(avg·n + 4·4) / (n + 4)`. Otherwise a subject with six fives would beat one with fourteen near-perfect grades. Boss fight is the lowest plain average among the other subjects.
- **The tab bar stays expanded under UI tests.** Users get `.tabBarMinimizeBehavior(.onScrollDown)`. XCUITest can't reliably reach the other tabs once the bar shrinks to a single button. Each screenshot test also launches straight into its tab (`-startTab grades`), because tab-bar queries sometimes time out on the slow Intel CI simulator.
- **Login on KRÉTA's own page as a fallback (after a real-device report).** On a real iPhone the headless login answered "wrong username or password" for credentials that work in the official app. Maintained clients (KRETEN, whose login comes from Firka) no longer post the form in the background: they open the hosted `idp.e-kreta.hu/Account/Login` page in a web view with the Android client id, intercept the redirect to `…/oauthredirect?code=…&state=…`, check the state, and exchange the code. Kréta+ now does the same behind "Belépés a KRÉTA saját oldalán": a non-persistent `WKWebView`, a fresh PKCE pair per attempt, and only KRÉTA hosts inside the sheet. The headless login stays as the first option because it keeps silent re-login working. Its errors are no longer all reported as a wrong password: only KRÉTA's own error message on the login page counts as one; a bounce back to the login page or a 400/403 is a "protocol" error that points to the KRÉTA-page login. A web-login account stores no password, so when its refresh token dies the app asks for the KRÉTA page again instead of failing silently. The client id is now `kreta-ellenorzo-student-mobile-android` for both flows.
- **The debug log is reachable from the login screen.** Without it, a failed school list or login before the first sign-in left nothing to send.
- **Revision plans are anchored to the announcement day.** The plan used to be recomputed from today, so every morning restarted at step one ("Füzet átfutása"). Now day 1 is the day the test was announced (or the start of the 3–6 day window), and the steps stay put: the notebook pass on day 1, the quick review the day before. The latest step that wasn't ticked off shows up on Today as "elmaradt" until the test is over; only one per test, so installing the app a week before a témazáró doesn't greet you with a wall of missed rows.

### Android decisions

- **A Kotlin port, not a cross-platform rewrite.** `android/kretakit` mirrors KretaKit file by file (auth, PKCE, sync, logic, demo year, Wrapped engine and copy) with the same fake-KRÉTA tests (48), so both apps behave the same. The UI is Jetpack Compose with the Füzetmixtape tokens, the same Bricolage Grotesque instances and hand-drawn pen strokes.
- **Versions:** Kotlin 2.2, Android Gradle Plugin 8.11, Compose BOM 2025.06, compile/target SDK 35, min SDK 26 (Android 8.0, needed for the Keystore AES-GCM key and adaptive icons).
- **The APK is built only in CI.** The core module builds anywhere (`./gradlew -Pcore-only :kretakit:test`), the app needs the Android SDK.
- **Signing:** one stable key, so new builds install as updates. If the repository secrets `KRETAPLUS_KEYSTORE_B64` (base64 of a .jks with alias `kretaplus`) and `KRETAPLUS_KEYSTORE_PASSWORD` exist, CI uses them. Otherwise CI generates a key once and keeps it in the GitHub Actions cache (never in git). GitHub drops a cache that is unused for 7 days; if that happens a new key is generated and the next APK has to be installed after uninstalling the old one. Adding the secrets avoids that.
- **Separate release tag `android-latest`,** because the iOS job recreates `latest` on every run.
- **Screenshots come from a real emulator** (API 34, Pixel 7 profile) driven by launch extras (`--ez demo true --es demoNow … --es startTab … --es route … --es wrapped year --ei wrappedSlide N`), the Android twin of the iOS UI-test arguments. Animations are off there, so every animation shows its final frame.
- **Background refresh:** WorkManager, hourly, only with a network (Android may delay it on battery saver). The morning brief, the alarm and the widgets' lesson-boundary refresh are separate exact/inexact alarms, re-planned after every sync and on reboot.
- **Smart alarm** is the app's own alarm clock (`AlarmManager.setAlarmClock`, shown in the status bar like any alarm), with a full-screen ringing screen over the lock screen, "Szundi 5 perc" and "Leállítás". It uses `USE_EXACT_ALARM` (Android 13+), which alarm apps get without asking.
- **Calendar and reminders:** `.ics` files opened in the calendar app (or shared), instead of writing into calendars directly, which would need calendar permissions. Android has no system Reminders app, so homework becomes 15-minute events at 18:00 the evening before, each with an alert.
- **Widget fonts.** Android widgets are RemoteViews, and text views there can't use the app's font. So the big display texts (headings, the days-until-test number, the next-lesson time, "Mára ennyi.") are drawn with Bricolage Grotesque into bitmaps, with the text as their accessibility label. Small body text and the live countdown (a Chronometer, which has to stay a live view to tick) use the system font. Colours, layout and copy match the iOS widgets. There is no lock-screen widget surface on current Android phones, so the lock-screen and StandBy variants have no counterpart. The ongoing lesson notification shows on the lock screen instead.
- **Full-screen alarm on Android 14+** needs the "full-screen notifications" permission. Sideloaded apps normally have it (verified on the emulator). If a phone denies it, Több → Okos ébresztő says so and offers a button to the setting. The alarm still rings as a notification.
- **Siri phrases → app shortcuts.** Android has no equivalent of App Intents that a sideloaded app can register with the assistant, so the three answers live in the launcher shortcuts (long-press the icon) and on the Today screen.
