package hu.kretaplus.kit

import java.time.Instant
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * A complete fake student: two school years (the previous one and the current one up to three weeks
 * ahead), generated deterministically relative to `now`. All names, schools and texts are invented.
 */
object DemoData {
    const val INSTITUTE_CODE = "demo-gesztenyes"
    const val ACCOUNT_ID = "demo"

    private class Plan(
        val name: String, val category: String, val teacher: String, val room: String, val weekly: Int,
        /** skill at start of previous year → end of current */
        val skillStart: Double, val skillEnd: Double, val noise: Double,
        val topics: List<String>, val homework: List<String>,
    )

    private val plans = listOf(
        Plan("Matematika", "matematika", "Kovács Bence", "204", 4, 2.7, 4.5, 0.7,
            listOf("Másodfokú egyenletek", "Függvények", "Trigonometria", "Valószínűség", "Vektorok", "Logaritmus", "Sorozatok", "Koordinátageometria"),
            listOf("Tankönyv 112/4–9.", "Gyakorló feladatlap a másodfokú egyenletekből.", "Füzetben: 3 szöveges feladat, levezetéssel.", "Oldd meg a 2. feladatsort, a megoldást ne puskázd ki a hátuljából.")),
        Plan("Magyar nyelv és irodalom", "magyar_nyelv_es_irodalom", "Szabó Réka", "112", 4, 4.4, 4.6, 0.5,
            listOf("Petőfi Sándor lírája", "Az Ember tragédiája", "Romantika", "Érvelés", "Arany János balladái", "Mikszáth novellák", "Szövegértés"),
            listOf("Olvasd el: Arany János — Ágnes asszony.", "Fogalmazás: 1 oldal, 'Mit jelent ma hősnek lenni?'", "Verselemzés vázlat: Szeptember végén.", "Memoriter: Nemzeti dal első 3 versszak.")),
        Plan("Történelem", "tortenelem", "Tóth Gábor", "115", 3, 3.9, 4.1, 0.6,
            listOf("Reformkor", "1848–49", "Kiegyezés", "Ipari forradalom", "Első világháború", "Trianon"),
            listOf("Vázlat: a kiegyezés okai, 5 pontban.", "Térképes feladat a munkafüzetben, 34. oldal.", "Évszámok: 1848–1867, kártyákon.")),
        Plan("Angol nyelv", "angol_nyelv", "Nagy Emma", "301", 4, 4.7, 4.95, 0.25,
            listOf("Present Perfect", "Phrasal verbs", "Essay writing", "Reported speech", "Conditionals", "Listening practice"),
            listOf("Workbook p. 46, ex. 1–4.", "Write a 150-word essay: 'My perfect weekend'.", "Learn the unit 5 vocabulary list.")),
        Plan("Német nyelv", "nemet_nyelv", "Horváth Klára", "302", 3, 3.4, 3.8, 0.7,
            listOf("Perfekt", "Akkusativ", "Wechselpräpositionen", "Meine Familie", "Reisen"),
            listOf("Arbeitsbuch S. 23, Übung 2–5.", "Szavak: Lektion 4, első oszlop.", "Írj 8 mondatot Perfektben a hétvégédről.")),
        Plan("Fizika", "fizika", "Varga Dénes", "Fizika labor", 2, 3.0, 2.9, 0.8,
            listOf("Newton törvényei", "Munka és energia", "Hőtan", "Elektrosztatika", "Egyenes vonalú mozgás"),
            listOf("Feladatgyűjtemény 2.14–2.18.", "Mérési jegyzőkönyv befejezése.", "Képletek kigyűjtése a füzet hátuljába.")),
        Plan("Kémia", "kemia", "Molnár Anna", "Kémia előadó", 2, 3.6, 3.9, 0.6,
            listOf("Atomszerkezet", "Periódusos rendszer", "Kémiai kötések", "Sav-bázis reakciók", "Redoxi folyamatok"),
            listOf("Munkafüzet 18. oldal.", "Rendezd az egyenleteket a feladatlapon.", "Tanuld meg az első 20 elem vegyjelét.")),
        Plan("Biológia", "biologia", "Kiss Márton", "Bio terem", 2, 4.2, 4.4, 0.5,
            listOf("A sejt", "Genetika alapjai", "Evolúció", "Ökológia", "Az emberi test"),
            listOf("Ábra a füzetbe: az állati sejt részei.", "Olvasd el a 9. leckét.", "Kiselőadás vázlat: egy védett magyar faj.")),
        Plan("Földrajz", "foldrajz", "Farkas Zsuzsa", "118", 1, 4.4, 4.5, 0.5,
            listOf("Lemeztektonika", "Éghajlati övek", "Magyarország vízrajza", "Népesség"),
            listOf("Vaktérkép: Magyarország folyói.", "Atlasz-feladat: 5 kérdés a lapon.")),
        Plan("Informatika", "informatika", "Balogh Ádám", "Gépterem", 2, 4.5, 4.8, 0.4,
            listOf("Python alapok", "Ciklusok", "Táblázatkezelés", "Hálózatok", "Algoritmusok"),
            listOf("Írj programot, ami kiírja az első 20 Fibonacci-számot.", "Táblázat: osztálypénz kimutatás, képletekkel.")),
        Plan("Testnevelés", "testneveles", "Papp Gergely", "Tornaterem", 5, 4.5, 4.6, 0.5,
            listOf("Kosárlabda", "Atlétika", "Torna", "Röplabda", "Cooper-teszt"), emptyList()),
        Plan("Ének-zene", "enek_zene", "Lakatos Ilona", "Énekterem", 1, 4.8, 4.8, 0.3,
            listOf("Kodály", "Bécsi klasszika", "Népdalok"), listOf("Tanuld meg a népdal első két versszakát.")),
        Plan("Osztályfőnöki", "osztalyfonoki", "Szabó Réka", "112", 1, 0.0, 0.0, 0.0,
            listOf("Osztálykirándulás szervezése", "Pályaorientáció", "Osztályügyek"), emptyList()),
    )

