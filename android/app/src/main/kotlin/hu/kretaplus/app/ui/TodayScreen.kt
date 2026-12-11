package hu.kretaplus.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.kretaplus.app.AppModel
import hu.kretaplus.app.Route
import hu.kretaplus.app.design.CircledGrade
import hu.kretaplus.app.design.CorrectionTape
import hu.kretaplus.app.design.EmptyNote
import hu.kretaplus.app.design.FitText
import hu.kretaplus.app.design.FoilCover
import hu.kretaplus.app.design.Glyph
import hu.kretaplus.app.design.K
import hu.kretaplus.app.design.KFont
import hu.kretaplus.app.design.MarginNote
import hu.kretaplus.app.design.PaperSlip
import hu.kretaplus.app.design.PenCheckbox
import hu.kretaplus.app.design.PenGlyph
import hu.kretaplus.app.design.ScratchReveal
import hu.kretaplus.app.design.SectionHeader
import hu.kretaplus.app.design.Sticker
import hu.kretaplus.app.design.SubjectPalette
import hu.kretaplus.app.design.SyncBadge
import hu.kretaplus.app.design.gradeText
import hu.kretaplus.app.design.hardShadow
import hu.kretaplus.app.design.hex
import hu.kretaplus.app.design.highlighted
import hu.kretaplus.app.design.penStrike
import hu.kretaplus.kit.AnnouncedTest
import hu.kretaplus.kit.BreakCountdown
import hu.kretaplus.kit.Grade
import hu.kretaplus.kit.KretaDate
import hu.kretaplus.kit.Lesson
import hu.kretaplus.kit.LessonPhase
import hu.kretaplus.kit.Snapshot
import hu.kretaplus.kit.StudyAgenda
import hu.kretaplus.kit.StudyItem
import hu.kretaplus.kit.SyncStatus
import hu.kretaplus.kit.TodayLogic
import hu.kretaplus.kit.WrappedEdition
import hu.kretaplus.kit.WrappedEngine
import java.time.Instant

@Composable
fun TodayScreen(model: AppModel) {
    RefreshablePage(model) {
        val s = model.snapshot
        if (s == null) {
            EmptyNote(if (model.syncing) "Lapozom a naplót…" else "Még nincs adat. Húzd le a frissítéshez.", Modifier.padding(top = 120.dp))
        } else {
            TodayContent(model, s)
        }
    }
}

@Composable
private fun TodayContent(model: AppModel, s: Snapshot) {
    val now = model.now
    // Masthead: date in the margin, sync sticker top right
    Row(Modifier.fillMaxWidth().padding(start = K.contentX, end = 18.dp, top = 8.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            MarginNote(KretaDate.dayLabel(now), color = K.redPen)
            Text("Ma", style = KFont.condensed(64.sp))
        }
        Box(Modifier.padding(top = 10.dp)) {
            SyncBadge(model.status, model.syncing, model.isDemo, now) { model.push(Route.Debug) }
        }
    }
    val err = model.status.lastError
    if (model.status.health(now) == SyncStatus.Health.Failing && !model.isDemo && err != null) FailureStrip(err) { model.push(Route.Debug) }

    NowCard(model, s)
    CountdownStrip(s, now)

    val fresh = TodayLogic.newGrades(model.newSince, s.grades)
    if (fresh.isNotEmpty()) {
        SectionHeader("Új jegyek", "${fresh.size} db, mióta nem néztél be")
        NewGradesRow(model, fresh)
    }
    TodayLogic.nextTest(now, s.tests)?.let { t ->
        SectionHeader("Következő számonkérés")
        Box(Modifier.padding(start = K.contentX, end = 28.dp).clickable { model.push(Route.TestDetail(t.id)) }) { NextTestSlip(t, now) }
    }
    StudyTodaySection(model, s.tests, now)
    WrappedTeaser(model, now)

    val today = TodayLogic.lessons(now, s.lessons)
    if (today.isEmpty() || today.all { it.end < now }) {
        TodayLogic.nextSchoolDay(now, s.lessons)?.let { (day, lessons) ->
            val title = if (KretaDate.isSameDay(day, KretaDate.addDays(1, now))) "Holnap" else KretaDate.dayLabel(day).replaceFirstChar { it.uppercase() }
            SectionHeader(title, "${lessons.count { !it.isCancelled }} óra")
            TimetableList(lessons, now)
        }
    }
    if (today.isNotEmpty()) {
        SectionHeader("Mai órarend", "${today.count { !it.isCancelled }} óra")
        TimetableList(today, now)
    }
    BottomSpace()
}

