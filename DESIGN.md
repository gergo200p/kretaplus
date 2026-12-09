# Kréta+ — DESIGN.md

> Working name of the visual concept: **„Füzetmixtape”** — a school notebook that somebody turned into a mixtape.

## 1. References (what we looked at, and what we took)

| Source | What it says | What we take |
|---|---|---|
| Spotify Newsroom — *2025 Wrapped* (newsroom.spotify.com/2025-12-03/2025-wrapped-user-experience) | 2025 Wrapped is a "visual mixtape" mixing analog and digital aesthetics with layered texture. | The whole premise: analog objects (paper, tape, pen) composited over digital motion. |
| Fast Company — coverage of Wrapped 2025 (fastcompanyme.com/?p=46098) | Inspired by mixtapes, CDs and scrapbooks after the 2024 "AI slop" criticism. Black-and-white base, colour saved for artwork. Jeremy Wirth: "tension between chaos and clarity". | Mostly black/paper base; colour is *earned* (subjects, slides). Every screen must have one clear reading order even when the collage looks messy. |
| LBB Online — *Spotify 2025 Wrapped* | 80s/90s DIY tape culture, doodles, handwritten inscriptions. | Doodles and hand-drawn strokes — but drawn as vector paths that animate (no fake handwriting fonts). |
| It's Nice That — *Inside the design of Spotify Wrapped 2024* | Wrapped 2024 pushed a huge typographic range (ultra-bold to condensed) from one family. | One display family, used at extreme sizes and widths. |
| Creative Bloq — *Spotify Wrapped enters its flop era* | Critique: generic, gradient-heavy, "make it human again". | Explicit bans on gradients-as-decoration and template look (see §8). |
| daisyUI trend notes — *Scrapbook / sticker UI* | Sticker clusters, masking tape, snapshots, doodles, warm paper neutrals, die-cut sticker shapes. | Sticker = die-cut shape with white outline + hard shadow. Tape strips at slight angles. |
| Apple — WWDC25 *Meet Liquid Glass* (219) & *Get to know the new design system* (356), HIG *Materials* | Liquid Glass is a functional layer that floats above content, defers to content; typography bolder and left-aligned. | Glass is **only** used for system chrome (tab bar, toolbars, controls). Content never sits on glass cards. Left-aligned bold type everywhere. |
| Dribbble / Behance searches (student planner, neubrutalism planner, notebook UI) | Mostly pastel dashboards and bento grids. | Mostly a list of what **not** to do: no bento of identical rounded cards, no pastel dashboards. |

Searches on Behance/Dribbble were thin for this exact mix (school + scrapbook + editorial), which is a good sign: the concept is not a template.

## 2. Concept

A Hungarian school notebook (*négyzetrácsos* and *vonalas füzet*) with the red margin line, a teacher's red pen, a highlighter, correction tape (*hibajavító roller*), washi tape and stickers — photographed, xeroxed and sequenced like a mixtape. Analog marks carry meaning:

| Analog object | Meaning in the UI |
|---|---|
| Red-pen circle around a number | A grade (the grade itself is always circled, like a teacher writes it). |
| Red-pen strike-through | Cancelled lesson (*elmarad*). |
| Correction tape over text + new text written on top | Substitution (*helyettesítés*): the old teacher's name is taped over, the substitute is written on the tape. |
| Highlighter swipe | "Now" — the current lesson, today's date. |
| Washi tape strip | Pins a paper slip (a test, a homework) to the page. Colour = subject colour. |
| Die-cut sticker | Achievements, Wrapped archetypes, status (offline/stale sync). |
| Margin note (small caps, rotated) | Secondary metadata (room, weight %, teacher). |

Paper textures are generated procedurally (Canvas + Metal grain), never bitmaps from stock sites.

## 3. Type