    /** Bell schedule: period → (hour, minute) start; 45-minute lessons. */
    private val bells = mapOf(0 to (7 to 10), 1 to (8 to 0), 2 to (8 to 55), 3 to (9 to 50), 4 to (10 to 50), 5 to (11 to 45), 6 to (12 to 40), 7 to (13 to 35))

    /** Weekly timetable: day index (0 = Monday) → period → subject index into `plans`. */
    private val week = listOf(
        mapOf(1 to 0, 2 to 1, 3 to 3, 4 to 5, 5 to 10, 6 to 7),
        mapOf(0 to 10, 1 to 2, 2 to 0, 3 to 4, 4 to 1, 5 to 9, 6 to 9),
        mapOf(1 to 3, 2 to 1, 3 to 6, 4 to 0, 5 to 2, 6 to 12, 7 to 11),
        mapOf(0 to 10, 1 to 4, 2 to 3, 3 to 5, 4 to 7, 5 to 1, 6 to 8),
        mapOf(1 to 0, 2 to 4, 3 to 2, 4 to 3, 5 to 6, 6 to 10),
    )

    private class YearShape(val start: Instant, val end: Instant, val semesterEnd: Instant, val breaks: List<Triple<String, Instant, Instant>>)

    private fun shape(y: Int): YearShape {
        var first = KretaDate.make(y, 9, 1)
        while (KretaDate.weekdayIndex(first) > 4) first = KretaDate.addDays(1, first)
        return YearShape(first, KretaDate.make(y + 1, 6, 19), KretaDate.make(y + 1, 1, 23), listOf(
            Triple("Őszi szünet", KretaDate.make(y, 10, 23), KretaDate.make(y, 11, 2)),
            Triple("Téli szünet", KretaDate.make(y, 12, 22), KretaDate.make(y + 1, 1, 2)),
            Triple("Tavaszi szünet", KretaDate.make(y + 1, 4, 2), KretaDate.make(y + 1, 4, 10)),
        ))
    }

    private fun isBreak(d: Instant, s: YearShape) = s.breaks.any { d >= KretaDate.startOfDay(it.second) && d <= KretaDate.startOfDay(it.third) }

