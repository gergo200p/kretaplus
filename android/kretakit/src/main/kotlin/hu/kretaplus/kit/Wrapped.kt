package hu.kretaplus.kit

import java.time.Instant
import kotlin.math.max
import kotlin.math.sqrt

sealed class WrappedEdition {
    /** Calendar year */
    data class Year(val year: Int) : WrappedEdition()
    /** School year starting `startYear`, semester 1 or 2 */
    data class Semester(val startYear: Int, val half: Int) : WrappedEdition()

    val title: String
        get() = when (this) {
            is Year -> "Év Wrapped $year"
            is Semester -> "Félév Wrapped $startYear/${(startYear + 1).toString().takeLast(2)} · ${if (half == 1) "I." else "II."} félév"
        }

    val shortTitle: String
        get() = when (this) {
            is Year -> "$year"
            is Semester -> if (half == 1) "I. félév" else "II. félév"
        }

    fun range(semesterEnd: Instant? = null): Pair<Instant, Instant> = when (this) {
        is Year -> KretaDate.make(year, 1, 1) to KretaDate.make(year, 12, 31, 23, 59)
        is Semester -> {
            val mid = semesterEnd ?: KretaDate.make(startYear + 1, 1, 23)
            if (half == 1) KretaDate.make(startYear, 9, 1) to KretaDate.addDays(1, mid).minusSeconds(60)
            else KretaDate.addDays(1, mid) to KretaDate.make(startYear + 1, 6, 30, 23, 59)
        }
    }

    fun contains(i: Instant, semesterEnd: Instant? = null): Boolean = range(semesterEnd).let { i >= it.first && i <= it.second }
}

enum class Archetype(val title: String, val blurb: String) {
    Hajrazo("A Hajrázó", "Félévközben alszol, a hajrában felrobbansz. A jegyeid az utolsó hetekben javulnak a legtöbbet. Stresszes? Igen. Működik? Szintén."),
    StabilOtos("A Stabil Ötös", "Nálad a négyes már rossz napnak számít. Kiszámítható vagy, mint a csengő — csak kevésbé idegesítő."),
    ComebackKid("A Comeback Kid", "Rosszul kezdtél, aztán fordítottál. Ez nem szerencse, ez sztori. Filmet is lehetne belőle csinálni, de inkább ne."),
    CsendesZseni("A Csendes Zseni", "Nem jelentkezel mindig, de amikor igen, az ötös. A háttérből irányítod a naplót."),
    Kaoszmagus("A Káoszmágus", "Egyes és ötös ugyanazon a héten? Nálad ez nem hiba, hanem stílus. A naplód egy hullámvasút."),
    Tulelo("A Túlélő", "Nem mindig volt szép, de végigcsináltad. A túlélés is teljesítmény, ezt írd fel."),
}

data class WrappedSubjectStat(val subject: Subject, val average: Double, val gradeCount: Int)
data class ComebackStat(val subject: Subject, val from: Double, val to: Double)
data class HeatCell(val day: Instant, val count: Int, val isHellWeek: Boolean)

data class WrappedReport(
    val edition: WrappedEdition,
    val studentFirstName: String,
    val periodStart: Instant,
    val periodEnd: Instant,
    /** First day we actually have data for (the API only serves the current school year). */
    val coverageStart: Instant?,
    val coverageNote: String?,
    val lessonsAttended: Int,
    val minutesInClass: Int,
    val gradeCount: Int,
    val distribution: Map<Int, Int>,
    val mostCommonGrade: Int?,
    val overallAverage: Double?,
    val mainCharacter: WrappedSubjectStat?,
    val comeback: ComebackStat?,
    val bossFight: WrappedSubjectStat?,
    val longestFiveStreak: Int,
    val streakSubjects: List<String>,
    val streakStart: Instant?,
    val streakEnd: Instant?,
    val hellWeekStart: Instant?,
    val hellWeekTests: List<AnnouncedTest>,
    /** day → number of tests for the 5 weeks around the hell week (for the heatmap) */
    val heatmap: List<HeatCell>,
    val topTeacher: String?,
    val topTeacherCount: Int,
    val topTeacherAverage: Double?,
    val earlyLessons: Int,
    val earliestStart: Instant?,
    val absenceLessons: Int,
    val absenceDays: Int,
    val lateCount: Int,
    val lateMinutes: Int,
    val justifiedShare: Double,
    val archetype: Archetype,
    val archetypeReason: String,
)