* **Display: Kreta Display** — static instances of **Bricolage Grotesque** (SIL OFL 1.1, from github.com/google/fonts `ofl/bricolagegrotesque`), instantiated with fontTools and renamed (OFL modified-version rule):
  * `KretaDisplay-CondensedExtraBold` (opsz 96, wdth 75, wght 800) — giant numbers, kinetic headlines.
  * `KretaDisplay-ExtraBold` (opsz 96, wdth 100, wght 800) — screen titles, Wrapped headlines.
  * `KretaDisplay-SemiBold` (opsz 48, wdth 88, wght 600) — section headers, subject names.
  * `KretaDisplay-CondensedMedium` (opsz 24, wdth 75, wght 500) — margin notes, labels in caps.
* **Text: system (SF Pro)** for body, lists, buttons, Dynamic Type.
* **Hungarian check:** ő Ő ű Ű á é í ó ö ú ü all present in the cmap **and** rendered and eyeballed (double acute, not umlaut) — see `scripts/fonts/verify_glyphs.py`, which CI also runs.
* Rules
  * Big numbers: 96–240 pt, tracking −3%, line height 0.85, allowed to bleed off the right edge by up to 12%.
  * Headlines left-aligned, ragged right, max 3 lines; never centered (except the circled grade glyph itself).
  * Margin notes: 11–13 pt CondensedMedium, uppercase, +8% tracking, pencil grey.
  * Never more than 3 sizes on one screen besides body.
  * **Inter is banned.** No other webfont/display face.

## 4. Colour

Dark mode first. The app's base is a *xerox-black page* with paper slips on it.

| Token | Hex | Use |
|---|---|---|
| `ink` | `#121110` | Page background (dark). |
| `inkRaised` | `#1C1A18` | Raised paper in dark mode. |
| `paper` | `#F2EDE3` | Paper slips, light-mode page. |
| `paperShade` | `#E3DCCD` | Paper edges, lines on paper. |
| `pencil` | `#8C877D` | Margin notes, grid lines (at 12–18% opacity). |
| `redPen` | `#E5322D` | Grades circles, strikes, margin line, warnings. Nothing else is this red. |
| `highlighter` | `#F4E04D` | "Now", today, selected state. |
| `tape` | `#FAF8F2` | Correction tape. |
| `ballpoint` | `#2346D8` | Links and the occasional underline (flat; never in a gradient). |

**Per-subject colours** (`SubjectPalette`), matched on normalised subject name, falling back to a stable hash:

| Subject | Hex | | Subject | Hex |
|---|---|---|---|---|
| Matematika | `#FF6A13` | | Biológia | `#2FA84F` |
| Magyar nyelv / irodalom | `#FFC93C` | | Földrajz | `#2EC4E6` |
| Történelem | `#C4552B` | | Informatika | `#F15BB5` |
| Angol | `#3DDC97` | | Testnevelés | `#FF8FA3` |
| Német | `#00B5A5` | | Ének-zene | `#9B5DE5` |
| Fizika | `#4D7CFE` | | Vizuális kultúra | `#FEE440` |
| Kémia | `#B6F23D` | | Osztályfőnöki / egyéb | `#D9CFBD` |

Subject colour appears as: washi tape, the 4 pt bar on timetable rows, chart lines, sticker fills. Text on subject colour is always `ink` (contrast checked ≥ 4.5:1 for all entries above except Fizika/Ének-zene/Biológia/Történelem, which use `paper` text).

**Wrapped slide pairings** — every slide has its own 2–3 colour set (background / foreground / accent). No two consecutive slides share a background. All pairs ≥ 7:1 for the headline.

| # | Slide | BG | FG | Accent |
|---|---|---|---|---|
| 1 | Intro | `#121110` | `#F2EDE3` | `#E5322D` |
| 2 | Órák | `#FF6A13` | `#121110` | `#F2EDE3` |
| 3 | Jegyek | `#F2EDE3` | `#121110` | `#E5322D` |
| 4 | Főszereplő | `#1F3D2B` | `#B6F23D` | `#F2EDE3` |
| 5 | Comeback | `#F4E04D` | `#121110` | `#2346D8` |
| 6 | Boss fight | `#2A0F0E` | `#FF8FA3` | `#E5322D` |
| 7 | Ötös sorozat | `#2346D8` | `#F2EDE3` | `#F4E04D` |
| 8 | Pokoli hét | `#121110` | `#F4E04D` | `#E5322D` |
| 9 | Tanár | `#3DDC97` | `#121110` | `#121110` |
| 10 | Korán kelő | `#0E2233` | `#FFC93C` | `#2EC4E6` |
| 11 | Hiányzások | `#F15BB5` | `#121110` | `#F2EDE3` |
| 12 | Személyiség | per archetype | | |
| 13 | Összegzés | `#F2EDE3` | `#121110` | `#E5322D` |

