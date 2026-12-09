import Foundation

public struct SubjectSummary: Sendable, Identifiable, Hashable {
    public var id: String { subject.key }
    public var subject: Subject
    public var grades: [Grade]
    public var average: Double?
    public var classAverage: Double?
    /// (date, running weighted average) points for the trend chart
    public var trend: [TrendPoint]
}

public struct TrendPoint: Sendable, Hashable, Identifiable {
    public var id: Date { date }
    public var date: Date
    public var value: Double
}

public enum Averages {
    /// Weighted average of mid-year numeric grades. Weight is `SulySzazalekErteke` (100 = normal, 200 = témazáró).
    public static func weighted(_ grades: [Grade]) -> Double? {
        let g = grades.filter(\.countsInAverage)
        let wsum = g.reduce(0) { $0 + $1.weightPercent }
        guard wsum > 0 else { return nil }
        let total = g.reduce(0.0) { $0 + Double($1.value ?? 0) * Double($1.weightPercent) }
        return total / Double(wsum)
    }

    /// Running weighted average after each grade, in chronological order.
    public static func trend(_ grades: [Grade]) -> [TrendPoint] {
        var points: [TrendPoint] = []
        var wsum = 0, total = 0.0
        for g in grades.filter(\.countsInAverage).sorted(by: { $0.date < $1.date }) {
            wsum += g.weightPercent
            total += Double(g.value ?? 0) * Double(g.weightPercent)
            let p = TrendPoint(date: g.date, value: total / Double(wsum))
            if let last = points.last, KretaDate.isSameDay(last.date, g.date) { points[points.count - 1] = p } else { points.append(p) }
        }
        return points
    }

    /// What would the average become with one extra grade?
    public static func whatIf(_ grades: [Grade], adding value: Int, weightPercent: Int = 100) -> Double? {
        guard let s = grades.first?.subject else { return nil }
        let extra = Grade(id: "whatif", date: Date(), recordedAt: Date(), subject: s, topic: nil, mode: nil, type: .midYear,
                          value: value, textValue: "\(value)", weightPercent: weightPercent, teacher: "")
        return weighted(grades + [extra])
    }

    public static func summaries(grades: [Grade], classAverages: [ClassAverage] = []) -> [SubjectSummary] {
        let groups = Dictionary(grouping: grades, by: { $0.subject.key })
        let classAvg = Dictionary(classAverages.map { ($0.subjectKey, $0.classAverage) }, uniquingKeysWith: { a, _ in a })
        return groups.values.compactMap { list -> SubjectSummary? in
            guard let first = list.first else { return nil }
            let sorted = list.sorted { $0.date > $1.date }
            return SubjectSummary(subject: first.subject, grades: sorted, average: weighted(list),
                                  classAverage: classAvg[first.subject.key] ?? nil, trend: trend(list))
        }.sorted { ($0.average ?? 0) > ($1.average ?? 0) }
    }

    /// Simple mean of the subject averages (what students call "the total average").
    public static func overall(_ summaries: [SubjectSummary]) -> Double? {
        let avgs = summaries.compactMap(\.average)
        guard !avgs.isEmpty else { return nil }
        return avgs.reduce(0, +) / Double(avgs.count)
    }

    /// Rounded grade the way Hungarian teachers usually round (x.5 rounds up).
    public static func rounded(_ avg: Double) -> Int { min(5, max(1, Int((avg + 0.5).rounded(.down)))) }
}
