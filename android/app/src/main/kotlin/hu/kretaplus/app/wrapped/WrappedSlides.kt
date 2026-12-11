package hu.kretaplus.app.wrapped

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.kretaplus.app.design.CircledGrade
import hu.kretaplus.app.design.FitText
import hu.kretaplus.app.design.K
import hu.kretaplus.app.design.KFont
import hu.kretaplus.app.design.LocalStaticMotion
import hu.kretaplus.app.design.PenEasing
import hu.kretaplus.app.design.drawTrimmed
import hu.kretaplus.app.design.ScratchReveal
import hu.kretaplus.app.design.SubjectPalette
import hu.kretaplus.app.design.hardShadow
import hu.kretaplus.app.design.hex
import hu.kretaplus.app.design.penArrowPath
import hu.kretaplus.app.design.penCirclePath
import hu.kretaplus.app.design.penLinePath
import hu.kretaplus.app.design.penStrike
import hu.kretaplus.kit.Archetype
import hu.kretaplus.kit.KretaDate
import hu.kretaplus.kit.WrappedReport
import hu.kretaplus.kit.WrappedSlide
import hu.kretaplus.kit.WrappedSlideKind
import hu.kretaplus.kit.hu
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class SlidePalette(val bg: Color, val fg: Color, val accent: Color)

private fun pal(bg: Long, fg: Long, accent: Long) = SlidePalette(hex(bg), hex(fg), hex(accent))

fun palette(kind: WrappedSlideKind, archetype: Archetype): SlidePalette = when (kind) {
    WrappedSlideKind.Intro -> pal(0x121110, 0xF2EDE3, 0xE5322D)
    WrappedSlideKind.Lessons -> pal(0xFF6A13, 0x121110, 0xF2EDE3)
    WrappedSlideKind.Grades -> pal(0xF2EDE3, 0x121110, 0xE5322D)
    WrappedSlideKind.MainCharacter -> pal(0x1F3D2B, 0xB6F23D, 0xF2EDE3)
    WrappedSlideKind.Comeback -> pal(0xF4E04D, 0x121110, 0x2346D8)
    WrappedSlideKind.BossFight -> pal(0x2A0F0E, 0xFF8FA3, 0xE5322D)
    WrappedSlideKind.Streak -> pal(0x2346D8, 0xF2EDE3, 0xF4E04D)
    WrappedSlideKind.HellWeek -> pal(0x121110, 0xF4E04D, 0xE5322D)
    WrappedSlideKind.Teacher -> pal(0x3DDC97, 0x121110, 0x121110)
    WrappedSlideKind.EarlyBird -> pal(0x0E2233, 0xFFC93C, 0x2EC4E6)
    WrappedSlideKind.Absences -> pal(0xF15BB5, 0x121110, 0xF2EDE3)
    WrappedSlideKind.Summary -> pal(0xF2EDE3, 0x121110, 0xE5322D)
    WrappedSlideKind.Personality -> when (archetype) {
        Archetype.Hajrazo -> pal(0xFF6A13, 0x121110, 0xF2EDE3)
        Archetype.StabilOtos -> pal(0x2346D8, 0xF2EDE3, 0xF4E04D)
        Archetype.ComebackKid -> pal(0xF4E04D, 0x121110, 0xE5322D)
        Archetype.CsendesZseni -> pal(0x0E2233, 0x3DDC97, 0xF2EDE3)
        Archetype.Kaoszmagus -> pal(0xF15BB5, 0x121110, 0xB6F23D)
        Archetype.Tulelo -> pal(0x2A0F0E, 0xFF8FA3, 0xF2EDE3)
    }
}

private fun String.toIntOrZero(): Int = filter { it.isDigit() }.toIntOrNull() ?: 0