`MeshGradient` backgrounds are allowed **only** in Wrapped and only as slow, low-amplitude shifts between a slide's own colours (BG ± 6% lightness + accent at ≤ 18%). Never purple→blue.

## 5. Layout

* **Notebook grid:** 4 pt base, visible 20 pt squares on grid-paper screens (Today, Wrapped prints), 28 pt line pitch on lined screens (Homework, Messages).
* **Margin line:** red 1 pt vertical line at x = 52 pt on paper screens. Text starts at 64 pt; times / margin notes live left of the line. (Like a real Hungarian notebook.)
* **Asymmetry:** screen titles are huge, top-left, overlap the grid; one element per screen is allowed to break the grid (rotated slip, bleeding number).
* **Paper slips** (not cards): straight-edged rectangles, 2 pt corner radius max, hard offset shadow (0, 3) at 35% black, rotation −2°…+2° derived from the item id (stable), taped with a washi strip in the subject colour.
* **No centered-everything.** Centered alignment is only allowed for a single circled grade glyph.
* **No identical-card grids.** Lists are lists (timetable rows on lined paper), not stacks of glass cards.
* iPad: sidebar (`NavigationSplitView`) + the same notebook pages at readable width (max 720 pt) with the grid continuing to the edges.

## 6. Texture

* **Film grain**: Metal `.colorEffect` shader, animated seed at 12 fps, 4–7% amplitude. Static (seed frozen) with Reduce Motion.
* **Halftone**: Metal `.layerEffect` used on Wrapped hero numbers and archetype artwork (dot size 3–6 pt).
* **Print misregistration**: on Wrapped headlines, a 1.5 pt offset accent-coloured copy behind the text.
* Paper lines/grid: `Canvas`, drawn at device scale.

## 7. Motion

See **MOTION.md** for the full table. Principles: things are *placed*, not faded (slips drop and settle with a spring, tape is "torn" in with a scaleX from 0); pen strokes draw with `trim`; numbers count with `.contentTransition(.numericText())`; every reveal in Wrapped lands on a Core Haptics beat. Reduce Motion: no movement, cross-fades ≤ 0.2 s, strokes shown complete.

## 8. Banned list (enforced in visual QA)

* Purple→blue (or any decorative multi-hue) gradients.
* Sparkle icons (`sparkles`, `wand.and.stars`, ✨) and **any emoji used as decoration**.
* Generic glass cards in content; `.glassEffect` on anything that isn't chrome.
* Centered-everything layouts.
* Stock copy: "Welcome back!", „Üdv újra!”, „Szuper!”, „Hurrá!”, „Fantasztikus munka!”.
* Inter, Poppins, Montserrat, any second display face.
* Drop shadows with large blur radius (> 4 pt). Shadows are print shadows.
* Rounded corner radius > 6 pt on content.

## 9. Copy rules (Hungarian)

* Tegezés, diák hangja. Short, specific, numbers first. Like a friend in the back row, not like the school's PR office.
* One joke per screen, max. Wrapped can roast, but never about grades as a person's worth ("gently roasted").
* Use real data in the line: „Matekból 4,62. Ezt nevezem főszerepnek.” rather than „Nagyon jó eredmény!”.
* No exclamation-mark chains; at most one „!” per screen.
* Status copy is honest and concrete: „Utolsó szinkron: 12 perce”, „Nem sikerült frissíteni: a KRÉTA nem válaszolt (időtúllépés). Próbálom újra.”
* Dates: Hungarian order („dec. 9., kedd”), times 24h („8:00”), decimals with comma („4,62”).
* Examples of good empty states: „Ma nincs óra. Ezt a napot neked írták.” / „Nincs házi holnapra. Gyanús, de elfogadjuk.”
