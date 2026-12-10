# Visual QA log

The CI `screenshots` job drives the app in demo mode with XCUITest (`UITests/ScreenshotTests.swift`) and force-pushes the PNGs to the `screenshots` branch. Each round was reviewed against DESIGN.md and MOTION.md, and every issue below was fixed before the next round.

## Round 1
- Wrapped: black bars above and below the story card; cross-fade mid-frames were empty, so they were replaced by the slip-in transition.
- Main character hero showed 4,96 instead of 5,00: the halftone layer effect froze the count-up.
- Grade tally bars were truncated. The demo five-streak was only 3 long. A Német test appeared twice. The archetype was wrong ("Túlélő" instead of Comeback Kid). The "% igazolt" footnote was duplicated.
- Today: the current-lesson highlighter was unreadable (multiply blend). The correction tape was shorter than the name. The demo sticker had low contrast. The red circle leaked past the foil.
- Semester intro hero was truncated ("2025/26 más…").

## Round 2
- Tests, Homework and More screenshots all showed Grades: the iOS 26 tab bar had minimised, so the test couldn't switch tabs. The bar now stays expanded under `-uitest`.
- Content scrolled under the status bar → status-bar ink scrim.
- Grades header "4,22" ran past the right margin. Countdown sticker wrapped badly ("nap — a / tanév végéig"). The red circle still peeked above the foil.
- Subject chart: a flat 5,00 line was clipped at the top, and the class-average label collided with it → padded y-domain, label moved.
- Wrapped: "1 117" ran off the right edge. "Megszakítá/s" broke mid-word. A 6-grade subject was the main character (now credibility-weighted). Slides were captured mid-animation on the slow simulator (settle time raised).

## Round 3
- Login showed a raw `KretaKit.APIError` string → friendly copy; the details go to the Debug log.
- The scratch foil was translucent, so the grade showed through → opaque.
- Test radar labels collided ("NémMag", "maFiz") → same-day tests stack as dots, and names stay in the list.
- Message detail body was invisible (slip started at opacity 0 and the animation lagged) → slips settle by rotation/offset only.
- A second launch sync was triggered within the same second → de-duplicated.

## Round 4 (final)
CI robustness: one run lost `15-more`/`16-debug` to an accessibility-query timeout on the Intel simulator. The test now launches straight into each tab.

Every main screen and every Wrapped slide, plus the mid-animation frames, was checked. No remaining issues: no clipped text, no overlapping labels, consistent margins, legible contrast on every slide palette, and ő/ű render in the display face.
