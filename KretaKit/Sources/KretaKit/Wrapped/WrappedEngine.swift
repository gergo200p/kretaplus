import Foundation

public enum WrappedEdition: Codable, Sendable, Hashable {
    /// Calendar year
    case year(Int)
    /// School year starting `startYear`, semester 1 or 2
    case semester(startYear: Int, half: Int)

    public var title: String {
        switch self {
        case .year(let y): return "Év Wrapped \(y)"
        case .semester(let y, let h): return "Félév Wrapped \(y)/\(String(y + 1).suffix(2)) · \(h == 1 ? "I." : "II.") félév"
        }
    }

    public var shortTitle: String {
        switch self {
        case .year(let y): return "\(y)"
        case .semester(_, let h): return h == 1 ? "I. félév" : "II. félév"
        }
    }

    public func range(semesterEnd: Date? = nil) -> ClosedRange<Date> {
        switch self {
        case .year(let y): return KretaDate.make(y, 1, 1)...KretaDate.make(y, 12, 31, 23, 59)
        case .semester(let y, let h):
            let mid = semesterEnd ?? KretaDate.make(y + 1, 1, 23)
            return h == 1 ? KretaDate.make(y, 9, 1)...KretaDate.addDays(1, to: mid).addingTimeInterval(-60)
                          : KretaDate.addDays(1, to: mid)...KretaDate.make(y + 1, 6, 30, 23, 59)
        }
    }
}

public enum Archetype: String, Codable, Sendable, CaseIterable {
    case hajrazo, stabilOtos, comebackKid, csendesZseni, kaoszmagus, tulelo

    public var title: String {
        switch self {
        case .hajrazo: return "A Hajrázó"
        case .stabilOtos: return "A Stabil Ötös"
        case .comebackKid: return "A Comeback Kid"
        case .csendesZseni: return "A Csendes Zseni"
        case .kaoszmagus: return "A Káoszmágus"
        case .tulelo: return "A Túlélő"
        }
    }

    public var blurb: String {
        switch self {
        case .hajrazo: return "Félévközben alszol, a hajrában felrobbansz. A jegyeid az utolsó hetekben javulnak a legtöbbet. Stresszes? Igen. Működik? Szintén."
        case .stabilOtos: return "Nálad a négyes már rossz napnak számít. Kiszámítható vagy, mint a csengő — csak kevésbé idegesítő."
        case .comebackKid: return "Rosszul kezdtél, aztán fordítottál. Ez nem szerencse, ez sztori. Filmet is lehetne belőle csinálni, de inkább ne."
        case .csendesZseni: return "Nem jelentkezel mindig, de amikor igen, az ötös. A háttérből irányítod a naplót."
        case .kaoszmagus: return "Egyes és ötös ugyanazon a héten? Nálad ez nem hiba, hanem stílus. A naplód egy hullámvasút."
        case .tulelo: return "Nem mindig volt szép, de végigcsináltad. A túlélés is teljesítmény, ezt írd fel."
        }
    }
}

public struct WrappedSubjectStat: Codable, Sendable, Hashable {
    public var subject: Subject
    public var average: Double
    public var gradeCount: Int
}

public struct WrappedReport: Sendable {
    public var edition: WrappedEdition
    public var studentFirstName: String
    public var periodStart: Date
    public var periodEnd: Date
    /// First day we actually have data for (the API only serves the current school year).
    public var coverageStart: Date?
    public var coverageNote: String?

