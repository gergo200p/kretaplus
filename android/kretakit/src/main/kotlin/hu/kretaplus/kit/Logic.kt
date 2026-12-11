package hu.kretaplus.kit

import java.time.Instant
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class TrendPoint(val date: Instant, val value: Double)

data class SubjectSummary(
    val subject: Subject,
    val grades: List<Grade>,
    val average: Double?,
    val classAverage: Double?,
    /** (date, running weighted average) points for the trend chart */
    val trend: List<TrendPoint>,
) {
    val id: String get() = subject.key
}

object Averages {
    /** Weighted average of mid-year numeric grades. Weight is `SulySzazalekErteke` (100 = normal, 200 = témazáró). */
    fun weighted(grades: List<Grade>): Double? {
        val g = grades.filter { it.countsInAverage }
        val wsum = g.sumOf { it.weightPercent }
        if (wsum <= 0) return null
        return g.sumOf { (it.value ?: 0).toDouble() * it.weightPercent } / wsum
    }

    /** Running weighted average after each grade, in chronological order (one point per day). */
    fun trend(grades: List<Grade>): List<TrendPoint> {
        val points = mutableListOf<TrendPoint>()
        var wsum = 0; var total = 0.0
        for (g in grades.filter { it.countsInAverage }.sortedBy { it.date }) {
            wsum += g.weightPercent
            total += (g.value ?: 0).toDouble() * g.weightPercent
            val p = TrendPoint(g.date, total / wsum)
            if (points.isNotEmpty() && KretaDate.isSameDay(points.last().date, g.date)) points[points.size - 1] = p else points.add(p)
        }
        return points
    }

    /** What would the average become with one extra grade? */
    fun whatIf(grades: List<Grade>, adding: Int, weightPercent: Int = 100): Double? {
        val s = grades.firstOrNull()?.subject ?: return null
        val extra = Grade("whatif", Instant.now(), Instant.now(), null, s, null, null, GradeType.MidYear, adding, "$adding", weightPercent, "")
        return weighted(grades + extra)
    }

    fun summaries(grades: List<Grade>, classAverages: List<ClassAverage> = emptyList()): List<SubjectSummary> {
        val classAvg = classAverages.associate { it.subjectKey to it.classAverage }
        return grades.groupBy { it.subject.key }.values.map { list ->
            SubjectSummary(list.first().subject, list.sortedByDescending { it.date }, weighted(list), classAvg[list.first().subject.key], trend(list))
        }.sortedByDescending { it.average ?: 0.0 }
    }

    /** Simple mean of the subject averages (what students call "the total average"). */
    fun overall(summaries: List<SubjectSummary>): Double? {
        val avgs = summaries.mapNotNull { it.average }
        return if (avgs.isEmpty()) null else avgs.average()
    }

    /** Rounded grade the way Hungarian teachers usually round (x.5 rounds up). */
    fun rounded(avg: Double): Int = min(5, max(1, floor(avg + 0.5).toInt()))
}

sealed class LessonPhase {
    data class InLesson(val lesson: Lesson, val remainingSeconds: Double) : LessonPhase()
    data class BreakBefore(val lesson: Lesson, val startsInSeconds: Double) : LessonPhase()
    data class BeforeSchool(val lesson: Lesson, val startsInSeconds: Double) : LessonPhase()
    data class DayOver(val next: Lesson?) : LessonPhase()
    data class NoLessons(val next: Lesson?) : LessonPhase()
}

object TodayLogic {
    fun lessons(on: Instant, all: List<Lesson>): List<Lesson> = all.filter { KretaDate.isSameDay(it.start, on) }.sortedBy { it.start }

    /** Lessons of the next school day after `day` (skipping empty days), within 14 days. */
    fun nextSchoolDay(after: Instant, all: List<Lesson>): Pair<Instant, List<Lesson>>? {
        for (i in 1..14) {
            val d = KretaDate.addDays(i, KretaDate.startOfDay(after))
            if (lessons(d, all).any { !it.isCancelled }) return d to lessons(d, all)
        }
        return null
    }