@Composable
fun SlideView(s: WrappedSlide, r: WrappedReport, p: SlidePalette) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .padding(start = 28.dp, end = 28.dp, top = 76.dp, bottom = 56.dp),
    ) {
        Kicker(s.kicker, p)
        Spacer(Modifier.height(14.dp))
        when (s.kind) {
            WrappedSlideKind.Intro -> Intro(s, p)
            WrappedSlideKind.Lessons -> NumberSlide(s, p, r.lessonsAttended)
            WrappedSlideKind.Grades -> GradesSlide(s, r, p)
            WrappedSlideKind.MainCharacter -> MainCharacter(s, r, p)
            WrappedSlideKind.Comeback -> Comeback(s, r, p)
            WrappedSlideKind.BossFight -> Boss(s, r, p)
            WrappedSlideKind.Streak -> Streak(s, r, p)
            WrappedSlideKind.HellWeek -> HellWeek(s, r, p)
            WrappedSlideKind.Teacher -> Teacher(s, r, p)
            WrappedSlideKind.EarlyBird -> EarlyBird(s, r, p)
            WrappedSlideKind.Absences -> Absences(s, r, p)
            WrappedSlideKind.Personality -> Personality(s, r, p)
            WrappedSlideKind.Summary -> Summary(s, r, p)
        }
        Spacer(Modifier.weight(1f))
        if (s.kind != WrappedSlideKind.Summary) Punchline(s.punchline, p)
        if (s.kind != WrappedSlideKind.Summary) Footnotes(s.footnotes, p)
    }
}

// ——— Shared pieces ———

@Composable
private fun Kicker(text: String, p: SlidePalette) {
    val a = appear(80)
    Row(Modifier.graphicsLayer { alpha = a.coerceIn(0f, 1f) }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(18.dp).height(3.dp).background(p.accent))
        Spacer(Modifier.width(8.dp))
        Text(text.uppercase(), style = KFont.note(13.sp, p.fg.copy(alpha = 0.85f)).copy(letterSpacing = 1.4.sp), maxLines = 1)
    }
}

@Composable
private fun Hero(text: String, p: SlidePalette, size: Int = 132, delayMs: Int = 150) {
    val a = appear(delayMs)
    FitText(
        text, KFont.condensed(size.sp, p.fg),
        Modifier.fillMaxWidth().graphicsLayer {
            alpha = a.coerceIn(0f, 1f); scaleX = 0.85f + 0.15f * a; scaleY = scaleX; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 1f)
        },
        minScale = 0.3f,
    )
}

@Composable
private fun CountHero(target: Int, p: SlidePalette, size: Int = 150) {
    CountUp(target, KFont.condensed(size.sp, p.fg), Modifier.fillMaxWidth(), delayMs = 200)
}

@Composable
private fun Lines(lines: List<String>, p: SlidePalette, size: Int = 34, delayMs: Int = 450) {
    KineticText(lines.joinToString("\n"), KFont.display(size.sp, p.fg), delayMs = delayMs)
}

@Composable
private fun Punchline(text: String, p: SlidePalette) {
    val a = appear(1300)
    Text(
        text, style = KFont.semi(17.sp, p.fg),
        modifier = Modifier.padding(bottom = 10.dp).graphicsLayer { alpha = a.coerceIn(0f, 1f); translationY = (1 - a) * 12.dp.toPx() },
    )
}

@Composable
private fun Footnotes(items: List<String>, p: SlidePalette) {
    if (items.isEmpty()) return
    val a = appear(1600)
    Column(Modifier.padding(bottom = 24.dp).graphicsLayer { alpha = a.coerceIn(0f, 1f) }) {
        items.take(5).forEach { Text(it, style = KFont.note(13.sp, p.fg.copy(alpha = 0.75f)), maxLines = 1) }
    }
}

@Composable
private fun Underline(color: Color, modifier: Modifier, delayMs: Int = 700, seed: Int = 5) {
    DrawOn({ sz -> penLinePath(sz, seed, 2.4f) }, color, 5f, modifier, delayMs, 600)
}

// ——— Slides ———

@Composable
private fun Intro(s: WrappedSlide, p: SlidePalette) {
    Hero(s.hero, p, 120)
    Underline(p.accent, Modifier.fillMaxWidth(0.7f).height(14.dp))
    Spacer(Modifier.height(18.dp))
    Lines(s.lines, p, 46)
}

