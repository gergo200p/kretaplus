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
    public static func plan(for test: AnnouncedTest, now: Date, otherTests: [AnnouncedTest] = [], lessons: [Lesson] = []) -> [RevisionSession] {
        let today = KretaDate.startOfDay(now)
        let testDay = KretaDate.startOfDay(test.date)
        let daysLeft = KretaDate.daysBetween(today, testDay)
        guard daysLeft >= 1 else { return [] }
        let isBig = test.mode.folded.contains("temazaro") || test.mode.folded.contains("dolgozat")
        let totalMinutes = isBig ? 180 : 90
        let window = min(daysLeft, isBig ? 6 : 3)
        let days = (1...window).map { KretaDate.addDays(-$0, to: testDay) }.filter { $0 >= today }.reversed()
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