    fun phase(now: Instant, all: List<Lesson>): LessonPhase {
        val today = lessons(now, all).filter { !it.isCancelled }
        val upcoming = all.filter { !it.isCancelled && it.start > now }.minByOrNull { it.start }
        if (today.isEmpty()) return LessonPhase.NoLessons(upcoming)
        today.firstOrNull { it.start <= now && now < it.end }?.let { return LessonPhase.InLesson(it, secondsBetween(now, it.end)) }
        today.firstOrNull { it.start > now }?.let { next ->
            return if (next.id == today.first().id) LessonPhase.BeforeSchool(next, secondsBetween(now, next.start))
            else LessonPhase.BreakBefore(next, secondsBetween(now, next.start))
        }
        return LessonPhase.DayOver(upcoming)
    }

    fun nextLesson(after: Instant, all: List<Lesson>) = all.filter { !it.isCancelled && it.start > after }.minByOrNull { it.start }

    fun nextTest(after: Instant, tests: List<AnnouncedTest>) = tests.filter { it.date >= KretaDate.startOfDay(after) }.minByOrNull { it.date }

    fun newGrades(since: Instant?, grades: List<Grade>): List<Grade> =
        if (since == null) emptyList() else grades.filter { it.recordedAt > since }.sortedByDescending { it.recordedAt }

    fun homeworkDue(on: Instant, hw: List<Homework>) = hw.filter { KretaDate.isSameDay(it.dueAt, on) }

    /** "mm:ss" or "h:mm:ss" countdown string. */
    fun countdown(seconds: Double): String {
        val s = max(0, ceil(seconds).toInt())
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }
}

/** Countdowns to the next break and to the end of the school year, from the school calendar. */
object BreakCountdown {
    data class Target(val label: String, val date: Instant, val days: Int)

    fun nextBreak(now: Instant, calendar: List<SchoolCalendarDay>): Target? {
        val today = KretaDate.startOfDay(now)
        val first = calendar.filter { it.kind == CalendarDayKind.SchoolBreak && it.date >= today }.minByOrNull { it.date } ?: return null
        return Target(first.label, first.date, KretaDate.daysBetween(today, first.date))
    }

    fun endOfYear(now: Instant, calendar: List<SchoolCalendarDay>): Target {
        val today = KretaDate.startOfDay(now)
        calendar.filter { it.kind == CalendarDayKind.LastDay && it.date >= today }.minByOrNull { it.date }?.let {
            return Target("Utolsó tanítási nap", it.date, KretaDate.daysBetween(today, it.date))
        }
        // Fallback: Hungarian school years end mid-June.
        val y = if (KretaDate.month(now) >= 7) KretaDate.year(now) + 1 else KretaDate.year(now)
        val d = KretaDate.make(y, 6, 19)
        return Target("Utolsó tanítási nap", d, KretaDate.daysBetween(today, d))
    }

    /** Hungarian school year that contains the date: Sep 1 – Aug 31. */
    fun schoolYear(containing: Instant): Pair<Instant, Instant> {
        val y = if (KretaDate.month(containing) >= 9) KretaDate.year(containing) else KretaDate.year(containing) - 1
        return KretaDate.make(y, 9, 1) to KretaDate.make(y + 1, 8, 31, 23, 59)
    }
}

data class RevisionSession(val testId: String, val day: Instant, val minutes: Int, val task: String) {
    val id: String get() = "$testId-${KretaDate.queryString(day)}"
}

/**
 * Spreads revision over the days before a test, heavier towards the end but never on the test day
 * itself, and skipping days already crowded by other tests.
 */