    public var lessonsAttended: Int
    public var minutesInClass: Int
    public var gradeCount: Int
    public var distribution: [Int: Int]
    public var mostCommonGrade: Int?
    public var overallAverage: Double?
    public var mainCharacter: WrappedSubjectStat?
    public var comeback: ComebackStat?
    public var bossFight: WrappedSubjectStat?
    public var longestFiveStreak: Int
    public var streakSubjects: [String]
    public var streakStart: Date?
    public var streakEnd: Date?
    public var hellWeekStart: Date?
    public var hellWeekTests: [AnnouncedTest]
    /// day → number of tests for the 5 weeks around the hell week (for the heatmap)
    public var heatmap: [HeatCell]
    public var topTeacher: String?
    public var topTeacherCount: Int
    public var topTeacherAverage: Double?
    public var earlyLessons: Int
    public var earliestStart: Date?
    public var absenceLessons: Int
    public var absenceDays: Int
    public var lateCount: Int
    public var lateMinutes: Int
    public var justifiedShare: Double
    public var archetype: Archetype
    public var archetypeReason: String

}

public struct ComebackStat: Sendable, Hashable {
    public var subject: Subject
    public var from: Double
    public var to: Double
}

public struct HeatCell: Codable, Sendable, Hashable, Identifiable {
    public var id: Date { day }
    public var day: Date
    public var count: Int
    public var isHellWeek: Bool
}

public enum WrappedAvailability: Sendable, Equatable {
    case available(WrappedEdition)
    case locked(WrappedEdition, unlocksAt: Date)
}

public enum WrappedEngine {
    /// Év Wrapped for year Y unlocks on Dec 1 of Y and stays until Nov 30 of Y+1 (then the next one takes over).
    public static func yearEdition(now: Date) -> WrappedAvailability {
        let c = KretaDate.components(now)
        let y = c.year ?? 2026
        let unlock = KretaDate.make(y, 12, 1)
        if now >= unlock { return .available(.year(y)) }
        // Before Dec 1: last year's is still available.
        return .available(.year(y - 1))
    }

    public static func nextYearUnlock(now: Date) -> Date? {
        let y = KretaDate.components(now).year ?? 2026
        let unlock = KretaDate.make(y, 12, 1)
        return now < unlock ? unlock : nil
    }

    /// Latest semester that has ended.
    public static func semesterEdition(now: Date, calendar: [SchoolCalendarDay]) -> WrappedAvailability {
        let sy = BreakCountdown.schoolYear(containing: now)
        let y = KretaDate.components(sy.lowerBound).year ?? 2026
        let semEnd = calendar.first { $0.kind == .semesterEnd && sy.contains($0.date) }?.date ?? KretaDate.make(y + 1, 1, 23)
        let yearEnd = calendar.first { $0.kind == .lastDay && sy.contains($0.date) }?.date ?? KretaDate.make(y + 1, 6, 19)
        if now > yearEnd { return .available(.semester(startYear: y, half: 2)) }
        if now > semEnd { return .available(.semester(startYear: y, half: 1)) }
        return .available(.semester(startYear: y - 1, half: 2))
    }

