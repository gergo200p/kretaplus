import Foundation

public enum LessonPhase: Equatable, Sendable {
    case inLesson(Lesson, remaining: TimeInterval)
    case breakBefore(Lesson, startsIn: TimeInterval)
    case beforeSchool(Lesson, startsIn: TimeInterval)
    case dayOver(next: Lesson?)
    case noLessons(next: Lesson?)
}

public enum TodayLogic {
    public static func lessons(on day: Date, in lessons: [Lesson]) -> [Lesson] {
        lessons.filter { KretaDate.isSameDay($0.start, day) }.sorted { $0.start < $1.start }
    }

    /// Lessons of the next school day after `day` (skipping empty days), within 14 days.
    public static func nextSchoolDay(after day: Date, in lessons: [Lesson]) -> (Date, [Lesson])? {
        for i in 1...14 {
            let d = KretaDate.addDays(i, to: KretaDate.startOfDay(day))
            let l = self.lessons(on: d, in: lessons).filter { !$0.isCancelled }
            if !l.isEmpty { return (d, self.lessons(on: d, in: lessons)) }
        }
        return nil
    }

    public static func phase(now: Date, lessons all: [Lesson]) -> LessonPhase {
        let today = lessons(on: now, in: all).filter { !$0.isCancelled }
        let upcomingOverall = all.filter { !$0.isCancelled && $0.start > now }.min { $0.start < $1.start }
        guard !today.isEmpty else { return .noLessons(next: upcomingOverall) }
        if let current = today.first(where: { $0.start <= now && now < $0.end }) {
            return .inLesson(current, remaining: current.end.timeIntervalSince(now))
        }
        if let next = today.first(where: { $0.start > now }) {
            if next.id == today.first?.id { return .beforeSchool(next, startsIn: next.start.timeIntervalSince(now)) }
            return .breakBefore(next, startsIn: next.start.timeIntervalSince(now))
        }
        return .dayOver(next: upcomingOverall)
    }

    public static func nextLesson(after now: Date, in all: [Lesson]) -> Lesson? {
        all.filter { !$0.isCancelled && $0.start > now }.min { $0.start < $1.start }
    }

    public static func currentLesson(at now: Date, in all: [Lesson]) -> Lesson? {
        all.first { !$0.isCancelled && $0.start <= now && now < $0.end }
    }

    public static func nextTest(after now: Date, in tests: [AnnouncedTest]) -> AnnouncedTest? {
        tests.filter { $0.date >= KretaDate.startOfDay(now) }.min { $0.date < $1.date }
    }

    public static func newGrades(since date: Date?, in grades: [Grade]) -> [Grade] {
        guard let date else { return [] }
        return grades.filter { $0.recordedAt > date }.sorted { $0.recordedAt > $1.recordedAt }
    }

    public static func homeworkDue(on day: Date, in hw: [Homework]) -> [Homework] {
        hw.filter { KretaDate.isSameDay($0.dueAt, day) }
    }

    /// "mm:ss" or "h:mm:ss" countdown string.
    public static func countdown(_ interval: TimeInterval) -> String {
        let s = max(0, Int(interval.rounded(.up)))
        let h = s / 3600, m = (s % 3600) / 60, sec = s % 60
        return h > 0 ? String(format: "%d:%02d:%02d", h, m, sec) : String(format: "%d:%02d", m, sec)
    }
}

/// Countdowns to the next break and to the end of the school year, from the school calendar.
public enum BreakCountdown {
    public struct Target: Sendable, Hashable { public var label: String; public var date: Date; public var days: Int }

    public static func nextBreak(now: Date, calendar: [SchoolCalendarDay]) -> Target? {
        let today = KretaDate.startOfDay(now)
        let breaks = calendar.filter { $0.kind == .schoolBreak && $0.date >= today }.sorted { $0.date < $1.date }
        guard let first = breaks.first else { return nil }
        return Target(label: first.label, date: first.date, days: KretaDate.daysBetween(today, first.date))
    }

    public static func endOfYear(now: Date, calendar: [SchoolCalendarDay]) -> Target? {
        let today = KretaDate.startOfDay(now)
        if let last = calendar.filter({ $0.kind == .lastDay && $0.date >= today }).min(by: { $0.date < $1.date }) {
            return Target(label: "Utolsó tanítási nap", date: last.date, days: KretaDate.daysBetween(today, last.date))
        }
        // Fallback: Hungarian school years end mid-June.
        let c = KretaDate.components(now)
        let year = (c.month ?? 1) >= 7 ? (c.year ?? 2026) + 1 : (c.year ?? 2026)
        let d = KretaDate.make(year, 6, 19)
        return Target(label: "Utolsó tanítási nap", date: d, days: KretaDate.daysBetween(today, d))
    }

    /// Hungarian school year that contains `date`: Sep 1 – Aug 31.
    public static func schoolYear(containing date: Date) -> ClosedRange<Date> {
        let c = KretaDate.components(date)
        let y = (c.month ?? 1) >= 9 ? (c.year ?? 2026) : (c.year ?? 2026) - 1
        return KretaDate.make(y, 9, 1)...KretaDate.make(y + 1, 8, 31, 23, 59)
    }
}