object RevisionPlanner {
    /**
     * The plan is anchored to the day the test was announced (not to today), so it stays the same from
     * one day to the next: day 1 is always the notebook pass, the last day the quick review. Sessions on
     * days already gone are still returned, so they can be ticked off or shown as missed.
     */
    fun plan(test: AnnouncedTest, now: Instant, otherTests: List<AnnouncedTest> = emptyList()): List<RevisionSession> {
        val today = KretaDate.startOfDay(now)
        val testDay = KretaDate.startOfDay(test.date)
        if (KretaDate.daysBetween(today, testDay) < 1) return emptyList()
        val anchor = minOf(today, KretaDate.startOfDay(test.announcedAt))
        val daysFromAnchor = KretaDate.daysBetween(anchor, testDay)
        val isBig = test.mode.folded.let { it.contains("temazaro") || it.contains("dolgozat") }
        val totalMinutes = if (isBig) 180 else 90
        val window = min(daysFromAnchor, if (isBig) 6 else 3)
        if (window < 1) return emptyList()
        val days = (1..window).map { KretaDate.addDays(-it, testDay) }.filter { it >= anchor }.reversed()
        val busy = otherTests.filter { it.id != test.id }.map { KretaDate.queryString(it.date) }.toSet()
        val usable = days.filter { busy.contains(KretaDate.queryString(KretaDate.addDays(1, it))).not() || days.size <= 2 }
        val chosen = usable.ifEmpty { days }
        if (chosen.isEmpty()) return emptyList()
        // Weights 1, 2, 3… so later days get more.
        val wsum = (1..chosen.size).sum().toDouble()
        val steps = taskTemplates(isBig, chosen.size, test.topic)
        return chosen.mapIndexed { i, day ->
            val minutes = max(15, (totalMinutes * (i + 1) / wsum / 5).roundToInt() * 5)
            RevisionSession(test.id, day, minutes, steps[i])
        }
    }

    fun taskTemplates(isBig: Boolean, count: Int, topic: String): List<String> {
        val t = topic.ifEmpty { "az anyag" }
        val pool = listOf(
            "Füzet átfutása: $t — mi az, amit nem értesz?",
            "Jegyzet egy oldalra: $t lényege, saját szavakkal.",
            "Feladatok: 5 könnyű + 3 nehezebb példa.",
            "Régi hibák: nézd át a javított dolgozatokat.",
            "Kikérdezés: mondd el hangosan, mintha te tanítanád.",
            "Próbadolgozat időre, utána javítás piros tollal.",
            "Gyors ismétlés + korán alvás. Ennyi.",
        )
        if (count == 1) return listOf("Gyors ismétlés: $t — jegyzet, 3 feladat, alvás.")
        return pool.take(max(0, count - 1)) + pool.last()
    }
}

/** One line of the Today tab's study list. */
data class StudyItem(
    val session: RevisionSession,
    val test: AnnouncedTest,
    /** A session from an earlier day that was not ticked off, while its test is still ahead. */
    val isOverdue: Boolean,
) {
    val id: String get() = session.id
}

data class StudyAgendaResult(val today: List<StudyItem>, val tomorrow: List<StudyItem>)

object StudyAgenda {
    /**
     * What to study today: today's sessions of every upcoming test plus the latest one not ticked off,
     * most urgent test first. `tomorrow` is a preview of the next day's sessions.
     */
    fun make(tests: List<AnnouncedTest>, now: Instant, done: Set<String>): StudyAgendaResult {
        val today = KretaDate.startOfDay(now)
        val tomorrow = KretaDate.addDays(1, today)
        val t = mutableListOf<StudyItem>(); val n = mutableListOf<StudyItem>()
        for (test in tests.sortedBy { it.date }) {
            val plan = RevisionPlanner.plan(test, now, tests)
            // Only the most recent missed step carries over: a wall of "missed" rows helps nobody.
            plan.lastOrNull { KretaDate.startOfDay(it.day) < today && it.id !in done }?.let { t.add(StudyItem(it, test, true)) }
            for (s in plan) {
                val day = KretaDate.startOfDay(s.day)
                if (day == today) t.add(StudyItem(s, test, false)) else if (day == tomorrow) n.add(StudyItem(s, test, false))
            }
        }
        t.sortWith(compareBy<StudyItem> { it.test.date }.thenBy { it.session.day })
        return StudyAgendaResult(t, n)
    }

    /** The tick-off state is stored as `id|id|…` (shared by the Today tab and the test page). */
    fun doneSet(raw: String): Set<String> = raw.split("|").filter { it.isNotEmpty() }.toSet()
    fun toggled(id: String, raw: String): String {
        val s = doneSet(raw).toMutableSet()
        if (!s.remove(id)) s.add(id)
        return s.sorted().joinToString("|")
    }
}
