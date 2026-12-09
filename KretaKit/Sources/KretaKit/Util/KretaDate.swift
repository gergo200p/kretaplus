import Foundation

/// Date helpers. KRÉTA returns UTC ISO-8601 timestamps (sometimes with fractional
/// seconds, sometimes without a zone designator for the e-ügyintézés API).
/// Everything that is "a day" is bucketed in Europe/Budapest.
public enum KretaDate {
    public static let timeZone = TimeZone(identifier: "Europe/Budapest") ?? .current

    public static let calendar: Calendar = {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = timeZone
        c.locale = Locale(identifier: "hu_HU")
        c.firstWeekday = 2
        c.minimumDaysInFirstWeek = 4
        return c
    }()

    // Formatters are expensive to create; they are thread-safe for formatting/parsing, so cache them.
    nonisolated(unsafe) private static var formatterCache: [String: DateFormatter] = [:]
    nonisolated(unsafe) private static let isoPlain: ISO8601DateFormatter = {
        let f = ISO8601DateFormatter(); f.formatOptions = [.withInternetDateTime]; return f
    }()
    nonisolated(unsafe) private static let isoFractional: ISO8601DateFormatter = {
        let f = ISO8601DateFormatter(); f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]; return f
    }()
    private static let cacheLock = NSLock()

    private static func isoFormatter(fractional: Bool) -> ISO8601DateFormatter {
        fractional ? isoFractional : isoPlain
    }

    private static func localFormatter(_ format: String) -> DateFormatter {
        cacheLock.lock(); defer { cacheLock.unlock() }
        if let f = formatterCache[format] { return f }
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = timeZone
        f.dateFormat = format
        formatterCache[format] = f
        return f
    }

    /// Parses any timestamp shape KRÉTA is known to send.
    public static func parse(_ string: String?) -> Date? {
        guard var s = string?.trimmingCharacters(in: .whitespaces), !s.isEmpty else { return nil }
        if let d = isoFormatter(fractional: false).date(from: s) { return d }
        if let d = isoFormatter(fractional: true).date(from: s) { return d }
        // Trim fractional seconds longer than 3 digits (".1234567Z")
        if let dot = s.firstIndex(of: ".") {
            let afterDot = s[s.index(after: dot)...]
            let digits = afterDot.prefix { $0.isNumber }
            let rest = afterDot.dropFirst(digits.count)
            s = String(s[..<dot]) + (digits.isEmpty ? "" : "." + digits.prefix(3)) + rest
            if let d = isoFormatter(fractional: true).date(from: s) { return d }
            if let d = isoFormatter(fractional: false).date(from: s) { return d }
        }
        for fmt in ["yyyy-MM-dd'T'HH:mm:ss.SSS", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd'T'HH:mm", "yyyy-MM-dd"] {
            if let d = localFormatter(fmt).date(from: s) { return d }
        }
        return nil
    }

    /// `yyyy-MM-dd` in Budapest time, the format KRÉTA query parameters use.
    public static func queryString(_ date: Date) -> String {
        localFormatter("yyyy-MM-dd").string(from: date)
    }

    public static func iso(_ date: Date) -> String {
        isoFormatter(fractional: false).string(from: date)
    }

    public static func startOfDay(_ date: Date) -> Date { calendar.startOfDay(for: date) }

    public static func addDays(_ n: Int, to date: Date) -> Date {
        calendar.date(byAdding: .day, value: n, to: date) ?? date.addingTimeInterval(Double(n) * 86400)
    }

    public static func daysBetween(_ a: Date, _ b: Date) -> Int {
        calendar.dateComponents([.day], from: startOfDay(a), to: startOfDay(b)).day ?? 0
    }

    public static func isSameDay(_ a: Date, _ b: Date) -> Bool { calendar.isDate(a, inSameDayAs: b) }

    /// Builds a Budapest-local date.
    public static func make(_ y: Int, _ m: Int, _ d: Int, _ h: Int = 0, _ min: Int = 0) -> Date {
        calendar.date(from: DateComponents(year: y, month: m, day: d, hour: h, minute: min)) ?? Date()
    }

    public static func components(_ date: Date) -> DateComponents {
        calendar.dateComponents([.year, .month, .day, .hour, .minute, .weekday], from: date)
    }

    /// Monday 00:00 of the week containing `date`.
    public static func startOfWeek(_ date: Date) -> Date {
        let cal = calendar
        let comps = cal.dateComponents([.yearForWeekOfYear, .weekOfYear], from: date)
        return cal.date(from: comps) ?? startOfDay(date)
    }

    /// Weekday index 0 = Monday … 6 = Sunday.
    public static func weekdayIndex(_ date: Date) -> Int {
        let w = calendar.component(.weekday, from: date) // 1 = Sunday
        return (w + 5) % 7
    }

    private static let monthsShort = ["jan.", "febr.", "márc.", "ápr.", "máj.", "jún.", "júl.", "aug.", "szept.", "okt.", "nov.", "dec."]
    private static let monthsLong = ["január", "február", "március", "április", "május", "június", "július", "augusztus", "szeptember", "október", "november", "december"]
    public static let weekdayNames = ["hétfő", "kedd", "szerda", "csütörtök", "péntek", "szombat", "vasárnap"]
    public static let weekdayShort = ["H", "K", "Sze", "Cs", "P", "Szo", "V"]

    /// „dec. 9., kedd”
    public static func dayLabel(_ date: Date, weekday: Bool = true) -> String {
        let c = components(date)
        let base = "\(monthsShort[(c.month ?? 1) - 1]) \(c.day ?? 1)."
        return weekday ? "\(base), \(weekdayNames[weekdayIndex(date)])" : base
    }

    public static func monthName(_ month: Int) -> String { monthsLong[max(0, min(11, month - 1))] }
    public static func monthShort(_ month: Int) -> String { monthsShort[max(0, min(11, month - 1))] }

    /// „8:00”
    public static func time(_ date: Date) -> String {
        let c = components(date)
        return String(format: "%d:%02d", c.hour ?? 0, c.minute ?? 0)
    }

    /// „12 perce”, „3 órája”, „tegnap”, „5 napja”
    public static func relativePast(from date: Date, now: Date) -> String {
        let s = max(0, now.timeIntervalSince(date))
        if s < 60 { return "épp most" }
        let m = Int(s / 60)
        if m < 60 { return "\(m) perce" }
        let h = m / 60
        if h < 24 { return "\(h) órája" }
        let d = daysBetween(date, now)
        if d == 1 { return "tegnap" }
        return "\(d) napja"
    }
}

public extension Double {
    /// Hungarian decimal: 4,62
    func hu(_ digits: Int = 2) -> String {
        String(format: "%.\(digits)f", self).replacingOccurrences(of: ".", with: ",")
    }
}