object WrappedEngine {
    /** Év Wrapped for year Y unlocks on Dec 1 of Y; before that, last year's is shown. */
    fun yearEdition(now: Instant): WrappedEdition {
        val y = KretaDate.year(now)
        return if (now >= KretaDate.make(y, 12, 1)) WrappedEdition.Year(y) else WrappedEdition.Year(y - 1)
    }

    fun nextYearUnlock(now: Instant): Instant? {
        val unlock = KretaDate.make(KretaDate.year(now), 12, 1)
        return if (now < unlock) unlock else null
    }

    /** Latest semester that has ended. */
    fun semesterEdition(now: Instant, calendar: List<SchoolCalendarDay>): WrappedEdition {
        val (from, to) = BreakCountdown.schoolYear(now)
        val y = KretaDate.year(from)
        fun inYear(d: Instant) = d >= from && d <= to
        val semEnd = calendar.firstOrNull { it.kind == CalendarDayKind.SemesterEnd && inYear(it.date) }?.date ?: KretaDate.make(y + 1, 1, 23)
        val yearEnd = calendar.firstOrNull { it.kind == CalendarDayKind.LastDay && inYear(it.date) }?.date ?: KretaDate.make(y + 1, 6, 19)
        return when {
            now > yearEnd -> WrappedEdition.Semester(y, 2)
            now > semEnd -> WrappedEdition.Semester(y, 1)
            else -> WrappedEdition.Semester(y - 1, 2)
        }
    }

    fun build(s: Snapshot, edition: WrappedEdition, now: Instant): WrappedReport {
        val semEnd = s.calendar.firstOrNull { it.kind == CalendarDayKind.SemesterEnd && edition.contains(it.date) }?.date
        val (rangeStart, rangeEnd) = edition.range(semEnd)
        val end = minOf(rangeEnd, now)
        fun inRange(d: Instant) = d >= rangeStart && d <= end

        val lessons = s.lessons.filter { inRange(it.start) && it.end <= now && !it.isCancelled }
        val absences = s.absences.filter { inRange(it.date) }
        val missed = absences.filter { it.kind == AbsenceKind.Absence }.mapNotNull { a -> a.lessonStart?.let(KretaDate::iso) }.toSet()
        val attended = lessons.filter { KretaDate.iso(it.start) !in missed && it.presence?.folded != "hianyzas" }
        val grades = s.grades.filter { inRange(it.date) && it.value != null && it.type == GradeType.MidYear }
        val tests = s.tests.filter { inRange(it.date) }

        // Coverage honesty
        val earliest = listOfNotNull(s.lessons.firstOrNull()?.start, s.grades.minOfOrNull { it.date }).minOrNull()
        val coverageNote = if (earliest != null && earliest > KretaDate.addDays(14, rangeStart))
            "Adatok: ${KretaDate.dayLabel(earliest, false)} – ${KretaDate.dayLabel(end, false)}. A KRÉTA csak az aktuális tanévet adja ki, a korábbiakat csak akkor látjuk, ha a Kréta+ már akkor is szinkronizált."
        else null

        // Distribution
        val dist = grades.groupingBy { it.value!! }.eachCount()
        val mostCommon = dist.entries.maxWithOrNull(compareBy<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })?.key