@Composable
private fun FailureStrip(message: String, onTap: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(start = K.contentX, end = 18.dp, top = 8.dp, bottom = 8.dp)
            .clip(RoundedCornerShape(2.dp)).background(K.redPen).clickable(role = Role.Button, onClick = onTap).padding(12.dp),
    ) {
        Text("A szinkron akadozik", style = KFont.body(14.sp, K.paper, FontWeight.Bold))
        Text(message, style = KFont.body(12.sp, K.paper), maxLines = 3, overflow = TextOverflow.Ellipsis)
        Text("Koppints a részletekért", style = KFont.body(11.sp, K.paper, FontWeight.SemiBold).copy(textDecoration = TextDecoration.Underline))
    }
}

/** The hero: live countdown for the current lesson / break / first lesson. */
@Composable
private fun NowCard(model: AppModel, s: Snapshot) {
    val now = rememberNow(model)
    when (val phase = TodayLogic.phase(now, s.lessons)) {
        is LessonPhase.InLesson -> {
            val l = phase.lesson
            Hero("most: ${l.number?.let { "$it. óra" } ?: "óra"} · ${l.room}", phase.remainingSeconds, "van hátra ebből:", l,
                TodayLogic.lessons(now, s.lessons).firstOrNull { it.start >= l.end && !it.isCancelled })
        }
        is LessonPhase.BreakBefore -> Hero("szünet", phase.startsInSeconds, "múlva kezdődik:", phase.lesson, null)
        is LessonPhase.BeforeSchool -> Hero("első óra ${KretaDate.time(phase.lesson.start)}", phase.startsInSeconds, "múlva kezdődik:", phase.lesson, null)
        is LessonPhase.DayOver -> Quiet("Mára ennyi volt.", phase.next)
        is LessonPhase.NoLessons -> Quiet("Ma nincs óra. Ezt a napot neked írták.", phase.next)
    }
}

@Composable
private fun Quiet(text: String, next: Lesson?) {
    Column(Modifier.padding(start = K.contentX, end = 24.dp, top = 18.dp, bottom = 18.dp)) {
        Text(text, style = KFont.display(30.sp))
        if (next != null) {
            Text("Következő: ${next.displayName}, ${KretaDate.dayLabel(next.start)} ${KretaDate.time(next.start)}",
                style = KFont.body(14.sp, K.paper.copy(alpha = 0.75f)), modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun Hero(kicker: String, seconds: Double, caption: String, lesson: Lesson, next: Lesson?) {
    val color = SubjectPalette.color(lesson.subject?.key ?: lesson.name)
    Column(Modifier.padding(start = K.contentX, end = 18.dp, top = 12.dp, bottom = 12.dp)) {
        MarginNote(kicker, color = K.highlighter)
        FitText(TodayLogic.countdown(seconds), KFont.condensed(112.sp).copy(fontFeatureSettings = "tnum"),
            Modifier.offset(y = (-6).dp).semantics { contentDescription = "${(seconds / 60).toInt()} perc" })
        Text(caption, style = KFont.body(14.sp, K.paper.copy(alpha = 0.7f)))
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f, fill = false).rotate(-1.5f).background(color).padding(horizontal = 8.dp, vertical = 2.dp)) {
                FitText(lesson.displayName, KFont.display(34.sp, K.ink), minScale = 0.6f, maxLines = 2)
            }
            val sub = lesson.substituteTeacher
            if (lesson.isSubstituted && sub != null) {
                Sticker(K.tape, angle = 5f) { Text("helyettes: $sub", style = KFont.body(12.sp, K.ballpoint, FontWeight.Bold)) }
            }
        }
        if (next != null) {
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MarginNote("utána")
                Text("${next.displayName} · ${next.room} · ${KretaDate.time(next.start)}", style = KFont.body(14.sp, K.paper.copy(alpha = 0.85f), FontWeight.SemiBold))
            }
        }
    }
}

/** Countdowns to the next break and to the end of the school year. */
@Composable
private fun CountdownStrip(s: Snapshot, now: Instant) {
    Row(Modifier.padding(start = K.contentX, top = 10.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        BreakCountdown.nextBreak(now, s.calendar)?.let { CountdownChip(it.days, it.label.lowercase(), K.sky, -3f) }
        val e = BreakCountdown.endOfYear(now, s.calendar)
        CountdownChip(e.days, "tanév vége", K.highlighter, 2f)
    }
}

@Composable
private fun CountdownChip(days: Int, label: String, color: Color, angle: Float) {
    val shape = RoundedCornerShape(2.dp)
    Row(
        Modifier.rotate(angle).hardShadow(shape, dy = 2.dp, alpha = 0.4f).clip(shape).background(color).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("$days", style = KFont.condensed(26.sp, K.ink))
        Text(if (days == 0) "ma: $label" else "nap — $label", style = KFont.body(12.sp, K.ink, FontWeight.SemiBold), modifier = Modifier.padding(bottom = 4.dp), maxLines = 1)
    }
}

/** New grades as paper slips, hidden under foil until scratched (grade reveal). */
@Composable
fun NewGradesRow(model: AppModel, grades: List<Grade>) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = K.contentX, end = 24.dp, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        for (g in grades) RevealableGradeSlip(model, g)
    }
}

