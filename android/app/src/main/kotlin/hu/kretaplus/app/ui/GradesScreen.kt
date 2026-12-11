package hu.kretaplus.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.kretaplus.app.AppModel
import hu.kretaplus.app.Route
import hu.kretaplus.app.design.CircledGrade
import hu.kretaplus.app.design.EmptyNote
import hu.kretaplus.app.design.FitText
import hu.kretaplus.app.design.K
import hu.kretaplus.app.design.KFont
import hu.kretaplus.app.design.MarginNote
import hu.kretaplus.app.design.PaperSlip
import hu.kretaplus.app.design.SectionHeader
import hu.kretaplus.app.design.SubjectPalette
import hu.kretaplus.app.design.averageColor
import hu.kretaplus.app.design.drawTrimmed
import hu.kretaplus.app.design.gradeText
import hu.kretaplus.app.design.penCirclePath
import hu.kretaplus.app.design.rememberDrawOn
import hu.kretaplus.kit.Averages
import hu.kretaplus.kit.BreakCountdown
import hu.kretaplus.kit.Grade
import hu.kretaplus.kit.KretaDate
import hu.kretaplus.kit.SubjectSummary
import hu.kretaplus.kit.TrendPoint
import hu.kretaplus.kit.hu
import kotlin.math.max

fun yearSummaries(model: AppModel): Pair<List<Grade>, List<SubjectSummary>> {
    val s = model.snapshot ?: return emptyList<Grade>() to emptyList()
    val (from, to) = BreakCountdown.schoolYear(model.now)
    val grades = s.grades.filter { it.date >= from && it.date <= to }
    return grades to Averages.summaries(grades, s.classAverages)
}

@Composable
fun GradesScreen(model: AppModel) {
    RefreshablePage(model) {
        if (model.snapshot == null) return@RefreshablePage
        val (grades, summaries) = yearSummaries(model)
        OverallHeader(summaries, grades)
        for (sum in summaries) SubjectRow(sum) { model.push(Route.SubjectDetail(sum.subject.key)) }
        if (summaries.isEmpty()) EmptyNote("Idén még nincs jegy. Élvezd, amíg tart.")
        BottomSpace()
    }
}

@Composable
private fun OverallHeader(summaries: List<SubjectSummary>, grades: List<Grade>) {
    val overall = Averages.overall(summaries)
    val dist = grades.mapNotNull { it.value }.groupingBy { it }.eachCount()
    val maxC = max(1, dist.values.maxOrNull() ?: 1)
    Column(Modifier.padding(start = K.contentX, end = 18.dp, top = 8.dp, bottom = 16.dp)) {
        MarginNote("tanév eddig · ${grades.size} jegy", color = K.redPen)
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Jegyek", style = KFont.condensed(64.sp), modifier = Modifier.weight(1f))
            FitText(overall?.hu() ?: "–", KFont.condensed(92.sp, K.highlighter), Modifier.semantics { contentDescription = "Átlag: ${overall?.hu() ?: "nincs"}" }, minScale = 0.7f)
        }
        Row(Modifier.padding(top = 6.dp).semantics(mergeDescendants = true) {
            contentDescription = (1..5).joinToString(", ") { "$it-es: ${dist[it] ?: 0}" }
        }, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (v in 1..5) {
                val c = dist[v] ?: 0
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("$c", style = KFont.body(11.sp, K.pencil))
                    Box(Modifier.size(30.dp, max(3f, 56f * c / maxC).dp).background(if (v == 5) K.highlighter else K.paper.copy(alpha = 0.25f + 0.15f * v)))
                    Text("$v", style = KFont.condensed(20.sp))
                }
            }
        }
    }
}

@Composable
private fun SubjectRow(summary: SubjectSummary, onClick: () -> Unit) {
    val color = SubjectPalette.color(summary.subject.key)
    val line = K.pencil.copy(alpha = 0.2f)
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clickable(role = Role.Button, onClick = onClick)
            .drawBehind { drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 0.6.dp.toPx()) }
            .padding(vertical = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = "${summary.subject.name}, átlag ${summary.average?.hu() ?: "nincs"}, ${summary.grades.size} jegy" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(K.marginX))
        Box(Modifier.width(6.dp).fillMaxHeight().background(color))
        Spacer(Modifier.width(K.contentX - K.marginX - 6.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(summary.subject.name, style = KFont.semi(20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                for (g in summary.grades.take(7)) {
                    Text(gradeText(g), style = KFont.condensed(if (g.weightPercent > 100) 22.sp else 18.sp, if (g.weightPercent > 100) K.redPen else K.paper.copy(alpha = 0.75f)),
                        modifier = Modifier.widthIn(min = 16.dp))
                }
                if (summary.grades.size > 7) Text("+${summary.grades.size - 7}", style = KFont.body(11.sp, K.pencil))
            }
            summary.classAverage?.let { MarginNote("osztály: ${it.hu()}", size = 10.sp) }
        }
        Column(Modifier.padding(start = 8.dp, end = 18.dp), horizontalAlignment = Alignment.End) {
            Text(summary.average?.hu() ?: "–", style = KFont.condensed(44.sp, averageColor(summary.average)))
            Sparkline(summary.trend, color, Modifier.size(74.dp, 20.dp))
        }
    }
}