        // Subjects
        val bySubject = grades.groupBy { it.subject.key }
        val stats = bySubject.values.mapNotNull { list ->
            val avg = Averages.weighted(list)
            if (list.size < 3 || avg == null) null else WrappedSubjectStat(list[0].subject, avg, list.size)
        }
        // Credibility-weighted: six fives in music shouldn't beat fourteen near-perfect English grades.
        fun credibility(x: WrappedSubjectStat) = (x.average * x.gradeCount + 4.0 * 4) / (x.gradeCount + 4)
        val main = stats.maxWithOrNull(compareBy<WrappedSubjectStat> { credibility(it) }.thenBy { it.gradeCount })
        val boss = stats.filter { it.subject.key != main?.subject?.key }.minByOrNull { it.average }

        // Comeback: first half vs second half of the subject's grades in the period
        var comeback: ComebackStat? = null
        var bestDelta = 0.25
        for (list in bySubject.values) {
            if (list.size < 4) continue
            val sorted = list.sortedBy { it.date }
            val half = sorted.size / 2
            val a = Averages.weighted(sorted.subList(0, half)) ?: continue
            val b = Averages.weighted(sorted.subList(half, sorted.size)) ?: continue
            if (b - a > bestDelta) { bestDelta = b - a; comeback = ComebackStat(sorted[0].subject, a, b) }
        }

        // Longest streak of 5s
        var best = 0; var cur = 0
        var bestStart: Instant? = null; var bestEnd: Instant? = null; var curStart: Instant? = null
        var curSubjects = mutableListOf<String>(); var bestSubjects = listOf<String>()
        for (g in grades.sortedWith(compareBy<Grade> { it.date }.thenBy { it.id })) {
            if (g.value == 5) {
                if (cur == 0) { curStart = g.date; curSubjects = mutableListOf() }
                cur++; curSubjects.add(g.subject.name)
                if (cur > best) { best = cur; bestStart = curStart; bestEnd = g.date; bestSubjects = curSubjects.toList() }
            } else cur = 0
        }

        // Hell week
        val hell = tests.groupBy { KretaDate.startOfWeek(it.date) }.entries
            .maxWithOrNull(compareBy<Map.Entry<Instant, List<AnnouncedTest>>> { it.value.size }.thenByDescending { it.key })
        val heat = mutableListOf<HeatCell>()
        hell?.key?.let { hw ->
            val from = KretaDate.addDays(-14, hw)
            val counts = s.tests.groupingBy { KretaDate.queryString(it.date) }.eachCount()
            for (i in 0 until 35) {
                val d = KretaDate.addDays(i, from)
                heat += HeatCell(d, counts[KretaDate.queryString(d)] ?: 0, d >= hw && d < KretaDate.addDays(7, hw))
            }
        }

        // Teacher
        val top = grades.filter { it.teacher.isNotEmpty() }.groupBy { it.teacher }.maxByOrNull { it.value.size }

        // Early bird
        val early = attended.filter { KretaDate.hour(it.start) < 8 }
        val earliest0 = early.minByOrNull { KretaDate.hour(it.start) * 60 + KretaDate.minute(it.start) }

        // Absences
        val absent = absences.filter { it.kind == AbsenceKind.Absence }
        val lates = absences.filter { it.kind == AbsenceKind.Late }
        val justified = absent.count { it.justification == Justification.Justified }
        val absenceDays = absent.map { KretaDate.queryString(it.date) }.toSet().size