@Composable
private fun NumberSlide(s: WrappedSlide, p: SlidePalette, value: Int) {
    CountHero(value, p)
    Lines(s.lines, p)
}

@Composable
private fun GradesSlide(s: WrappedSlide, r: WrappedReport, p: SlidePalette) {
    CountHero(r.gradeCount, p, 128)
    Lines(s.lines, p, 30)
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircledGrade(r.mostCommonGrade?.toString() ?: "–", size = 64.dp, color = p.accent, seed = 4)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            val most = max(1, r.distribution.values.maxOrNull() ?: 1)
            for (g in 5 downTo 1) {
                val n = r.distribution[g] ?: 0
                val grow = progress(600 + (5 - g) * 90, 700)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$g", style = KFont.condensed(16.sp, p.fg), modifier = Modifier.width(16.dp))
                    BoxWithConstraints(Modifier.weight(1f).height(14.dp)) {
                        val w = maxWidth * (n.toFloat() / most) * grow
                        Box(Modifier.width(w).height(14.dp).background(if (g == r.mostCommonGrade) p.accent else p.fg.copy(alpha = 0.8f)))
                    }
                    Text(" $n", style = KFont.note(12.sp, p.fg), modifier = Modifier.width(34.dp))
                }
            }
        }
    }
}

@Composable
private fun MainCharacter(s: WrappedSlide, r: WrappedReport, p: SlidePalette) {
    val m = r.mainCharacter ?: return
    val c = SubjectPalette.color(m.subject.key)
    val on = SubjectPalette.onColor(m.subject.key)
    val a = appear(250)
    Box(
        Modifier.fillMaxWidth().rotate(-2f).graphicsLayer { alpha = a.coerceIn(0f, 1f); translationY = (1 - a) * 40.dp.toPx() }
            .hardShadow(RoundedCornerShape(4.dp), 5.dp, 6.dp, 0.5f).clip(RoundedCornerShape(4.dp)).background(c).padding(20.dp),
    ) {
        Column {
            FitText(m.subject.name, KFont.condensed(54.sp, on), minScale = 0.4f)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(s.hero, style = KFont.condensed(88.sp, on))
                Text("  átlag", style = KFont.note(14.sp, on), modifier = Modifier.padding(bottom = 14.dp))
            }
        }
    }
    Spacer(Modifier.height(20.dp))
    Lines(s.lines.drop(1), p, 36, 650)
}

@Composable
private fun Comeback(s: WrappedSlide, r: WrappedReport, p: SlidePalette) {
    val c = r.comeback
    Hero(s.hero, p, 120)
    if (c == null) { Lines(s.lines, p); return }
    FitText(c.subject.name, KFont.display(34.sp, p.fg), minScale = 0.5f)
    Spacer(Modifier.height(12.dp))
    val struck = appear(900) > 0.5f || LocalStaticMotion.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(c.from.hu(), style = KFont.condensed(56.sp, p.fg.copy(alpha = 0.6f)), modifier = Modifier.penStrike(struck, 7, p.accent))
        DrawOn({ sz -> penArrowPath(sz) }, p.accent, 4f, Modifier.padding(horizontal = 12.dp).size(70.dp, 44.dp), 1100, 500)
        Text(c.to.hu(), style = KFont.condensed(76.sp, p.accent))
    }
}

@Composable
private fun Boss(s: WrappedSlide, r: WrappedReport, p: SlidePalette) {
    val b = r.bossFight ?: return
    Text("LEVEL 99", style = KFont.condensed(22.sp, p.bg), modifier = Modifier.rotate(-3f).background(p.accent).padding(horizontal = 10.dp, vertical = 4.dp))
    Spacer(Modifier.height(16.dp))
    FitText(b.subject.name, KFont.condensed(70.sp, p.fg), Modifier.fillMaxWidth(), minScale = 0.35f, maxLines = 2)
    Spacer(Modifier.height(20.dp))
    val hp = progress(700, 1200)
    Text("HP  ${s.hero} / 5", style = KFont.note(14.sp, p.fg))
    Spacer(Modifier.height(6.dp))
    Box(Modifier.fillMaxWidth().height(26.dp).border(3.dp, p.fg, RoundedCornerShape(3.dp)).padding(5.dp)) {
        Box(Modifier.fillMaxWidth((b.average / 5.0).toFloat().coerceIn(0.03f, 1f) * hp).height(16.dp).background(p.accent))
    }
}

