package hu.kretaplus.kit

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LogicTests {
    private val subj = Subject("m", "Matematika", "matematika")

    private fun grade(v: Int, w: Int = 100, day: Int = 1, type: GradeType = GradeType.MidYear) =
        Grade(UUID.randomUUID().toString(), KretaDate.make(2026, 10, day), KretaDate.make(2026, 10, day), null, subj,
            null, null, type, v, "$v", w, "T")

    @Test fun weightedAverage() {
        assertEquals((5 + 6.0) / 3, Averages.weighted(listOf(grade(5), grade(3, 200)))!!, 0.0001)
        assertNull(Averages.weighted(listOf(grade(5, 100, type = GradeType.HalfYear))))
        assertEquals(3.0, Averages.whatIf(listOf(grade(4), grade(4)), 1)!!, 0.0001)
        assertEquals(4, Averages.rounded(3.5))
        assertEquals(3, Averages.rounded(3.49))
        val t = Averages.trend(listOf(grade(5, day = 1), grade(3, day = 2), grade(4, day = 2)))
        assertEquals(2, t.size)
        assertEquals(4.0, t.last().value, 0.0001)
    }

    @Test fun todayPhases() {
        val demoNow = KretaDate.make(2026, 12, 9, 9, 10)
        val s = DemoData.snapshot(demoNow)
        val p = TodayLogic.phase(demoNow, s.lessons)
        assertIs<LessonPhase.InLesson>(p)
        assertEquals(2, p.lesson.number)
        assertEquals(30.0 * 60, p.remainingSeconds, 1.0)
        val br = TodayLogic.phase(KretaDate.make(2026, 12, 9, 9, 45), s.lessons)
        assertIs<LessonPhase.BreakBefore>(br)
        assertEquals(3, br.lesson.number)
        val sat = TodayLogic.phase(KretaDate.make(2026, 12, 12, 10, 0), s.lessons)
        assertIs<LessonPhase.NoLessons>(sat)
        assertNotNull(sat.next)
        assertEquals("30:00", TodayLogic.countdown(30.0 * 60))
        assertEquals("1:02:05", TodayLogic.countdown(3725.0))
    }

    @Test fun revisionPlanSpreadsBeforeTest() {
        val now = KretaDate.make(2026, 12, 1, 15, 0)
        val test = AnnouncedTest("t", KretaDate.make(2026, 12, 8), now, subj, "Függvények", "Témazáró dolgozat", "T", 2)
        val plan = RevisionPlanner.plan(test, now)
        assertEquals(6, plan.size)
        assertTrue(plan.all { it.day < test.date && it.day >= KretaDate.startOfDay(now) })
        assertTrue(plan.first().minutes <= plan.last().minutes, "heavier towards the test")
        assertTrue(RevisionPlanner.plan(test, KretaDate.make(2026, 12, 8, 7, 0)).isEmpty())
    }

    @Test fun revisionPlanStaysTheSameFromDayToDay() {
        val announced = KretaDate.make(2026, 12, 5, 9, 0)
        val test = AnnouncedTest("t", KretaDate.make(2026, 12, 9), announced, subj, "Törtek", "Témazáró dolgozat", "T", 2)
        val first = RevisionPlanner.plan(test, announced)
        val later = RevisionPlanner.plan(test, KretaDate.make(2026, 12, 7, 15, 0))
        assertEquals(4, first.size, "four days between announcement and test")
        assertEquals(first, later, "two days later the plan is unchanged")
        assertTrue(first[0].task.startsWith("Füzet átfutása"))
        assertTrue(first.last().task.startsWith("Gyors ismétlés"))
    }

    @Test fun studyAgendaShowsTodayMissedAndTomorrow() {
        val hist = Subject("h", "Történelem", "tortenelem")
        val now = KretaDate.make(2026, 12, 7, 15, 0)
        val math = AnnouncedTest("math", KretaDate.make(2026, 12, 9), KretaDate.make(2026, 12, 5, 9, 0), subj, "Törtek", "Témazáró dolgozat", "T", 2)
        val quiz = AnnouncedTest("quiz", KretaDate.make(2026, 12, 11), KretaDate.make(2026, 12, 6, 9, 0), hist, "", "Röpdolgozat", "T", 1)
        val plan = RevisionPlanner.plan(math, now)
        val dec5 = plan.first { KretaDate.isSameDay(it.day, KretaDate.make(2026, 12, 5)) }
        val dec6 = plan.first { KretaDate.isSameDay(it.day, KretaDate.make(2026, 12, 6)) }

        val agenda = StudyAgenda.make(listOf(quiz, math), now, setOf(dec5.id))
        assertEquals("math", agenda.today.first().test.id, "the nearest test comes first")
        assertEquals(listOf(dec6.id), agenda.today.filter { it.isOverdue && it.test.id == "math" }.map { it.session.id })
        assertTrue(agenda.today.any { !it.isOverdue && it.test.id == "math" && KretaDate.isSameDay(it.session.day, now) })
        assertTrue(agenda.tomorrow.any { it.test.id == "math" }, "tomorrow's step is previewed")
        assertFalse(agenda.today.any { KretaDate.isSameDay(it.session.day, math.date) }, "never on the test day")

        val nothingTicked = StudyAgenda.make(listOf(math), now, emptySet())
        assertEquals(listOf(dec6.id), nothingTicked.today.filter { it.isOverdue }.map { it.session.id })

        val raw = StudyAgenda.toggled("a", StudyAgenda.toggled("b", ""))
        assertEquals(setOf("a", "b"), StudyAgenda.doneSet(raw))
        assertEquals(setOf("b"), StudyAgenda.doneSet(StudyAgenda.toggled("a", raw)))
    }

    @Test fun breakCountdown() {
        val now = KretaDate.make(2026, 12, 9, 10, 0)
        val s = DemoData.snapshot(now)
        val b = BreakCountdown.nextBreak(now, s.calendar)
        assertEquals("Téli szünet", b?.label)
        assertEquals(13, b?.days)
        assertTrue(BreakCountdown.endOfYear(KretaDate.make(2026, 12, 9), s.calendar).days > 100)
    }
}