        // Archetype
        val values = grades.mapNotNull { it.value?.toDouble() }
        val mean = if (values.isEmpty()) 0.0 else values.average()
        val sd = if (values.isEmpty()) 0.0 else sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)
        val fivesShare = if (values.isEmpty()) 0.0 else values.count { it == 5.0 }.toDouble() / values.size
        val cutoff = KretaDate.addDays(-35, end)
        val lastWeeks = grades.filter { it.date >= cutoff }
        val lateAvg = Averages.weighted(lastWeeks)
        val restAvg = Averages.weighted(grades.filter { it.date < cutoff })
        val cb = comeback
        val (archetype, reason) = when {
            cb != null && cb.to - cb.from >= 0.7 -> Archetype.ComebackKid to "${cb.subject.name}: ${cb.from.hu()} → ${cb.to.hu()}"
            mean >= 4.55 && sd < 0.75 -> Archetype.StabilOtos to "átlag ${mean.hu()}, szórás ${sd.hu()}"
            lateAvg != null && restAvg != null && lateAvg - restAvg >= 0.45 && lastWeeks.size >= 4 ->
                Archetype.Hajrazo to "utolsó 5 hét: ${lateAvg.hu()}, előtte ${restAvg.hu()}"
            sd >= 1.15 -> Archetype.Kaoszmagus to "szórás ${sd.hu()} — egyesek és ötösök vegyesen"
            mean >= 4.2 && fivesShare >= 0.45 && absent.size < 30 -> Archetype.CsendesZseni to "${(fivesShare * 100).toInt()}% ötös, kevés hiányzás"
            else -> Archetype.Tulelo to "átlag ${mean.hu()}"
        }

        return WrappedReport(
            edition = edition, studentFirstName = s.student.firstName, periodStart = rangeStart, periodEnd = end,
            coverageStart = earliest, coverageNote = coverageNote, lessonsAttended = attended.size,
            minutesInClass = attended.sumOf { (secondsBetween(it.start, it.end) / 60).toInt() },
            gradeCount = grades.size, distribution = dist, mostCommonGrade = mostCommon,
            overallAverage = Averages.overall(Averages.summaries(grades)), mainCharacter = main, comeback = comeback,
            bossFight = boss, longestFiveStreak = best, streakSubjects = bestSubjects, streakStart = bestStart, streakEnd = bestEnd,
            hellWeekStart = hell?.key, hellWeekTests = (hell?.value ?: emptyList()).sortedBy { it.date }, heatmap = heat,
            topTeacher = top?.key, topTeacherCount = top?.value?.size ?: 0, topTeacherAverage = top?.value?.let(Averages::weighted),
            earlyLessons = early.size, earliestStart = earliest0?.start, absenceLessons = absent.size, absenceDays = absenceDays,
            lateCount = lates.size, lateMinutes = lates.sumOf { it.minutesLate ?: 0 },
            justifiedShare = if (absent.isEmpty()) 1.0 else justified.toDouble() / absent.size,
            archetype = archetype, archetypeReason = reason,
        )
    }
}

enum class WrappedSlideKind { Intro, Lessons, Grades, MainCharacter, Comeback, BossFight, Streak, HellWeek, Teacher, EarlyBird, Absences, Personality, Summary }

/** Copy for one slide. The UI decides layout; this decides words and numbers. */
data class WrappedSlide(
    val kind: WrappedSlideKind,
    /** Small top label (margin note) */
    val kicker: String,
    /** The giant thing (number, grade, name) */
    val hero: String,
    /** Headline lines (for kinetic type, one line per entry) */
    val lines: List<String>,
    /** The joke / context line */
    val punchline: String,
    /** Extra small facts */
    val footnotes: List<String>,
)