    public static func build(_ s: Snapshot, edition: WrappedEdition, now: Date) -> WrappedReport {
        let semEnd = s.calendar.first { $0.kind == .semesterEnd && edition.range().contains($0.date) }?.date
        let range = edition.range(semesterEnd: semEnd)
        let end = min(range.upperBound, now)
        let inRange: (Date) -> Bool = { $0 >= range.lowerBound && $0 <= end }

        let lessons = s.lessons.filter { inRange($0.start) && $0.end <= now && !$0.isCancelled }
        let absences = s.absences.filter { inRange($0.date) }
        let missed = Set(absences.filter { $0.kind == .absence }.compactMap { a in a.lessonStart.map { KretaDate.iso($0) } })
        let attended = lessons.filter { !missed.contains(KretaDate.iso($0.start)) && $0.presence?.folded != "hianyzas" }
        let grades = s.grades.filter { inRange($0.date) && $0.value != nil && $0.type == .midYear }
        let tests = s.tests.filter { inRange($0.date) }

        // Coverage honesty
        let earliest = [s.lessons.first?.start, s.grades.map(\.date).min()].compactMap { $0 }.min()
        var coverageNote: String? = nil
        if let e = earliest, e > KretaDate.addDays(14, to: range.lowerBound) {
            coverageNote = "Adatok: \(KretaDate.dayLabel(e, weekday: false)) – \(KretaDate.dayLabel(end, weekday: false)). A KRÉTA csak az aktuális tanévet adja ki, a korábbiakat csak akkor látjuk, ha a Kréta+ már akkor is szinkronizált."
        }

        // Distribution
        var dist: [Int: Int] = [:]
        for g in grades { dist[g.value!, default: 0] += 1 }
        let mostCommon = dist.max { a, b in a.value == b.value ? a.key < b.key : a.value < b.value }?.key

        // Subjects
        let bySubject = Dictionary(grouping: grades, by: { $0.subject.key })
        let stats = bySubject.values.compactMap { list -> WrappedSubjectStat? in
            guard list.count >= 3, let avg = Averages.weighted(list) else { return nil }
            return WrappedSubjectStat(subject: list[0].subject, average: avg, gradeCount: list.count)
        }
        // Credibility-weighted: six fives in music shouldn't beat fourteen near-perfect English grades.
        func credibility(_ s: WrappedSubjectStat) -> Double { (s.average * Double(s.gradeCount) + 4.0 * 4) / Double(s.gradeCount + 4) }
        let main = stats.max { credibility($0) == credibility($1) ? $0.gradeCount < $1.gradeCount : credibility($0) < credibility($1) }
        let boss = stats.filter { $0.subject.key != main?.subject.key }.min { $0.average < $1.average }

        // Comeback: first half vs second half of the subject's grades in the period
        var comeback: (Subject, Double, Double)? = nil
        var bestDelta = 0.25
        for list in bySubject.values where list.count >= 4 {
            let sorted = list.sorted { $0.date < $1.date }
            let half = sorted.count / 2
            guard let a = Averages.weighted(Array(sorted[..<half])), let b = Averages.weighted(Array(sorted[half...])) else { continue }
            if b - a > bestDelta { bestDelta = b - a; comeback = (sorted[0].subject, a, b) }
        }

        // Longest streak of 5s
        var best = 0, cur = 0, bestStart: Date? = nil, bestEnd: Date? = nil, curStart: Date? = nil
        var curSubjects: [String] = [], bestSubjects: [String] = []
        for g in grades.sorted(by: { $0.date == $1.date ? $0.id < $1.id : $0.date < $1.date }) {
            if g.value == 5 {
                if cur == 0 { curStart = g.date; curSubjects = [] }
                cur += 1; curSubjects.append(g.subject.name)
                if cur > best { best = cur; bestStart = curStart; bestEnd = g.date; bestSubjects = curSubjects }
            } else { cur = 0 }
        }

        // Hell week
        let byWeek = Dictionary(grouping: tests, by: { KretaDate.startOfWeek($0.date) })
        let hell = byWeek.max { a, b in a.value.count == b.value.count ? a.key > b.key : a.value.count < b.value.count }
        var heat: [HeatCell] = []
        if let hw = hell?.key {
            let from = KretaDate.addDays(-14, to: hw)
            let counts = Dictionary(grouping: s.tests, by: { KretaDate.queryString($0.date) }).mapValues(\.count)
            for i in 0..<35 {
                let d = KretaDate.addDays(i, to: from)
                heat.append(HeatCell(day: d, count: counts[KretaDate.queryString(d)] ?? 0, isHellWeek: d >= hw && d < KretaDate.addDays(7, to: hw)))
            }
        }

        // Teacher
        let byTeacher = Dictionary(grouping: grades.filter { !$0.teacher.isEmpty }, by: \.teacher)
        let top = byTeacher.max { $0.value.count < $1.value.count }

        // Early bird
        let early = attended.filter {
            let c = KretaDate.components($0.start); return (c.hour ?? 9) < 8
        }
        let earliest0 = early.min { a, b in
            let ca = KretaDate.components(a.start), cb = KretaDate.components(b.start)
            return (ca.hour! * 60 + ca.minute!) < (cb.hour! * 60 + cb.minute!)
        }

        // Absences
        let absent = absences.filter { $0.kind == .absence }
        let lates = absences.filter { $0.kind == .late }
        let justified = absent.filter { $0.justification == .justified }.count
        let absenceDays = Set(absent.map { KretaDate.queryString($0.date) }).count

        // Archetype
        let values = grades.compactMap(\.value).map(Double.init)
        let mean = values.isEmpty ? 0 : values.reduce(0, +) / Double(values.count)
        let sd = values.isEmpty ? 0 : sqrt(values.map { ($0 - mean) * ($0 - mean) }.reduce(0, +) / Double(values.count))
        let fivesShare = values.isEmpty ? 0 : Double(values.filter { $0 == 5 }.count) / Double(values.count)
        let lastWeeks = grades.filter { $0.date >= KretaDate.addDays(-35, to: end) }
        let lateAvg = Averages.weighted(lastWeeks), restAvg = Averages.weighted(grades.filter { $0.date < KretaDate.addDays(-35, to: end) })
        let archetype: Archetype
        let reason: String
        if let cb = comeback, cb.2 - cb.1 >= 0.7 {
            archetype = .comebackKid; reason = "\(cb.0.name): \(cb.1.hu()) → \(cb.2.hu())"
        } else if mean >= 4.55 && sd < 0.75 {
            archetype = .stabilOtos; reason = "átlag \(mean.hu()), szórás \(sd.hu())"
        } else if let l = lateAvg, let r = restAvg, l - r >= 0.45, lastWeeks.count >= 4 {
            archetype = .hajrazo; reason = "utolsó 5 hét: \(l.hu()), előtte \(r.hu())"
        } else if sd >= 1.15 {
            archetype = .kaoszmagus; reason = "szórás \(sd.hu()) — egyesek és ötösök vegyesen"
        } else if mean >= 4.2 && fivesShare >= 0.45 && absent.count < 30 {
            archetype = .csendesZseni; reason = "\(Int(fivesShare * 100))% ötös, kevés hiányzás"
        } else {
            archetype = .tulelo; reason = "átlag \(mean.hu())"
        }

        var report = WrappedReport(edition: edition, studentFirstName: s.student.firstName, periodStart: range.lowerBound, periodEnd: end,
                                   coverageStart: earliest, coverageNote: coverageNote, lessonsAttended: attended.count,
                                   minutesInClass: attended.reduce(0) { $0 + Int($1.end.timeIntervalSince($1.start) / 60) },
                                   gradeCount: grades.count, distribution: dist, mostCommonGrade: mostCommon,
                                   overallAverage: Averages.overall(Averages.summaries(grades: grades)), mainCharacter: main,
                                   comeback: nil, bossFight: boss, longestFiveStreak: best, streakSubjects: bestSubjects,
                                   streakStart: bestStart, streakEnd: bestEnd, hellWeekStart: hell?.key,
                                   hellWeekTests: (hell?.value ?? []).sorted { $0.date < $1.date }, heatmap: heat,
                                   topTeacher: top?.key, topTeacherCount: top?.value.count ?? 0,
                                   topTeacherAverage: top.flatMap { Averages.weighted($0.value) }, earlyLessons: early.count,
                                   earliestStart: earliest0?.start, absenceLessons: absent.count, absenceDays: absenceDays,
                                   lateCount: lates.count, lateMinutes: lates.reduce(0) { $0 + ($1.minutesLate ?? 0) },
                                   justifiedShare: absent.isEmpty ? 1 : Double(justified) / Double(absent.count),
                                   archetype: archetype, archetypeReason: reason)
        report.comeback = comeback.map { ComebackStat(subject: $0.0, from: $0.1, to: $0.2) }
        return report
    }
}
