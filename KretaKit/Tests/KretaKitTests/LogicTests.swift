import XCTest
@testable import KretaKit

final class LogicTests: XCTestCase {
    let subj = Subject(id: "m", name: "Matematika", category: "matematika")

    func grade(_ v: Int, _ w: Int = 100, day: Int = 1, type: GradeType = .midYear) -> Grade {
        Grade(id: UUID().uuidString, date: KretaDate.make(2026, 10, day), recordedAt: KretaDate.make(2026, 10, day), subject: subj,
              topic: nil, mode: nil, type: type, value: v, textValue: "\(v)", weightPercent: w, teacher: "T")
    }

    func testWeightedAverage() {
        XCTAssertEqual(Averages.weighted([grade(5), grade(3, 200)])!, (5 + 6.0) / 3, accuracy: 0.0001)
        XCTAssertNil(Averages.weighted([grade(5, 100, type: .halfYear)]))
        XCTAssertEqual(Averages.whatIf([grade(4), grade(4)], adding: 1)!, 3.0, accuracy: 0.0001)
        XCTAssertEqual(Averages.rounded(3.5), 4)
        XCTAssertEqual(Averages.rounded(3.49), 3)
        let t = Averages.trend([grade(5, day: 1), grade(3, day: 2), grade(4, day: 2)])
        XCTAssertEqual(t.count, 2)
        XCTAssertEqual(t.last!.value, 4.0, accuracy: 0.0001)
    }

    func testTodayPhases() {
        let demoNow = KretaDate.make(2026, 12, 9, 9, 10) // Wednesday, 2nd lesson (8:55–9:40)
        let s = DemoData.snapshot(now: demoNow)
        switch TodayLogic.phase(now: demoNow, lessons: s.lessons) {
        case .inLesson(let l, let remaining):
            XCTAssertEqual(l.number, 2)
            XCTAssertEqual(remaining, 30 * 60, accuracy: 1)
        default: XCTFail("expected in lesson")
        }
        let breakTime = KretaDate.make(2026, 12, 9, 9, 45)
        if case .breakBefore(let l, _) = TodayLogic.phase(now: breakTime, lessons: s.lessons) { XCTAssertEqual(l.number, 3) } else { XCTFail() }
        let saturday = KretaDate.make(2026, 12, 12, 10, 0)
        if case .noLessons(let next) = TodayLogic.phase(now: saturday, lessons: s.lessons) { XCTAssertNotNil(next) } else { XCTFail() }
        XCTAssertEqual(TodayLogic.countdown(30 * 60), "30:00")
        XCTAssertEqual(TodayLogic.countdown(3725), "1:02:05")
    }

    func testRevisionPlanSpreadsBeforeTest() {
        let now = KretaDate.make(2026, 12, 1, 15, 0)
        let test = AnnouncedTest(id: "t", date: KretaDate.make(2026, 12, 8), announcedAt: now, subject: subj, topic: "Függvények",
                                 mode: "Témazáró dolgozat", teacher: "T", lessonNumber: 2)
        let plan = RevisionPlanner.plan(for: test, now: now)
        XCTAssertEqual(plan.count, 6)
        XCTAssertTrue(plan.allSatisfy { $0.day < test.date && $0.day >= KretaDate.startOfDay(now) })
        XCTAssertTrue(plan.first!.minutes <= plan.last!.minutes, "heavier towards the test")
        XCTAssertTrue(RevisionPlanner.plan(for: test, now: KretaDate.make(2026, 12, 8, 7, 0)).isEmpty)
    }

    func testRevisionPlanStaysTheSameFromDayToDay() {
        let subj = Subject(id: "m", name: "Matematika", category: "matematika")
        let announced = KretaDate.make(2026, 12, 5, 9, 0)
        let test = AnnouncedTest(id: "t", date: KretaDate.make(2026, 12, 9), announcedAt: announced, subject: subj, topic: "Törtek",
                                 mode: "Témazáró dolgozat", teacher: "T", lessonNumber: 2)
        let first = RevisionPlanner.plan(for: test, now: announced)
        let later = RevisionPlanner.plan(for: test, now: KretaDate.make(2026, 12, 7, 15, 0))
        XCTAssertEqual(first.count, 4, "four days between announcement and test")
        XCTAssertEqual(first, later, "two days later the plan is unchanged")
        XCTAssertTrue(first[0].task.hasPrefix("Füzet átfutása"), "day 1 is the notebook pass")
        XCTAssertTrue(first.last!.task.hasPrefix("Gyors ismétlés"), "the day before is the quick review")
    }