@Composable
private fun Streak(s: WrappedSlide, r: WrappedReport, p: SlidePalette) {
    CountHero(r.longestFiveStreak, p, 150)
    Lines(s.lines, p, 32)
    Spacer(Modifier.height(16.dp))
    val n = min(r.longestFiveStreak, 24)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        (0 until n).chunked(7).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { i ->
                    val a = appear(700 + i * 70)
                    Box(Modifier.graphicsLayer { alpha = a.coerceIn(0f, 1f); scaleX = a; scaleY = a }) {
                        CircledGrade("5", size = 24.dp, color = p.accent, seed = i + 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun HellWeek(s: WrappedSlide, r: WrappedReport, p: SlidePalette) {
    Row(verticalAlignment = Alignment.Bottom) {
        CountUp(s.hero.toIntOrZero(), KFont.condensed(150.sp, p.accent), delayMs = 200)
    }
    Lines(s.lines, p, 30)
    Spacer(Modifier.height(16.dp))
    if (r.heatmap.isEmpty()) return
    val days = listOf("H", "K", "Sze", "Cs", "P", "Szo", "V")
    Row(Modifier.fillMaxWidth()) {
        days.forEach { Text(it, style = KFont.note(11.sp, p.fg.copy(alpha = 0.7f)), modifier = Modifier.weight(1f), textAlign = TextAlign.Center) }
    }
    Spacer(Modifier.height(4.dp))
    val maxCount = max(1, r.heatmap.maxOf { it.count })
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        r.heatmap.chunked(7).forEachIndexed { w, week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEachIndexed { d, cell ->
                    val a = appear(600 + (w * 7 + d) * 22)
                    val fill = if (cell.count == 0) p.fg.copy(alpha = 0.08f) else p.fg.copy(alpha = 0.25f + 0.75f * cell.count / maxCount)
                    Box(
                        Modifier.weight(1f).height(22.dp).graphicsLayer { alpha = a.coerceIn(0f, 1f) }
                            .then(if (cell.isHellWeek) Modifier.border(2.dp, p.accent, RoundedCornerShape(2.dp)) else Modifier)
                            .padding(2.dp).background(fill, RoundedCornerShape(1.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (cell.count > 0) Text("${cell.count}", style = KFont.condensed(12.sp, p.bg))
                    }
                }
            }
        }
    }
    Text("${KretaDate.dayLabel(r.heatmap.first().day, false)} – ${KretaDate.dayLabel(r.heatmap.last().day, false)}",
        style = KFont.note(11.sp, p.fg.copy(alpha = 0.6f)), modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun Teacher(s: WrappedSlide, r: WrappedReport, p: SlidePalette) {
    CountHero(r.topTeacherCount, p, 140)
    Text("jegy ettől a tanártól:", style = KFont.semi(18.sp, p.fg))
    Spacer(Modifier.height(10.dp))
    KineticText(s.lines.firstOrNull() ?: "", KFont.display(44.sp, p.fg), delayMs = 500)
    Underline(K.redPen, Modifier.fillMaxWidth(0.85f).height(14.dp), 900, 9)
}

@Composable
private fun EarlyBird(s: WrappedSlide, r: WrappedReport, p: SlidePalette) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { CountHero(r.earlyLessons, p, 140) }
        val h = r.earliestStart?.let { KretaDate.hour(it) } ?: 7
        val m = r.earliestStart?.let { KretaDate.minute(it) } ?: 15
        Clock(h, m, p, Modifier.size(110.dp))
    }
    Lines(s.lines, p)
}

@Composable
private fun Clock(hour: Int, minute: Int, p: SlidePalette, modifier: Modifier) {
    val face = progress(300, 800)
    val hands = progress(1000, 600)
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height / 2)
        val rad = min(size.width, size.height) / 2 - 4.dp.toPx()
        drawTrimmed(penCirclePath(size, 3), face, p.fg, 3.5.dp.toPx())
        for (i in 0 until 12) {
            val a = i / 12.0 * 2 * PI
            val o = Offset(c.x + (sin(a) * rad * 0.8).toFloat(), c.y - (cos(a) * rad * 0.8).toFloat())
            drawCircle(p.fg.copy(alpha = face), 1.6.dp.toPx(), o)
        }
        val ha = ((hour % 12) + minute / 60.0) / 12.0 * 2 * PI
        val ma = minute / 60.0 * 2 * PI
        drawLine(p.accent, c, Offset(c.x + (sin(ha) * rad * 0.5 * hands).toFloat(), c.y - (cos(ha) * rad * 0.5 * hands).toFloat()), 5.dp.toPx(), StrokeCap.Round)
        drawLine(p.fg, c, Offset(c.x + (sin(ma) * rad * 0.75 * hands).toFloat(), c.y - (cos(ma) * rad * 0.75 * hands).toFloat()), 3.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
private fun Absences(s: WrappedSlide, r: WrappedReport, p: SlidePalette) {
    CountHero(r.absenceLessons, p, 150)
    Lines(s.lines, p)
    Spacer(Modifier.height(22.dp))
    val stamp = appear(1000, haptic = true)
    Box(
        Modifier.rotate(-11f).graphicsLayer { alpha = stamp.coerceIn(0f, 1f); scaleX = 1.6f - 0.6f * stamp; scaleY = scaleX }
            .border(4.dp, p.accent, RoundedCornerShape(4.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("IGAZOLT", style = KFont.condensed(30.sp, p.accent).copy(letterSpacing = 3.sp))
            Text("${(r.justifiedShare * 100).toInt()}%", style = KFont.condensed(22.sp, p.accent))
        }
    }
}

@Composable
private fun Personality(s: WrappedSlide, r: WrappedReport, p: SlidePalette) {
    Box(Modifier.fillMaxWidth()) {
        ConfettiBurst(listOf(p.accent, p.fg, K.highlighter, K.redPen), Modifier.fillMaxWidth().height(300.dp))
        Column {
            ArchetypeArt(r.archetype, p, Modifier.size(150.dp))
            Spacer(Modifier.height(10.dp))
            KineticText(s.hero.replace(" ", "\n"), KFont.condensed(64.sp, p.fg), delayMs = 900)
        }
    }
}

@Composable
private fun ArchetypeArt(a: Archetype, p: SlidePalette, modifier: Modifier) {
    val t = progress(250, 900, PenEasing)
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val stroke = 7.dp.toPx()
        fun draw(path: Path, color: Color = p.accent) = drawTrimmed(path, t, color, stroke)
        when (a) {
            Archetype.Hajrazo -> draw(Path().apply { // lightning bolt
                moveTo(w * 0.62f, h * 0.04f); lineTo(w * 0.24f, h * 0.56f); lineTo(w * 0.52f, h * 0.56f); lineTo(w * 0.36f, h * 0.96f); lineTo(w * 0.8f, h * 0.38f); lineTo(w * 0.52f, h * 0.38f); close()
            })
            Archetype.StabilOtos -> {
                draw(penCirclePath(size, 2))
                drawContext.canvas.nativeCanvas.apply {
                    val paint = android.graphics.Paint().apply {
                        color = android.graphics.Color.argb((255 * t).toInt(), (p.fg.red * 255).toInt(), (p.fg.green * 255).toInt(), (p.fg.blue * 255).toInt())
                        textSize = h * 0.62f; textAlign = android.graphics.Paint.Align.CENTER; isFakeBoldText = true; isAntiAlias = true
                    }
                    drawText("5", w / 2, h * 0.72f, paint)
                }
            }
            Archetype.ComebackKid -> draw(penArrowPath(Size(w, h * 0.8f)))
            Archetype.CsendesZseni -> { // light bulb
                draw(Path().apply {
                    moveTo(w * 0.38f, h * 0.72f)
                    cubicTo(w * 0.1f, h * 0.55f, w * 0.12f, h * 0.06f, w * 0.5f, h * 0.06f)
                    cubicTo(w * 0.88f, h * 0.06f, w * 0.9f, h * 0.55f, w * 0.62f, h * 0.72f)
                    lineTo(w * 0.38f, h * 0.72f)
                    moveTo(w * 0.4f, h * 0.83f); lineTo(w * 0.6f, h * 0.83f)
                    moveTo(w * 0.43f, h * 0.93f); lineTo(w * 0.57f, h * 0.93f)
                })
                draw(Path().apply { moveTo(w * 0.44f, h * 0.6f); lineTo(w * 0.47f, h * 0.36f); lineTo(w * 0.53f, h * 0.36f); lineTo(w * 0.56f, h * 0.6f) }, p.fg)
            }
            Archetype.Kaoszmagus -> draw(Path().apply { // spiral
                val cx = w / 2; val cy = h / 2
                moveTo(cx, cy)
                for (i in 0..120) {
                    val ang = i / 120.0 * 6 * PI
                    val rr = i / 120.0 * w * 0.46
                    lineTo(cx + (cos(ang) * rr).toFloat(), cy + (sin(ang) * rr).toFloat())
                }
            })
            Archetype.Tulelo -> { // band-aid
                drawContext.transform.rotate(-30f, Offset(w / 2, h / 2))
                draw(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(w * 0.05f, h * 0.35f, w * 0.95f, h * 0.65f, w * 0.15f, w * 0.15f)) })
                draw(Path().apply { addRect(androidx.compose.ui.geometry.Rect(w * 0.38f, h * 0.38f, w * 0.62f, h * 0.62f)) }, p.fg)
                drawContext.transform.rotate(30f, Offset(w / 2, h / 2))
            }
        }
    }
}

@Composable
private fun Summary(s: WrappedSlide, r: WrappedReport, p: SlidePalette) {
    Text("Összegzés", style = KFont.condensed(54.sp, p.fg))
    Spacer(Modifier.height(16.dp))
    var revealed by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        ScratchReveal(
            Modifier.size(150.dp, 110.dp).rotate(-2f).hardShadow(RoundedCornerShape(4.dp), 4.dp, 5.dp, 0.45f).clip(RoundedCornerShape(4.dp)),
            onReveal = { revealed = true },
            content = {
                Box(Modifier.fillMaxSize().background(K.tape), contentAlignment = Alignment.Center) {
                    Text(s.hero, style = KFont.condensed(64.sp, p.accent))
                }
            },
            cover = {
                Box(Modifier.fillMaxSize().background(K.pencil), contentAlignment = Alignment.Center) {
                    Text("kaparj!", style = KFont.note(16.sp, K.tape))
                }
            },
        )
        Spacer(Modifier.width(16.dp))
        Text(if (revealed) "az év átlaga.\nNa ugye." else "Az átlagod\nalatta van.", style = KFont.semi(18.sp, p.fg))
    }
    Spacer(Modifier.height(24.dp))
    s.footnotes.forEachIndexed { i, line ->
        val a = appear(500 + i * 120)
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).graphicsLayer { alpha = a.coerceIn(0f, 1f) }, verticalAlignment = Alignment.CenterVertically) {
            Text("${i + 1}.", style = KFont.condensed(22.sp, p.accent), modifier = Modifier.width(34.dp))
            FitText(line, KFont.display(22.sp, p.fg), minScale = 0.6f)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.fg.copy(alpha = 0.15f)))
    }
    Spacer(Modifier.height(18.dp))
    Text(s.punchline, style = KFont.semi(16.sp, p.fg))
}