    fun snapshot(now: Instant = Instant.now()): Snapshot {
        val rng = SeededRandom(20261209)
        val currentYearStart = KretaDate.year(BreakCountdown.schoolYear(now).first)
        val shapes = listOf(shape(currentYearStart - 1), shape(currentYearStart))
        val horizon = KretaDate.addDays(21, KretaDate.startOfDay(now))
        val overallStart = shapes[0].start
        val totalSpan = max(1.0, secondsBetween(overallStart, shapes[1].end))
        val subjects = plans.map { Subject("demo-${it.category}", it.name, it.category) }

        val lessons = mutableListOf<Lesson>()
        val calendar = mutableListOf<SchoolCalendarDay>()

        shapes.forEachIndexed { yi, s ->
            calendar += SchoolCalendarDay("cal-first-$yi", s.start, CalendarDayKind.FirstDay, "Első tanítási nap")
            calendar += SchoolCalendarDay("cal-last-$yi", s.end, CalendarDayKind.LastDay, "Utolsó tanítási nap")
            calendar += SchoolCalendarDay("cal-sem-$yi", s.semesterEnd, CalendarDayKind.SemesterEnd, "Első félév vége")
            for (b in s.breaks) {
                var d = KretaDate.startOfDay(b.second); var i = 0
                while (d <= b.third) {
                    calendar += SchoolCalendarDay("cal-$yi-${b.first}-$i", d, CalendarDayKind.SchoolBreak, b.first)
                    d = KretaDate.addDays(1, d); i++
                }
            }
            var d = s.start
            while (d <= minOf(s.end, horizon)) {
                val wd = KretaDate.weekdayIndex(d)
                if (wd < 5 && !isBreak(d, s)) {
                    for ((period, si) in week[wd].toSortedMap()) {
                        val p = plans[si]
                        val (h, m) = bells.getValue(period)
                        val start = KretaDate.at(d, h, m)
                        val end = start.plusMinutes(45)
                        val roll = rng.nextDouble()
                        var state = LessonState.Normal
                        var sub: String? = null
                        if (roll < 0.018) state = LessonState.Cancelled
                        else if (roll < 0.055) sub = rng.pick(plans.map { it.teacher }.filter { it != p.teacher })
                        val topic = p.topics[(lessons.size / 7) % p.topics.size]
                        lessons += Lesson("L-${KretaDate.queryString(d)}-$period", d, start, end, subjects[si], p.name, period, p.teacher,
                            sub, p.room, topic, state, presence = if (start < now) "Jelenlet" else null)
                    }
                }
                d = KretaDate.addDays(1, d)
            }
        }

        // Make the demo "today" lively: if today is a school day, one substitution + one cancellation.
        val todayIdx = lessons.indices.filter { KretaDate.isSameDay(lessons[it].start, now) }
        if (todayIdx.size >= 5) {
            lessons[todayIdx[3]] = lessons[todayIdx[3]].copy(substituteTeacher = "Fekete Orsolya", state = LessonState.Normal)
            lessons[todayIdx.last()] = lessons[todayIdx.last()].copy(state = LessonState.Cancelled, substituteTeacher = null)
        }

        // Maths gets a real comeback arc: stuck around 2.7 until a spring pivot, then a quick climb to ~4.6.
        val nowYear = KretaDate.year(now)
        val pivot = minOf(KretaDate.make(nowYear, 4, 15), now.minusSeconds(100L * 86400))
        fun skill(p: Plan, d: Instant): Double {
            if (p.category == "matematika") {
                val x = secondsBetween(pivot, d) / (21 * 86400)
                return p.skillStart + (p.skillEnd + 0.1 - p.skillStart) / (1 + exp(-x))
            }
            val f = secondsBetween(overallStart, d) / totalSpan
            return p.skillStart + (p.skillEnd - p.skillStart) * clamp(f, 0.0, 1.0)
        }
        fun gradeValue(p: Plan, d: Instant, bonus: Double = 0.0): Int {
            val u1 = rng.double(0.0001, 1.0); val u2 = rng.nextDouble()
            val n = sqrt(-2 * ln(u1)) * cos(2 * PI * u2)
            return min(5, max(1, (skill(p, d) + bonus + n * p.noise).roundToInt()))
        }

        val tests = mutableListOf<AnnouncedTest>()
        val grades = mutableListOf<Grade>()
        val homework = mutableListOf<Homework>()
        val gradeModes = listOf("Szóbeli felelet", "Írásbeli röpdolgozat", "Házi dolgozat", "Órai munka", "Projektmunka", "Írásbeli dolgozat")

        plans.forEachIndexed { si, p ->
            if (p.skillStart <= 0) return@forEachIndexed
            val subjLessons = lessons.filter { it.subject?.id == subjects[si].id && !it.isCancelled }
            if (subjLessons.isEmpty()) return@forEachIndexed
            // Tests: témazáró every ~6 weeks for 2+ hour subjects.
            if (p.weekly >= 2) {
                var i = 9 + rng.int(0, 5); var n = 0
                while (i < subjLessons.size) {
                    val l = subjLessons[i]
                    val big = n % 2 == 0
                    val topic = p.topics[n % p.topics.size]
                    tests += AnnouncedTest("T-$si-$n", KretaDate.startOfDay(l.start), KretaDate.addDays(-8, l.start), subjects[si], topic,
                        if (big) "Témazáró dolgozat" else "Írásbeli dolgozat", p.teacher, l.number)
                    if (l.start < now) {
                        val v = gradeValue(p, l.start, if (big) -0.15 else 0.0)
                        val at = KretaDate.addDays(3, l.start)
                        grades += Grade("G-T-$si-$n", at, at, null, subjects[si], topic, if (big) "Írásbeli témazáró dolgozat" else "Írásbeli dolgozat",
                            GradeType.MidYear, v, "$v", if (big) 200 else 100, p.teacher)
                    }
                    i += p.weekly * 3 + rng.int(0, p.weekly * 2)
                    n++
                }
            }
            // Other grades: roughly one every couple of weeks per weekly hour.
            val every = max(3, subjLessons.size / max(6, p.weekly * 9))
            var j = rng.int(1, every); var k = 0
            while (j < subjLessons.size && subjLessons[j].start < now) {
                val l = subjLessons[j]
                val v = gradeValue(p, l.start)
                grades += Grade("G-$si-$k", l.start, l.end.plusSeconds(3600L * rng.int(1, 30)), null, subjects[si], l.topic, rng.pick(gradeModes),
                    GradeType.MidYear, v, "$v", 100, if (rng.chance(0.08)) "Fekete Orsolya" else p.teacher)
                j += every + rng.intIn(-1, 2)
                k++
            }
            // Homework: ~30% of lessons get homework due at the next lesson of the subject.
            if (p.homework.isNotEmpty()) {
                subjLessons.forEachIndexed { idx, l ->
                    if (idx + 1 < subjLessons.size && rng.chance(0.3)) {
                        val due = subjLessons[idx + 1]
                        if (due.start > KretaDate.addDays(-45, now)) {
                            homework += Homework("H-$si-$idx", subjects[si], p.teacher, rng.pick(p.homework), l.start, KretaDate.startOfDay(due.start))
                        }
                    }
                }
            }
            // Half-year grade (previous year's first semester)
            val sem = shapes[0].semesterEnd
            if (sem < now) {
                Averages.weighted(grades.filter { it.subject.id == subjects[si].id && it.date < sem })?.let { avg ->
                    val v = Averages.rounded(avg)
                    grades += Grade("G-HY-$si", sem, sem, null, subjects[si], null, null, GradeType.HalfYear, v, "$v", 0, p.teacher)
                }
            }
        }

        // Hell week: the 3rd week of November of the current school year if it is past, else March.
        val nov = KretaDate.make(currentYearStart, 11, 17)
        val hellAnchor = if (nov < now) nov else KretaDate.make(currentYearStart, 3, 16)
        listOf(0, 2, 5, 4, 6).forEachIndexed { n, si ->
            val day = KretaDate.addDays(n, KretaDate.startOfWeek(hellAnchor))
            val l = lessons.firstOrNull { KretaDate.isSameDay(it.start, day) && it.subject?.id == subjects[si].id }
                ?: lessons.firstOrNull { KretaDate.isSameDay(it.start, day) } ?: return@forEachIndexed
            val subj = l.subject ?: subjects[si]
            val pi = plans.indexOfFirst { it.name == subj.name }.takeIf { it >= 0 } ?: si
            tests.removeAll { KretaDate.isSameDay(it.date, day) && it.subject.id == subj.id }
            grades.removeAll { it.id.startsWith("G-T-") && it.subject.id == subj.id && KretaDate.isSameDay(it.date, KretaDate.addDays(3, day)) }
            tests += AnnouncedTest("T-HELL-$n", day, KretaDate.addDays(-10, day), subj, plans[pi].topics.last(), "Témazáró dolgozat", plans[pi].teacher, l.number)
            if (day < now) {
                val v = gradeValue(plans[pi], day, -0.4)
                val at = KretaDate.addDays(2, day)
                grades += Grade("G-HELL-$n", at, at, null, subj, plans[pi].topics.last(), "Írásbeli témazáró dolgozat", GradeType.MidYear, v, "$v", 200, plans[pi].teacher)
            }
        }

        // Guarantee a test tomorrow-ish and two fresh grades for Today.
        lessons.firstOrNull { it.start > KretaDate.addDays(1, KretaDate.startOfDay(now)) && it.subject?.category == "fizika" && !it.isCancelled }?.let { next ->
            tests.removeAll { KretaDate.isSameDay(it.date, next.start) && it.subject.category == "fizika" }
            tests += AnnouncedTest("T-NEXT", KretaDate.startOfDay(next.start), KretaDate.addDays(-6, now), next.subject!!, "Munka és energia",
                "Témazáró dolgozat", "Varga Dénes", next.number)
        }
        lessons.firstOrNull { it.start > KretaDate.addDays(4, now) && it.subject?.category == "tortenelem" && !it.isCancelled }?.let { next2 ->
            tests += AnnouncedTest("T-NEXT2", KretaDate.startOfDay(next2.start), KretaDate.addDays(-3, now), next2.subject!!, "Kiegyezés",
                "Írásbeli dolgozat", "Tóth Gábor", next2.number)
        }
        // A proper five-streak: 11 fives in a row in the October before "now".
        run {
            val octYear = if (KretaDate.make(nowYear, 11, 1) < now) nowYear else nowYear - 1
            val from = KretaDate.make(octYear, 10, 1); val to = KretaDate.make(octYear, 11, 1)
            val ordered = grades.indices
                .filter { grades[it].date >= from && grades[it].date < to && grades[it].type == GradeType.MidYear && grades[it].value != null }
                .sortedWith(compareBy<Int> { grades[it].date }.thenBy { grades[it].id })
            for (i in ordered.drop(2).take(11)) grades[i] = grades[i].copy(value = 5, textValue = "5")
        }

        // Only the hand-placed "new" grades may look recent; nothing may be in the future.
        grades.removeAll { it.recordedAt > now.minusSeconds(36 * 3600) || it.date > now }
        listOf(Triple(0, 5, "Írásbeli dolgozat"), Triple(3, 5, "Szóbeli felelet"), Triple(5, 3, "Írásbeli röpdolgozat")).forEachIndexed { n, r ->
            val whenAt = now.minusSeconds((n + 1) * 5400L + 1800)
            grades += Grade("G-NEW-$n", KretaDate.startOfDay(whenAt), whenAt, null, subjects[r.first], plans[r.first].topics.first(), r.third,
                GradeType.MidYear, r.second, "${r.second}", 100, plans[r.first].teacher)
        }

        // Absences: a flu week in February of the previous school year, plus lates and a few single days.
        val absences = mutableListOf<Absence>()
        val fluStart = KretaDate.startOfWeek(KretaDate.make(currentYearStart, 2, 9))
        val fluDays = (0 until 4).map { KretaDate.addDays(it, fluStart) }
        val singleDays = listOf(KretaDate.make(currentYearStart - 1, 11, 6), KretaDate.make(currentYearStart, 5, 4), KretaDate.make(currentYearStart, 10, 13)).filter { it < now }
        for (i in lessons.indices) {
            val l = lessons[i]
            if (l.start >= now || l.isCancelled) continue
            val isFlu = fluDays.any { KretaDate.isSameDay(it, l.start) }
            val isSingle = singleDays.any { KretaDate.isSameDay(it, l.start) }
            if (isFlu || isSingle) {
                absences += Absence("A-$i", l.subject, KretaDate.startOfDay(l.start), l.start, l.end, l.number, AbsenceKind.Absence,
                    if (isFlu) Justification.Justified else if (rng.chance(0.5)) Justification.Justified else Justification.Pending,
                    if (isFlu) "Orvosi igazolás" else "Szülői igazolás", null, l.teacher)
                lessons[i] = l.copy(presence = "Hianyzas")
            } else if (l.number == 0 && rng.chance(0.09)) {
                absences += Absence("A-$i", l.subject, KretaDate.startOfDay(l.start), l.start, l.end, l.number, AbsenceKind.Late,
                    Justification.Unjustified, null, rng.intIn(3, 14), l.teacher)
            }
        }

        val messages = listOf(
            Message("M1", "M1", false, "Szabó Réka", "osztályfőnök", "Osztálykirándulás — befizetés péntekig", now.minusSeconds(3 * 3600),
                "Kedves 10.B!\n\nA tavaszi osztálykirándulás előlegét (15 000 Ft) péntekig kérem befizetni az osztálypénz-felelősnél. A szülői beleegyező nyilatkozatot is ekkor hozzátok.\n\nSzabó Réka", listOf("nyilatkozat.pdf")),
            Message("M2", "M2", false, "Varga Dénes", "fizikatanár", "Témazáró: munka és energia", now.minusSeconds(26 * 3600),
                "A témazáró anyaga: a tankönyv 4. fejezete (munka, teljesítmény, mechanikai energia, energiamegmaradás). Számológépet hozzatok! Képletgyűjteményt nem lehet használni.", emptyList()),
            Message("M3", "M3", true, "Gesztenyés Gimnázium titkárság", null, "Téli szünet időpontja", now.minusSeconds(4 * 86400),
                "A téli szünet előtti utolsó tanítási nap december 19. (péntek). A szünet utáni első tanítási nap január 5. (hétfő).", emptyList()),
            Message("M4", "M4", true, "Nagy Emma", "angoltanár", "Speaking competition", now.minusSeconds(9 * 86400),
                "Lili, szeretnélek benevezni a kerületi angol szóbeli versenyre. Beszéljünk róla a jövő heti órán!", emptyList()),
            Message("M5", "M5", true, "Papp Gergely", "testnevelő", "Cooper-teszt időpont", now.minusSeconds(15 * 86400),
                "A Cooper-teszt jövő csütörtökön lesz a 0. órában. Sportcipő kötelező.", emptyList()),
            Message("M6", "M6", true, "Balogh Ádám", "informatikatanár", "Python projekt leadás", now.minusSeconds(22 * 86400),
                "A projekteket a Classroomba töltsétek fel, határidő vasárnap éjfél.", listOf("projekt_leiras.pdf")),
        )
        val notes = listOf(
            Note("N1", "Dicséret", "Kiemelkedő teljesítmény a kerületi angol versenyen.", KretaDate.addDays(-40, now), "Nagy Emma", "Szaktanári dicséret"),
            Note("N2", "Felszerelés", "Fizika órán nem volt nála a munkafüzet.", KretaDate.addDays(-63, now), "Varga Dénes", "Szaktanári figyelmeztetés"),
        )
        val classAverages = plans.mapIndexedNotNull { si, p ->
            if (p.skillStart <= 0) return@mapIndexedNotNull null
            val mine = Averages.weighted(grades.filter { it.subject.id == subjects[si].id && it.date >= shapes[1].start })
            ClassAverage(subjects[si].key, mine, clamp((mine ?: 3.8) - 0.35 + (si % 3) * 0.12, 2.4, 4.8))
        }

        return Snapshot(
            student = Student("Fazekas Lili", "Gesztenyés Gimnázium", INSTITUTE_CODE, "10.B"),
            grades = grades.sortedByDescending { it.date }, lessons = lessons.sortedBy { it.start },
            tests = tests.sortedBy { it.date }, homework = homework.sortedBy { it.dueAt },
            absences = absences.sortedByDescending { it.date }, notes = notes, messages = messages, calendar = calendar,
            classAverages = classAverages, fetchedAt = now,
        )
    }
}