    func testStudyAgendaShowsTodayMissedAndTomorrow() {
        let subj = Subject(id: "m", name: "Matematika", category: "matematika")
        let hist = Subject(id: "h", name: "Történelem", category: "tortenelem")
        let now = KretaDate.make(2026, 12, 7, 15, 0)
        let math = AnnouncedTest(id: "math", date: KretaDate.make(2026, 12, 9), announcedAt: KretaDate.make(2026, 12, 5, 9, 0), subject: subj,
                                 topic: "Törtek", mode: "Témazáró dolgozat", teacher: "T", lessonNumber: 2)
        let quiz = AnnouncedTest(id: "quiz", date: KretaDate.make(2026, 12, 11), announcedAt: KretaDate.make(2026, 12, 6, 9, 0), subject: hist,
                                 topic: "", mode: "Röpdolgozat", teacher: "T", lessonNumber: 1)
        let plan = RevisionPlanner.plan(for: math, now: now)
        let dec5 = plan.first { KretaDate.isSameDay($0.day, KretaDate.make(2026, 12, 5)) }!
        let dec6 = plan.first { KretaDate.isSameDay($0.day, KretaDate.make(2026, 12, 6)) }!

        let agenda = StudyAgenda.make(tests: [quiz, math], now: now, done: [dec5.id])
        XCTAssertEqual(agenda.today.first?.test.id, "math", "the nearest test comes first")
        XCTAssertEqual(agenda.today.filter { $0.isOverdue && $0.test.id == "math" }.map(\.session.id), [dec6.id], "only the missed, unticked day carries over")
        XCTAssertTrue(agenda.today.contains { !$0.isOverdue && $0.test.id == "math" && KretaDate.isSameDay($0.session.day, now) })
        XCTAssertTrue(agenda.tomorrow.contains { $0.test.id == "math" }, "tomorrow's step is previewed")
        XCTAssertFalse(agenda.today.contains { KretaDate.isSameDay($0.session.day, math.date) }, "never on the test day")

        let nothingTicked = StudyAgenda.make(tests: [math], now: now, done: [])
        XCTAssertEqual(nothingTicked.today.filter(\.isOverdue).map(\.session.id), [dec6.id], "only the latest missed step carries over")

        let raw = StudyAgenda.toggled("a", in: StudyAgenda.toggled("b", in: ""))
        XCTAssertEqual(StudyAgenda.doneSet(raw), ["a", "b"])
        XCTAssertEqual(StudyAgenda.doneSet(StudyAgenda.toggled("a", in: raw)), ["b"])
    }

    func testBreakCountdown() {
        let s = DemoData.snapshot(now: KretaDate.make(2026, 12, 9, 10, 0))
        let b = BreakCountdown.nextBreak(now: KretaDate.make(2026, 12, 9, 10, 0), calendar: s.calendar)
        XCTAssertEqual(b?.label, "Téli szünet")
        XCTAssertEqual(b?.days, 13)
        XCTAssertNotNil(BreakCountdown.endOfYear(now: KretaDate.make(2026, 12, 9), calendar: s.calendar))
    }

    func testWidgetSnapshot() {
        let now = KretaDate.make(2026, 12, 9, 10, 0)
        let s = DemoData.snapshot(now: now)
        let w = WidgetSnapshot.make(from: s, doneHomework: [], lastSync: now, now: now)
        XCTAssertFalse(w.lessons.isEmpty)
        XCTAssertEqual(w.studentFirstName, "Lili")
        XCTAssertNotNil(w.average)
    }
}

final class DemoAndWrappedTests: XCTestCase {
    let now = KretaDate.make(2026, 12, 9, 10, 12)