@Composable
private fun RevealableGradeSlip(model: AppModel, g: Grade) {
    val color = SubjectPalette.color(g.subject.key)
    PaperSlip(g.id, Modifier.width(112.dp), tape = color) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(g.subject.name, style = KFont.body(14.sp, K.ink, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.size(72.dp, 66.dp), contentAlignment = Alignment.Center) {
                if (model.isHidden(g)) {
                    ScratchReveal(Modifier.size(72.dp, 66.dp), onReveal = { model.reveal(g.id) },
                        content = { Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) { CircledGrade(gradeText(g), size = 44.dp, seed = g.id.length) } },
                        cover = { FoilCover("kaparj", color, Modifier.matchParentSize()) })
                } else {
                    CircledGrade(gradeText(g), size = 44.dp, seed = g.id.length)
                }
            }
            Text(g.mode ?: "", style = KFont.body(11.sp, K.ink.copy(alpha = 0.7f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (g.weightPercent != 100) MarginNote("${g.weightPercent}%", color = K.redPen, size = 10.sp)
        }
    }
}

/** "Mai tanulás": today's revision steps, the latest missed one carried over, tomorrow previewed. */
@Composable
fun StudyTodaySection(model: AppModel, tests: List<AnnouncedTest>, now: Instant) {
    val done = model.revisionDone
    val agenda = StudyAgenda.make(tests, now, done)
    if (agenda.today.isEmpty() && agenda.tomorrow.isEmpty()) return
    val left = agenda.today.filter { it.id !in done }.sumOf { it.session.minutes }
    SectionHeader("Mai tanulás", if (agenda.today.isEmpty()) "ma szabad" else if (left == 0) "mára kész" else "még $left perc")
    if (agenda.today.isEmpty()) {
        Text("Mára nincs ismétlés. Holnap indul:", style = KFont.body(14.sp, K.paper.copy(alpha = 0.7f)),
            modifier = Modifier.padding(start = K.contentX, top = 6.dp, bottom = 6.dp))
    }
    val haptics = LocalHapticFeedback.current
    for (item in agenda.today) {
        StudyRow(item, item.id in done, now, onToggle = {
            if (item.id !in done) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            model.toggleRevision(item.id)
        }, onOpen = { model.push(Route.TestDetail(item.test.id)) })
    }
    agenda.tomorrow.take(3).forEachIndexed { i, item ->
        Row(Modifier.fillMaxWidth().padding(end = 18.dp, top = if (i == 0) 9.dp else 3.dp, bottom = 3.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.width(K.marginX - 4.dp), contentAlignment = Alignment.TopEnd) { if (i == 0) MarginNote("holnap", size = 10.sp) }
            Spacer(Modifier.width(12.dp))
            Text("${item.test.subject.name}: ${item.session.task}", style = KFont.body(13.sp, K.paper.copy(alpha = 0.6f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun StudyRow(item: StudyItem, done: Boolean, now: Instant, onToggle: () -> Unit, onOpen: () -> Unit) {
    val color = SubjectPalette.color(item.test.subject.key)
    val days = KretaDate.daysBetween(now, item.test.date)
    Row(Modifier.fillMaxWidth().padding(end = 18.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.width(K.marginX - 4.dp), horizontalAlignment = Alignment.End) {
            MarginNote("$days nap", color = color, size = 11.sp, maxLines = 1)
            if (item.isOverdue) MarginNote("elmaradt", color = K.redPen, size = 9.sp, maxLines = 1)
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.clickable(role = Role.Checkbox, onClickLabel = if (done) "Kész" else "Nincs kész", onClick = onToggle).padding(2.dp)) {
            PenCheckbox(done)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).clickable(onClick = onOpen)) {
            Text(item.session.task, style = KFont.body(14.sp, K.paper.copy(alpha = if (done) 0.4f else 0.95f))
                .copy(textDecoration = if (done) TextDecoration.LineThrough else null))
            MarginNote("${item.test.subject.name} · ${item.test.mode.lowercase()} · ${item.session.minutes} perc", size = 10.sp)
        }
    }
}

@Composable
fun NextTestSlip(test: AnnouncedTest, now: Instant) {
    val days = KretaDate.daysBetween(now, test.date)
    PaperSlip(test.id, tape = SubjectPalette.color(test.subject.key)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column {
                Text(if (days == 0) "MA" else "$days", style = KFont.condensed(if (days == 0) 40.sp else 56.sp, K.redPen))
                MarginNote(if (days == 0) "" else if (days == 1) "nap (holnap)" else "nap múlva", color = K.ink.copy(alpha = 0.6f), size = 10.sp, maxLines = 1)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(test.subject.name, style = KFont.semi(20.sp, K.ink))
                Text(test.mode, style = KFont.body(14.sp, K.ink.copy(alpha = 0.8f), FontWeight.SemiBold))
                if (test.topic.isNotEmpty()) Text(test.topic, style = KFont.body(14.sp, K.ink.copy(alpha = 0.7f)))
                MarginNote("${KretaDate.dayLabel(test.date)}${test.lessonNumber?.let { ", $it. óra" } ?: ""}", size = 10.sp)
            }
        }
    }
}

/** Today's timetable on lined paper: time in the margin, red strike for cancelled, correction tape for substitutions. */
@Composable
fun TimetableList(lessons: List<Lesson>, now: Instant) {
    Column { for (l in lessons) TimetableRow(l, now) }
}

@Composable
private fun TimetableRow(l: Lesson, now: Instant) {
    val isNow = l.start <= now && now < l.end && !l.isCancelled
    val past = l.end < now
    val line = K.pencil.copy(alpha = 0.18f)
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min)
            .drawBehind { drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 0.6.dp.toPx()) }
            .padding(end = 18.dp, top = 9.dp, bottom = 9.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "${KretaDate.time(l.start)}, ${l.displayName}${if (l.isCancelled) ", elmarad" else ""}${l.substituteTeacher?.let { ", helyettes: $it" } ?: ""}, ${l.room}"
            },
    ) {
        Column(Modifier.width(K.marginX - 8.dp), horizontalAlignment = Alignment.End) {
            Text(KretaDate.time(l.start), style = KFont.body(12.sp, if (isNow) K.highlighter else K.pencil, FontWeight.SemiBold))
            l.number?.let { Text("$it.", style = KFont.note(11.sp, K.pencil.copy(alpha = 0.8f))) }
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.width(4.dp).fillMaxHeight().background(SubjectPalette.color(l.subject?.key ?: l.name).copy(alpha = if (l.isCancelled) 0.35f else 1f), RoundedCornerShape(1.dp)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(l.displayName, style = KFont.semi(19.sp, if (isNow) K.ink else K.paper.copy(alpha = if (past) 0.55f else 1f)),
                modifier = Modifier.highlighted(isNow).penStrike(l.isCancelled, l.id.length))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val sub = l.substituteTeacher
                when {
                    l.isCancelled -> Text("ELMARAD", style = KFont.note(12.sp, K.redPen))
                    sub != null && sub.isNotEmpty() -> CorrectionTape(l.teacher, sub)
                    else -> Text(l.teacher, style = KFont.body(14.sp, K.paper.copy(alpha = if (past) 0.4f else 0.6f)), maxLines = 1)
                }
                if (l.room.isNotEmpty()) MarginNote(l.room, size = 11.sp, maxLines = 1)
            }
            val topic = l.topic
            if (!topic.isNullOrEmpty() && !l.isCancelled) Text(topic, style = KFont.body(12.sp, K.paper.copy(alpha = 0.45f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** December: Év Wrapped is ready. After a semester: Félév Wrapped. */
@Composable
private fun WrappedTeaser(model: AppModel, now: Instant) {
    val month = KretaDate.month(now)
    if (!(month == 12 || month == 1 || month == 2 || month == 6 || month == 7 || model.isDemo)) return
    val edition: WrappedEdition = when (month) {
        12 -> WrappedEdition.Year(KretaDate.year(now))
        1 -> WrappedEdition.Year(KretaDate.year(now) - 1)
        else -> WrappedEngine.semesterEdition(now, model.snapshot?.calendar ?: emptyList())
    }
    val shape = RoundedCornerShape(2.dp)
    Row(
        Modifier.padding(start = K.contentX - 8.dp, end = 24.dp, top = 26.dp).rotate(-1.2f)
            .hardShadow(shape, dy = 4.dp, alpha = 0.45f).clip(shape).background(K.highlighter)
            .clickable(role = Role.Button) { model.openWrapped(edition) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            MarginNote("kész a", color = K.ink.copy(alpha = 0.7f), size = 11.sp)
            FitText(edition.title, KFont.condensed(30.sp, K.ink), minScale = 0.6f)
            Text("Az éved, ahogy a napló látta. Kb. 2 perc.", style = KFont.body(12.sp, K.ink.copy(alpha = 0.8f)))
        }
        PenGlyph(Glyph.Arrow, K.ink, Modifier.size(28.dp))
    }
}

