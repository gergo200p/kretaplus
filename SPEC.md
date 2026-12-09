Save this entire message verbatim as SPEC.md, commit and push it, reply "SPEC saved" and stop. Don't start building until I send /goal.

# Kréta+ — SPEC

## What
A native iOS client for the Hungarian KRÉTA school system that feels like a premium consumer app, plus Spotify-Wrapped-level "Év Wrapped" and "Félév Wrapped". UI language: Hungarian. This repo is PUBLIC.

## Hard constraints
- No Xcode here (Linux). Your compiler is a GitHub Actions workflow on the newest macOS runner with Xcode 26 (Liquid Glass needs the iOS 26 SDK). Generate the project with XcodeGen (project.yml); never hand-write .pbxproj.
- Output: an UNSIGNED KretaPlus.ipa (app + widget extension) uploaded as an Actions artifact. I sideload it; my tool re-signs it.
- KRÉTA blocks non-Hungarian IPs, so you can't call the real API. Learn the current login flow (IDP, nonce, tokens, refresh), endpoints and response shapes from the most recently maintained open-source KRÉTA clients on GitHub (e.g. blazsmaster/kreta.js, refilc/naplo, anything newer you find). Build fixtures from them.
- SECURITY: never commit credentials, tokens, real KRÉTA data or a .env. All fixtures are fake. I log in inside the app; credentials live only in the iPhone Keychain.
- All API and logic in a Swift package (KretaKit) with unit tests; UI in the app target.

## Sync must never die
Other KRÉTA clients (I used Firka) eventually stop syncing until you log out and back in. Prevent that:
- Persist every rotated refresh token immediately and atomically in the Keychain.
- If a refresh fails, silently re-login with the stored credentials and retry; only show the login screen if the password itself is rejected.
- Sync on every open/foreground and on pull-to-refresh; background refresh is best-effort.
- Show "last synced X min ago" and a visible warning when sync is stale or failing, with the reason in the Debug log.
- Unit-test the expired-token and failed-refresh paths.

## Features (build in this order so a usable app exists early)
1. Login (school search, Keychain, token refresh). Demo mode with a full fake school year, rich enough to make Wrapped look great. Debug screen with a copyable request/response log (passwords redacted).
2. Today: current/next lesson with room and live countdown, timetable with substitutions and cancellations highlighted, next test, new grades since last open.
3. Grades: weighted averages per subject, trend charts (Swift Charts), class average if the API has it.
4. Test radar: day countdowns, an auto revision plan spread over the days before each test, photos/notes attachable to a test.
5. Homework inbox (local done-checks, export to Apple Reminders), absences overview, teacher messages inbox.
6. Widgets: home, lock screen and StandBy; an interactive homework widget; a Control Center control that opens today's timetable. Share data via an App Group.
7. Live Activity + Dynamic Island: current lesson and time left, then the next one.
8. App Intents/Siri: "Mi a következő órám?", "Mikor lesz a következő dolgozat?", "Mi a házi holnapra?"
9. Smart alarm (AlarmKit) based on tomorrow's first lesson; morning brief notification; notifications for new grades, new tests, cancelled lessons.
10. Offline cache (instant open), optional Face ID lock, multiple accounts, calendar export, grade reveal (new grades blurred until tapped/scratched), countdowns to breaks and the end of the school year, iPad sidebar layout, alternate icons and accent colors.
11. WRAPPED (below).
If a feature blocks the build, skip it, note it in the README, move on.

## Wrapped
One engine, two editions: "Év Wrapped" (calendar year, unlocks Dec 1; include the previous school year if the API allows, otherwise state honestly which period it covers) and "Félév Wrapped" (unlocks after the semester ends). Always openable in demo mode.
Format: full-screen story, 12–15 slides, tap right/left, hold to pause, segmented progress bar, swipe down to close.
Slides (Hungarian copy that is funny, specific and in a student's voice, never corporate):
- intro: the year in kinetic type
- total lessons sat through (big count-up)
- total grades + your most common grade
- main character subject (best average)
- comeback subject (biggest improvement)
- the boss fight (hardest subject), gently roasted
- longest streak of 5s
- hell week (densest test week) with a mini calendar heatmap
- the teacher who graded you most
- early bird: lessons that started before 8:00
- absences, framed playfully
- school personality: a rule-based archetype (e.g. A Hajrázó, A Stabil Ötös, A Comeback Kid, A Csendes Zseni, A Káoszmágus), each with its own artwork
- summary card + share
Every slide and the summary export as 9:16 story images (ImageRenderer) with a small Kréta+ mark.

## Design: must NOT look AI-generated
Before building UI, research with web search (Spotify Design blog, Behance, Dribbble, It's Nice That, Apple HIG) and write DESIGN.md with your references, concept, type, color, motion and copy rules. Then follow it.
- Concept: a Spotify-style "visual mixtape" crossed with a school notebook: grid and lined paper, red-pen teacher marks, circled grades, correction tape, stickers, washi tape, doodles, layered with film grain and print texture. Analog + digital, chaotic but clear.
- Banned: purple-to-blue gradients, sparkle icons, emoji as decoration, generic glass cards everywhere, centered-everything layouts, stock copy like "Welcome back!", Inter.
- Type: one expressive display face + system text. OFL fonts only, bundled from github.com/google/fonts. VERIFY that ő and ű render; many fonts lack them.
- Color: a per-subject color system; each Wrapped slide gets its own bold 2–3 color pairing with high contrast; dark mode first.
- Layout: editorial and asymmetric, oversized numbers, deliberate tension, real hierarchy.
- Motion: first write MOTION.md as a table (element, trigger, duration, curve, haptic). Use matched-geometry story transitions, kinetic type with TextRenderer (per line/glyph), numbers with .contentTransition(.numericText()), animated MeshGradient backgrounds that shift per slide, Metal shaders (.colorEffect/.layerEffect) for grain and halftone, hand-drawn strokes animated with trim, Canvas+TimelineView particles for the big reveal, scratch-to-reveal for the top stat, Core Haptics beats synced to reveals. Respect Reduce Motion.
- Prototype each Wrapped slide with fake data first, nail the motion, then wire real data.

## Visual QA loop (mandatory)
Add a CI job that runs XCUITests in demo mode on an iPhone simulator, screenshots every main screen and every Wrapped slide (plus mid-animation frames for Wrapped), and pushes the PNGs to a `screenshots` branch. Pull them and actually look at them. Critique them against DESIGN.md like a harsh senior designer: anything templated, AI-looking, misaligned, clipped or low-contrast gets fixed. Iterate and re-screenshot. Put the best screenshots in the README.

## Workflow
Commit often to your branch. CI: KretaKit tests → build app + widget for iphoneos with CODE_SIGNING_ALLOWED=NO → zip Payload/ into KretaPlus.ipa → upload artifact; plus the screenshot job. Read the Actions logs (gh or the GitHub API), fix, push, repeat. README: features, screenshots, how to sideload, how to send the debug log.
