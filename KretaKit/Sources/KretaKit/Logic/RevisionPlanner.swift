import Foundation

public struct RevisionSession: Codable, Hashable, Sendable, Identifiable {
    public var id: String { "\(testId)-\(KretaDate.queryString(day))" }
    public var testId: String
    public var day: Date
    public var minutes: Int
    public var task: String
}

/// Spreads revision over the days before a test, heavier towards the end but
/// never on the test day itself, and skipping days already crowded by other tests.
public enum RevisionPlanner {
    /// The plan is anchored to the day the test was announced (not to today), so it stays the same
    /// from one day to the next: day 1 is always the notebook pass, the last day the quick review.
    /// Sessions on days already gone are still returned, so they can be ticked off or shown as missed.
    public static func plan(for test: AnnouncedTest, now: Date, otherTests: [AnnouncedTest] = [], lessons: [Lesson] = []) -> [RevisionSession] {
        let today = KretaDate.startOfDay(now)
        let testDay = KretaDate.startOfDay(test.date)
        guard KretaDate.daysBetween(today, testDay) >= 1 else { return [] }
        let anchor = min(today, KretaDate.startOfDay(test.announcedAt))
        let daysFromAnchor = KretaDate.daysBetween(anchor, testDay)
        let isBig = test.mode.folded.contains("temazaro") || test.mode.folded.contains("dolgozat")
        let totalMinutes = isBig ? 180 : 90
        let window = min(daysFromAnchor, isBig ? 6 : 3)
        guard window >= 1 else { return [] }
        let days = (1...window).map { KretaDate.addDays(-$0, to: testDay) }.filter { $0 >= anchor }.reversed()
        let busy = Set(otherTests.filter { $0.id != test.id }.map { KretaDate.queryString($0.date) })
        let usable = Array(days).filter { !busy.contains(KretaDate.queryString(KretaDate.addDays(1, to: $0))) || days.count <= 2 }
        let chosen = usable.isEmpty ? Array(days) : usable
        guard !chosen.isEmpty else { return [] }
        // Weights 1,2,3… so later days get more.
        let weights = (1...chosen.count).map(Double.init)
        let wsum = weights.reduce(0, +)
        let steps = taskTemplates(isBig: isBig, count: chosen.count, topic: test.topic)
        return chosen.enumerated().map { i, day in
            let minutes = max(15, Int((Double(totalMinutes) * weights[i] / wsum / 5).rounded()) * 5)
            return RevisionSession(testId: test.id, day: day, minutes: minutes, task: steps[i])
        }
    }

    static func taskTemplates(isBig: Bool, count: Int, topic: String) -> [String] {
        let t = topic.isEmpty ? "az anyag" : topic
        let pool = [
            "Füzet átfutása: \(t) — mi az, amit nem értesz?",
            "Jegyzet egy oldalra: \(t) lényege, saját szavakkal.",
            "Feladatok: 5 könnyű + 3 nehezebb példa.",
            "Régi hibák: nézd át a javított dolgozatokat.",
            "Kikérdezés: mondd el hangosan, mintha te tanítanád.",
            "Próbadolgozat időre, utána javítás piros tollal.",
            "Gyors ismétlés + korán alvás. Ennyi.",
        ]
        if count == 1 { return ["Gyors ismétlés: \(t) — jegyzet, 3 feladat, alvás."] }
        var out = Array(pool.prefix(max(0, count - 1)))
        out.append(pool.last!)
        return out
    }
}

/// One line of the Today tab's study list.
public struct StudyItem: Hashable, Sendable, Identifiable {
    public var id: String { session.id }
    public var session: RevisionSession
    public var test: AnnouncedTest
    /// A session from an earlier day that was not ticked off, while its test is still ahead.
    public var isOverdue: Bool
}

public enum StudyAgenda {
    /// What to study today: today's sessions of every upcoming test plus the latest one not ticked off,
    /// most urgent test first. `tomorrow` is a preview of the next day's sessions.
    public static func make(tests: [AnnouncedTest], now: Date, done: Set<String>) -> (today: [StudyItem], tomorrow: [StudyItem]) {
        let today = KretaDate.startOfDay(now)
        let tomorrow = KretaDate.addDays(1, to: today)
        var t: [StudyItem] = [], n: [StudyItem] = []
        for test in tests.sorted(by: { $0.date < $1.date }) {
            let plan = RevisionPlanner.plan(for: test, now: now, otherTests: tests)
            // Only the most recent missed step carries over: a wall of "missed" rows helps nobody
            // (e.g. right after installing the app, for a test announced a week ago).
            if let missed = plan.last(where: { KretaDate.startOfDay($0.day) < today && !done.contains($0.id) }) {
                t.append(StudyItem(session: missed, test: test, isOverdue: true))
            }
            for s in plan {
                let day = KretaDate.startOfDay(s.day)
                if day == today { t.append(StudyItem(session: s, test: test, isOverdue: false)) }
                else if day == tomorrow { n.append(StudyItem(session: s, test: test, isOverdue: false)) }
            }
        }
        // Per test: missed sessions first, then today's.
        t.sort { a, b in
            if a.test.date != b.test.date { return a.test.date < b.test.date }
            return a.session.day < b.session.day
        }
        return (t, n)
    }

    /// The tick-off state is stored as `id|id|…` (shared by the Today tab and the test page).
    public static func doneSet(_ raw: String) -> Set<String> { Set(raw.split(separator: "|").map(String.init)) }
    public static func toggled(_ id: String, in raw: String) -> String {
        var s = doneSet(raw)
        if s.contains(id) { s.remove(id) } else { s.insert(id) }
        return s.sorted().joined(separator: "|")
    }
}