class DemoAndWrappedTests {
    private val now = KretaDate.make(2026, 12, 9, 10, 12)

    @Test fun demoIsRichAndDeterministic() {
        val a = DemoData.snapshot(now); val b = DemoData.snapshot(now)
        assertEquals(a, b)
        assertTrue(a.lessons.size > 1500, "${a.lessons.size} lessons")
        assertTrue(a.grades.size > 150)
        assertTrue(a.tests.size > 30)
        assertTrue(a.homework.isNotEmpty())
        assertTrue(a.absences.isNotEmpty())
        assertTrue(a.lessons.any { it.isCancelled })
        assertTrue(a.lessons.any { it.isSubstituted })
        assertTrue(a.grades.all { (it.value ?: 3) in 1..5 })
        assertNotNull(TodayLogic.nextTest(now, a.tests))
        assertEquals(3, TodayLogic.newGrades(now.minusSeconds(86400), a.grades).size)
        assertEquals("Lili", a.student.firstName)
    }

    @Test fun yearWrapped() {
        val s = DemoData.snapshot(now)
        val ed = WrappedEngine.yearEdition(now)
        assertEquals(WrappedEdition.Year(2026), ed)
        val r = WrappedEngine.build(s, ed, now)
        assertTrue(r.lessonsAttended > 700)
        assertTrue(r.gradeCount > 80)
        assertNotNull(r.mostCommonGrade)
        assertNotNull(r.mainCharacter)
        assertNotNull(r.bossFight)
        assertNotEquals(r.mainCharacter?.subject, r.bossFight?.subject)
        assertTrue(r.longestFiveStreak >= 3)
        assertTrue(r.hellWeekTests.size >= 4)
        assertEquals(35, r.heatmap.size)
        assertNotNull(r.topTeacher)
        assertTrue(r.earlyLessons > 20)
        assertTrue(r.absenceLessons > 0)
        val slides = WrappedCopy.slides(r)
        assertTrue(slides.size in 12..15, "${slides.size} slides")
        assertEquals(WrappedSlideKind.Intro, slides.first().kind)
        assertEquals(WrappedSlideKind.Summary, slides.last().kind)
        assertTrue(slides.all { it.hero.isNotEmpty() && it.punchline.isNotEmpty() })
        assertNull(WrappedEngine.nextYearUnlock(now))
        assertEquals(WrappedEdition.Year(2025), WrappedEngine.yearEdition(KretaDate.make(2026, 11, 30)))
    }

    @Test fun semesterWrapped() {
        val s = DemoData.snapshot(now)
        val ed = WrappedEngine.semesterEdition(now, s.calendar)
        assertEquals(WrappedEdition.Semester(2025, 2), ed)
        val r = WrappedEngine.build(s, ed, now)
        assertTrue(r.gradeCount > 40)
        assertTrue(WrappedCopy.slides(r).size in 12..15)
    }

    @Test fun archetypeRules() {
        val subj = Subject("x", "Fizika", "fizika")
        fun snap(values: List<Int>): Snapshot {
            val grades = values.mapIndexed { i, v ->
                Grade("g$i", KretaDate.addDays(i * 3, KretaDate.make(2026, 2, 1)), KretaDate.make(2026, 3, 1), null, subj,
                    null, null, GradeType.MidYear, v, "$v", 100, "T")
            }
            return Snapshot(student = Student("Teszt Elek", "", "", null), grades = grades, fetchedAt = now)
        }
        fun arch(v: List<Int>) = WrappedEngine.build(snap(v), WrappedEdition.Year(2026), now).archetype
        assertEquals(Archetype.StabilOtos, arch(listOf(5, 5, 5, 5, 4, 5, 5, 5)))
        assertEquals(Archetype.ComebackKid, arch(listOf(1, 2, 2, 1, 4, 5, 5, 5)))
        assertEquals(Archetype.Kaoszmagus, arch(listOf(1, 5, 1, 5, 2, 5, 1, 5, 5, 1)))
        assertEquals(Archetype.Tulelo, arch(listOf(3, 3, 3, 3, 3, 3)))
    }
}