    func testDemoIsRichAndDeterministic() {
        let a = DemoData.snapshot(now: now), b = DemoData.snapshot(now: now)
        XCTAssertEqual(a, b)
        XCTAssertGreaterThan(a.lessons.count, 1500)
        XCTAssertGreaterThan(a.grades.count, 150)
        XCTAssertGreaterThan(a.tests.count, 30)
        XCTAssertFalse(a.homework.isEmpty)
        XCTAssertFalse(a.absences.isEmpty)
        XCTAssertTrue(a.lessons.contains { $0.isCancelled })
        XCTAssertTrue(a.lessons.contains { $0.isSubstituted })
        XCTAssertTrue(a.grades.allSatisfy { ($0.value ?? 3) >= 1 && ($0.value ?? 3) <= 5 })
        XCTAssertNotNil(TodayLogic.nextTest(after: now, in: a.tests))
        XCTAssertEqual(TodayLogic.newGrades(since: now.addingTimeInterval(-86400), in: a.grades).count, 3)
    }

    func testYearWrapped() {
        let s = DemoData.snapshot(now: now)
        guard case .available(let ed) = WrappedEngine.yearEdition(now: now) else { return XCTFail() }
        XCTAssertEqual(ed, .year(2026))
        let r = WrappedEngine.build(s, edition: ed, now: now)
        XCTAssertGreaterThan(r.lessonsAttended, 700)
        XCTAssertGreaterThan(r.gradeCount, 80)
        XCTAssertNotNil(r.mostCommonGrade)
        XCTAssertNotNil(r.mainCharacter)
        XCTAssertNotNil(r.bossFight)
        XCTAssertNotEqual(r.mainCharacter?.subject, r.bossFight?.subject)
        XCTAssertGreaterThanOrEqual(r.longestFiveStreak, 3)
        XCTAssertGreaterThanOrEqual(r.hellWeekTests.count, 4)
        XCTAssertEqual(r.heatmap.count, 35)
        XCTAssertNotNil(r.topTeacher)
        XCTAssertGreaterThan(r.earlyLessons, 20)
        XCTAssertGreaterThan(r.absenceLessons, 0)
        let slides = WrappedCopy.slides(for: r)
        XCTAssertTrue((12...15).contains(slides.count), "\(slides.count) slides")
        XCTAssertEqual(slides.first?.kind, .intro)
        XCTAssertEqual(slides.last?.kind, .summary)
        XCTAssertTrue(slides.allSatisfy { !$0.hero.isEmpty && !$0.punchline.isEmpty })
        for s in slides { XCTAssertFalse(s.punchline.contains("Welcome")) }
    }

    func testSemesterWrapped() {
        let s = DemoData.snapshot(now: now)
        guard case .available(let ed) = WrappedEngine.semesterEdition(now: now, calendar: s.calendar) else { return XCTFail() }
        XCTAssertEqual(ed, .semester(startYear: 2025, half: 2))
        let r = WrappedEngine.build(s, edition: ed, now: now)
        XCTAssertGreaterThan(r.gradeCount, 40)
        XCTAssertTrue((12...15).contains(WrappedCopy.slides(for: r).count))
    }

    func testArchetypeRules() {
        let subj = Subject(id: "x", name: "Fizika", category: "fizika")
        func snap(_ values: [Int]) -> Snapshot {
            let grades = values.enumerated().map { i, v in
                Grade(id: "g\(i)", date: KretaDate.addDays(i * 3, to: KretaDate.make(2026, 2, 1)), recordedAt: KretaDate.make(2026, 3, 1), subject: subj,
                      topic: nil, mode: nil, type: .midYear, value: v, textValue: "\(v)", weightPercent: 100, teacher: "T")
            }
            return Snapshot(student: Student(name: "Teszt Elek", schoolName: "", instituteCode: "", className: nil), grades: grades, fetchedAt: now)
        }
        XCTAssertEqual(WrappedEngine.build(snap([5, 5, 5, 5, 4, 5, 5, 5]), edition: .year(2026), now: now).archetype, .stabilOtos)
        XCTAssertEqual(WrappedEngine.build(snap([1, 2, 2, 1, 4, 5, 5, 5]), edition: .year(2026), now: now).archetype, .comebackKid)
        XCTAssertEqual(WrappedEngine.build(snap([1, 5, 1, 5, 2, 5, 1, 5, 5, 1]), edition: .year(2026), now: now).archetype, .kaoszmagus)
        XCTAssertEqual(WrappedEngine.build(snap([3, 3, 3, 3, 3, 3]), edition: .year(2026), now: now).archetype, .tulelo)
    }
}