@Composable
fun Sparkline(points: List<TrendPoint>, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        if (points.size < 2) return@Canvas
        val t0 = points.first().date.toEpochMilli().toDouble()
        val t1 = max(t0 + 1, points.last().date.toEpochMilli().toDouble())
        val p = Path()
        points.forEachIndexed { i, pt ->
            val x = ((pt.date.toEpochMilli() - t0) / (t1 - t0) * size.width).toFloat()
            val y = (size.height - (pt.value - 1.0) / 4.0 * size.height).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        drawPath(p, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun SubjectDetailScreen(model: AppModel, key: String) {
    val summary = yearSummaries(model).second.firstOrNull { it.subject.key == key }
    DetailPage(onBack = { model.pop() }) {
        if (summary == null) { EmptyNote("Ehhez a tárgyhoz nincs jegy."); return@DetailPage }
        val color = SubjectPalette.color(summary.subject.key)
        Column(Modifier.padding(start = K.contentX, end = 18.dp, top = 4.dp)) {
            MarginNote("${summary.grades.size} jegy", color = K.redPen)
            FitText(summary.subject.name, KFont.condensed(52.sp), minScale = 0.6f, maxLines = 2)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(summary.average?.hu() ?: "–", style = KFont.condensed(96.sp, color))
                summary.classAverage?.let {
                    Column(Modifier.padding(bottom = 14.dp)) {
                        MarginNote("osztályátlag", size = 10.sp)
                        Text(it.hu(), style = KFont.condensed(30.sp, K.paper.copy(alpha = 0.7f)))
                    }
                }
            }
        }
        SectionHeader("Alakulás")
        TrendChart(summary, color, Modifier.fillMaxWidth().height(200.dp).padding(start = K.contentX - 8.dp, end = 18.dp))
        SectionHeader("Mi lenne, ha…")
        WhatIf(summary, color)
        SectionHeader("Összes jegy")
        for (g in summary.grades) GradeLine(model, g)
        BottomSpace()
    }
}

/** Running average as a pen line, grades as dots (témazáró = red, bigger), class average dashed. */
@Composable
private fun TrendChart(summary: SubjectSummary, color: Color, modifier: Modifier) {
    val drawn = rememberDrawOn(800, 0, key = summary.subject.key)
    val grades = summary.grades.filter { it.countsInAverage }
    Canvas(modifier.semantics { contentDescription = "Átlag alakulása" }) {
        val left = 22.dp.toPx(); val right = 16.dp.toPx(); val w = size.width - left - right; val h = size.height - 18.dp.toPx()
        fun y(v: Double) = (h - (v - 0.6) / 4.8 * h).toFloat()
        val dates = (summary.trend.map { it.date } + grades.map { it.date }).map { it.toEpochMilli() }
        if (dates.isEmpty()) return@Canvas
        val t0 = dates.min().toDouble(); val t1 = max(t0 + 1, dates.max().toDouble())
        fun x(ms: Long) = (left + (ms - t0) / (t1 - t0) * w).toFloat()
        val grid = K.pencil.copy(alpha = 0.25f)
        val label = android.graphics.Paint().apply {
            this.color = android.graphics.Color.argb(150, 140, 135, 125); textSize = 10.dp.toPx(); isAntiAlias = true
            textAlign = android.graphics.Paint.Align.RIGHT
        }
        for (v in 1..5) {
            drawLine(grid, Offset(left, y(v.toDouble())), Offset(left + w, y(v.toDouble())), 0.6.dp.toPx())
            drawContext.canvas.nativeCanvas.drawText("$v", size.width, y(v.toDouble()) + 3.5.dp.toPx(), label)
        }
        summary.classAverage?.let {
            drawLine(K.pencil, Offset(left, y(it)), Offset(left + w, y(it)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
        }
        clipRect(right = left + w * drawn + 1) {
            val p = Path()
            summary.trend.forEachIndexed { i, pt -> val px = x(pt.date.toEpochMilli()); val py = y(pt.value); if (i == 0) p.moveTo(px, py) else p.lineTo(px, py) }
            drawPath(p, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            for (g in grades) {
                val heavy = g.weightPercent > 100
                drawCircle(if (heavy) K.redPen else K.paper.copy(alpha = 0.6f), if (heavy) 5.dp.toPx() else 3.5.dp.toPx(), Offset(x(g.date.toEpochMilli()), y((g.value ?: 0).toDouble())))
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = K.contentX - 8.dp, end = 18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        val first = summary.trend.firstOrNull()?.date; val last = summary.trend.lastOrNull()?.date
        MarginNote(first?.let { KretaDate.dayLabel(it, weekday = false) } ?: "", size = 10.sp)
        summary.classAverage?.let { MarginNote("--- osztály ${it.hu()}", size = 10.sp) }
        MarginNote(last?.let { KretaDate.dayLabel(it, weekday = false) } ?: "", size = 10.sp)
    }
}

@Composable
private fun WhatIf(summary: SubjectSummary, color: Color) {
    var pick by remember { mutableIntStateOf(5) }
    var heavy by remember { mutableStateOf(false) }
    PaperSlip("whatif-${summary.subject.key}", Modifier.padding(start = K.contentX, end = 28.dp), tape = color) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (v in 1..5) {
                    Box(Modifier.size(44.dp).clickable(role = Role.RadioButton, onClickLabel = "$v-es") { pick = v }, contentAlignment = Alignment.Center) {
                        Text("$v", style = KFont.condensed(30.sp, if (pick == v) K.redPen else K.ink))
                        if (pick == v) Canvas(Modifier.matchParentSize()) {
                            drawTrimmed(penCirclePath(Size(size.width, size.height), v), 1f, K.redPen, 2.5.dp.toPx())
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Témazáró (200%)", style = KFont.body(14.sp, K.ink), modifier = Modifier.weight(1f))
                Switch(heavy, { heavy = it }, colors = SwitchDefaults.colors(checkedTrackColor = K.redPen, checkedThumbColor = K.paper,
                    uncheckedTrackColor = K.paperShade, uncheckedThumbColor = K.pencil, uncheckedBorderColor = K.pencil))
            }
            val next = Averages.whatIf(summary.grades, pick, if (heavy) 200 else 100)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("új átlag:", style = KFont.body(14.sp, K.ink.copy(alpha = 0.7f)), modifier = Modifier.padding(bottom = 6.dp))
                Text(next?.hu() ?: "–", style = KFont.condensed(40.sp, K.ink))
                val a = summary.average
                if (next != null && a != null) {
                    Text(if (next >= a) "+${(next - a).hu()}" else (next - a).hu(), style = KFont.body(14.sp, if (next >= a) K.green else K.redPen, FontWeight.Bold),
                        modifier = Modifier.padding(bottom = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun GradeLine(model: AppModel, g: Grade) {
    val line = K.pencil.copy(alpha = 0.15f)
    Row(
        Modifier.fillMaxWidth().drawBehind { drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 0.5.dp.toPx()) }
            .padding(end = 18.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(K.marginX - 4.dp), contentAlignment = Alignment.CenterEnd) {
            Text(KretaDate.dayLabel(g.date, weekday = false), style = KFont.body(11.sp, K.pencil), maxLines = 1)
        }
        Spacer(Modifier.width(12.dp))
        if (model.isHidden(g)) {
            Box(Modifier.clickable(onClickLabel = "Rejtett új jegy — koppints a felfedéshez") { model.reveal(g.id) }.blur(9.dp)) {
                CircledGrade(gradeText(g), size = 30.dp, seed = g.id.length)
            }
        } else {
            CircledGrade(gradeText(g), size = 30.dp, seed = g.id.length, animate = false)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val topic = g.topic
            Text(if (!topic.isNullOrEmpty()) topic else g.mode ?: "Értékelés", style = KFont.body(14.sp, K.paper, FontWeight.SemiBold))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!topic.isNullOrEmpty()) g.mode?.let { Text(it, style = KFont.body(12.sp, K.paper.copy(alpha = 0.6f))) }
                Text(g.teacher, style = KFont.body(12.sp, K.paper.copy(alpha = 0.5f)))
            }
        }
        if (g.weightPercent != 100) MarginNote("${g.weightPercent}%", color = K.redPen, size = 11.sp)
    }
}