object WrappedCopy {
    fun slides(r: WrappedReport): List<WrappedSlide> {
        val out = mutableListOf<WrappedSlide>()
        val name = r.studentFirstName
        val period = when (val e = r.edition) {
            is WrappedEdition.Year -> "${e.year}"
            is WrappedEdition.Semester -> "${e.startYear}/${(e.startYear + 1).toString().takeLast(2)} ${if (e.half == 1) "első" else "második"} félév"
        }
        val introHero = when (val e = r.edition) {
            is WrappedEdition.Year -> "${e.year}"
            is WrappedEdition.Semester -> "${if (e.half == 1) "I." else "II."} félév ${e.startYear.toString().takeLast(2)}/${(e.startYear + 1).toString().takeLast(2)}"
        }
        out += WrappedSlide(WrappedSlideKind.Intro, "Kréta+ ${r.edition.shortTitle}", introHero,
            listOf("$name,", "ez volt", "a te", if (period.length > 4) "féléved." else "éved."),
            "Jegyek, órák, hiányzások. Minden, amit a napló tud rólad — csak viccesebben.", listOfNotNull(r.coverageNote))

        val hours = r.minutesInClass / 60
        out += WrappedSlide(WrappedSlideKind.Lessons, "Ennyi órát ültél végig", r.lessonsAttended.grouped,
            listOf("tanóra.", "${hours.grouped} óra a padban."),
            if (hours > 300) "Ez kb. ${max(1, hours / 2)} Netflix-sorozatnyi idő. Csak kevesebb cliffhangerrel."
            else "Ennyi idő alatt egy tanár kétszer is elmondja, hogy „ezt írjátok le”.",
            listOf("${(r.minutesInClass / 1440.0).hu(1)} teljes nap, egyhuzamban"))

        val common = r.mostCommonGrade ?: 0
        val commonCount = r.distribution[common] ?: 0
        val gradeJoke = when (common) {
            5 -> "Az ötös nálad nem esemény, hanem szokás."
            4 -> "A négyes a te comfort zone-od. Kényelmes, meleg, kicsit unalmas."
            3 -> "A hármas: se nem hős, se nem bűnös. Svájc a jegyek között."
            2 -> "Kettes. A „még épp átmentem” művészete."
            else -> "Lesz ez még jobb is. Tényleg."
        }
        out += WrappedSlide(WrappedSlideKind.Grades, "Jegyek összesen", r.gradeCount.grouped, listOf("jegy került", "a naplóba.", "A kedvenced:"),
            gradeJoke, listOf("$common-es: $commonCount×", "átlag: ${r.overallAverage?.hu() ?: "–"}"))

        r.mainCharacter?.let { m ->
            out += WrappedSlide(WrappedSlideKind.MainCharacter, "Főszereplő tantárgy", m.average.hu(), listOf(m.subject.name, "volt a te", "sorozatod."),
                "${m.gradeCount} jegy, ${m.average.hu()} átlag. Ebben a tárgyban te vagy a main character, a többiek csak statiszták.", emptyList())
        }

        val c = r.comeback
        out += if (c != null) WrappedSlide(WrappedSlideKind.Comeback, "Comeback of the year", "+${(c.to - c.from).hu()}",
            listOf(c.subject.name, "${c.from.hu()} → ${c.to.hu()}"),
            "Az első felében még azt hitted, ez nem a te tárgyad. A második felében bebizonyítottad, hogy de.", emptyList())
        else WrappedSlide(WrappedSlideKind.Comeback, "Comeback of the year", "0", listOf("Nem volt comeback.", "Nem is kellett."),
            "Ahhoz, hogy visszagyere, előbb el kéne menni. Te végig itt voltál.", emptyList())

        r.bossFight?.let { b ->
            val roast = when {
                b.average < 2.5 -> "Ez nem tantárgy volt, hanem endgame boss. Még élsz, és ez a lényeg."
                b.average < 3.3 -> "${b.subject.name}: a tárgy, ami minden héten megkérdezte, biztos ezt akarod-e. Te maradtál. Respect."
                b.average < 4.0 -> "A legnehezebb tárgyad átlaga ${b.average.hu()}. Ha ez a mélypont, a többi elég magasan van."
                else -> "A „legrosszabb” tárgyad ${b.average.hu()}. Ezt mások csillagos ötösnek hívnák."
            }
            out += WrappedSlide(WrappedSlideKind.BossFight, "Boss fight", b.average.hu(), listOf(b.subject.name), roast, listOf("${b.gradeCount} jegy"))
        }

        out += WrappedSlide(WrappedSlideKind.Streak, "Leghosszabb ötös-sorozat", "${r.longestFiveStreak}",
            if (r.longestFiveStreak >= 2) listOf("ötös egymás után.", "Megszakítás nélkül.") else listOf("Az ötösök", "egyedül járnak."),
            when {
                r.longestFiveStreak >= 5 -> "Ilyenkor a tanári is suttog rólad."
                r.longestFiveStreak >= 2 -> "Rövid, de intenzív. Mint egy jó szünet."
                else -> "Jövőre kettő egymás után. Megbeszéltük."
            }, streakFootnotes(r))

        r.hellWeekStart?.let { hw ->
            val n = r.hellWeekTests.size
            out += WrappedSlide(WrappedSlideKind.HellWeek, "A pokoli hét", "$n",
                listOf("számonkérés", "egyetlen héten.", KretaDate.dayLabel(hw, false) + " hete"),
                if (n >= 4) "Kávé, jegyzetek, pánik, ismétlés. Túlélted. Ezt már senki nem veheti el."
                else "Volt húzósabb heted is az életben, de a naplóban ez volt a csúcs.",
                r.hellWeekTests.map { "${KretaDate.weekdayShort[KretaDate.weekdayIndex(it.date)]} · ${it.subject.name}" })
        }

        r.topTeacher?.let { t ->
            out += WrappedSlide(WrappedSlideKind.Teacher, "Aki a legtöbbször osztályzott", "${r.topTeacherCount}", listOf(t),
                "${r.topTeacherCount} jegy tőle, átlagban ${r.topTeacherAverage?.hu() ?: "–"}. Ő ismeri a kézírásodat a legjobban.", emptyList())
        }

        val earliest = r.earliestStart?.let(KretaDate::time) ?: "–"
        out += WrappedSlide(WrappedSlideKind.EarlyBird, "Korán kelő", r.earlyLessons.grouped, listOf("óra kezdődött", "8:00 előtt."),
            when {
                r.earlyLessons > 20 -> "A legkorábbi $earliest-kor. Ilyenkor a nap még be se jelentkezett, te már igen."
                r.earlyLessons > 0 -> "Néhányszor a nap előtt értél be. Ezt is tudjuk rólad."
                else -> "Egyetlen nulladik óra sem. Ezt nevezik jó órarendnek."
            }, if (r.earlyLessons > 0) listOf("legkorábban: $earliest") else emptyList())

        out += WrappedSlide(WrappedSlideKind.Absences, "Hiányzások", r.absenceLessons.grouped, listOf("óráról hiányoztál,", "${r.absenceDays} napon."),
            when {
                r.absenceLessons == 0 -> "Nulla. Ennyi erővel bérelhetnél egy padot a suliban."
                r.absenceLessons < 20 -> "Pár nap, amikor az ágy erősebb volt. Megesik a legjobbakkal is."
                else -> "Volt egy időszak, amikor a teád és a takaród volt a legjobb barátod. Jobbulást utólag is."
            }, listOf(if (r.lateCount > 0) "késés: ${r.lateCount}×, összesen ${r.lateMinutes} perc" else "egyetlen késés sem"))

        out += WrappedSlide(WrappedSlideKind.Personality, "A suli-személyiséged", r.archetype.title, listOf(r.archetype.title),
            r.archetype.blurb, listOf(r.archetypeReason))

        out += WrappedSlide(WrappedSlideKind.Summary, "$name · $period", r.overallAverage?.hu() ?: "–", listOf("Összegzés"),
            "Mentsd el, oszd meg, vagy tagadd le. A tiéd.",
            listOf("${r.lessonsAttended.grouped} óra", "${r.gradeCount} jegy", "főszereplő: ${r.mainCharacter?.subject?.name ?: "–"}", "személyiség: ${r.archetype.title}"))
        return out
    }

    private fun streakFootnotes(r: WrappedReport): List<String> {
        val out = mutableListOf<String>()
        if (r.streakStart != null && r.streakEnd != null && r.longestFiveStreak >= 2) {
            out += "${KretaDate.dayLabel(r.streakStart, false)} – ${KretaDate.dayLabel(r.streakEnd, false)}"
        }
        val subjects = r.streakSubjects.toSet().sorted()
        if (subjects.isNotEmpty()) out += subjects.take(4).joinToString(" · ") + if (subjects.size > 4) " · +${subjects.size - 4}" else ""
        return out
    }
}
