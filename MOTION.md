# Kréta+ — MOTION.md

Curves are SwiftUI names. `place` = `.spring(response: 0.42, dampingFraction: 0.72)`, `settle` = `.spring(response: 0.6, dampingFraction: 0.86)`, `snap` = `.snappy(duration: 0.28)`, `ink` = `.timingCurve(0.65, 0, 0.35, 1, duration:)` (pen strokes: slow start, fast middle, slow lift).
Haptic names refer to `Haptics` (Core Haptics patterns in `KretaPlus/Design/Haptics.swift`): `tick` (transient, intensity 0.4, sharpness 0.8), `thud` (transient 1.0 / 0.3), `pen` (continuous 0.25 / 0.6 for the stroke duration), `drumroll` (8 transients accelerating over 0.9 s, ending in a `thud`), `scratch` (continuous, intensity follows finger speed).

**Reduce Motion** column: what happens instead when `accessibilityReduceMotion` is on. Haptics still fire (they are not motion), except `drumroll`, which becomes a single `thud`.

## App

| Element | Trigger | Duration | Curve | Haptic | Reduce Motion |
|---|---|---|---|---|---|
| Paper slip (test, homework, grade) | Appears in list | 0.42 s, 30 ms stagger, max 8 | `place` from y −14, rotation ±4° → its stable angle | — | Opacity 0→1, 0.2 s |
| Washi tape strip | Slip placed | 0.22 s, starts 0.12 s after slip | `snap`, scaleX 0→1 from leading edge | — | Shown |
| Red-pen circle around grade | Grade row first visible | 0.55 s | `ink`, `trim(0→1)` on a hand-wobbled ellipse path | `pen` (only for new grades) | Drawn complete |
| Red-pen strike (cancelled lesson) | Row visible | 0.35 s | `ink`, trim | — | Complete |
| Correction tape (substitution) | Row visible | 0.3 s tape wipe + 0.4 s new name trim-in | `snap`, then `ink` | — | Complete |
| Highlighter on current lesson | Today appears / lesson changes | 0.5 s | `ink`, width 0→full, slight overshoot 4 pt | `tick` on lesson change | Shown |
| Countdown digits | Every second | system | `.contentTransition(.numericText(countsDown: true))` | — | Same (no translation, digits swap) |
| Average numbers | Value change / appear | 0.6 s | `.numericText()` + `settle` | — | Swap |
| Grade reveal (blurred new grade) | Tap or scratch ≥ 55% | 0.45 s blur 18→0, scale 0.92→1 | `place` | `thud` on reveal, `scratch` while scratching | Tap only, cross-fade |
| Sync status sticker | Sync state change | 0.3 s | `place`, rotation wobble ±3° | `tick` on success after failure | Swap |
| Pull to refresh | Pull | system | system | system | system |
| Tab change | Tap | system (Liquid Glass tab bar) | system | — | system |
| Trend chart line | Grades tab appear | 0.8 s | `ink`, Swift Charts animate via `trim` mask | — | Complete |
| Test radar day counter | Appear | 0.6 s | `.numericText()` counting from 0 | — | Final number |

## Wrapped

| Element | Trigger | Duration | Curve | Haptic | Reduce Motion |
|---|---|---|---|---|---|
| Open Wrapped | Tap cover sticker | 0.5 s | `matchedGeometryEffect` cover slip → full-screen story | `thud` | Cross-fade 0.2 s |
| Close Wrapped | Swipe down > 120 pt or velocity > 800 | interactive, then 0.35 s | Follows finger (scale 1→0.9, corner radius 0→24), `settle` back | `tick` | Same, no scale |
| Segmented progress bar | Each slide | slide duration (6–9 s) | linear | — | Static fill per slide |
| Hold to pause | Long-press ≥ 0.18 s | instant | progress freezes, grain freezes | — | Same |
| Slide → slide | Tap right/left third | 0.45 s | Mesh background re-targets its points+colours (`settle`); outgoing content y −20 + fade 0.2 s | `tick` | Cut + 0.2 s fade |
| Mesh background | Continuous | 9 s loop | sinusoidal point drift, amplitude 0.06 | — | Static |
| Kinetic headline (intro) | Slide start | 0.06 s per glyph, 1.1 s total | `TextRenderer` per-glyph: y +40→0, blur 8→0, rotation ±6°→0, `place` | `tick` every 4th glyph | Whole line fades in |
| Per-line headline (other slides) | Slide start + 0.15 s | 0.5 s per line, 0.12 s stagger | `TextRenderer` per-line: y +24, opacity | — | Fade |
| Big count-up (lessons, grades) | Slide start + 0.4 s | 1.6 s | `.numericText()` driven by a `TimelineView` easing (easeOutExpo) | `drumroll` → `thud` at final | Final number |
| Circled grade (most common grade) | After count-up | 0.6 s | `ink` trim | `pen` | Complete |
| Subject sticker slap (main character / boss) | Slide start + 0.5 s | 0.35 s | scale 1.6→1, rotation −12°→−4°, `place` | `thud` | Shown |
| Comeback arrow (hand-drawn) | Slide start + 0.6 s | 0.9 s | `ink` trim along arrow path, arrow head after | `pen` | Complete |
| Streak row of 5s | Slide start + 0.3 s | 0.08 s per item | `place`, each circled 5 pops in | `tick` per item (max 12) | All shown |
| Hell-week heatmap | Slide start + 0.4 s | 0.03 s per cell | opacity + scale 0.6→1, `snap` | `thud` on the hell week cell | All shown |
| Teacher name in red pen | Slide start + 0.4 s | 0.8 s | text masked by a trim stroke | `pen` | Shown |
| Early-bird sun/clock doodle | Slide start | 1.2 s | trim + rotation of clock hand | — | Static |
| Absence stamp | Slide start + 0.6 s | 0.25 s | scale 2→1, opacity, `snap` | `thud` | Shown |
| Archetype reveal | Slide start | 2.2 s total | Canvas+TimelineView paper-confetti particles (140 rectangles + tape bits, gravity + drag) burst behind the artwork; artwork scratch-to-reveal | `drumroll` → `thud` | Particles off, artwork shown |
| Scratch-to-reveal (top stat on summary) | Finger drag | until ≥ 55% cleared | mask built from drag path (lineWidth 44) | `scratch` continuous | Tap to reveal |
| Share sheet | Tap "Megosztás" | system | `ImageRenderer` 1080×1920 export | `tick` | system |
| Grain | Continuous | 12 fps seed | — | — | Frozen |
| Halftone hero number | Slide start | 0.8 s | dot size 10→3 pt | — | Final dots |
