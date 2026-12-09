import AppIntents
import KretaKit

/// Siri / Shortcuts. Answers come from the shared widget snapshot, so they work without opening the app.
struct NextLessonIntent: AppIntent {
    static var title: LocalizedStringResource = "Mi a következő órám?"
    static var description = IntentDescription("Megmondja a következő órádat, a termet és hogy mikor kezdődik.")

    func perform() async throws -> some IntentResult & ProvidesDialog {
        guard let w = Shared.widgetSnapshot() else { return .result(dialog: "Még nincs letöltött órarend. Nyisd meg egyszer a Kréta+-t.") }
        let now = Date()
        if let cur = w.lessons.first(where: { !$0.cancelled && $0.start <= now && now < $0.end }) {
            let next = w.lessons.first { !$0.cancelled && $0.start >= cur.end }
            let mins = Int(cur.end.timeIntervalSince(now) / 60)
            let tail = next.map { " Utána \($0.name) lesz a \($0.room) teremben, \(KretaDate.time($0.start))-kor." } ?? " Utána vége a napnak."
            return .result(dialog: "Most \(cur.name) van, még \(mins) percig.\(tail)")
        }
        guard let next = w.lessons.first(where: { !$0.cancelled && $0.start > now }) else {
            return .result(dialog: "A következő napokra nincs órád az órarendben.")
        }
        let day = KretaDate.isSameDay(next.start, now) ? "ma" : KretaDate.dayLabel(next.start)
        return .result(dialog: "\(next.name), \(day) \(KretaDate.time(next.start))-kor, a \(next.room) teremben.\(next.substituted ? " Helyettesítéssel: \(next.teacher)." : "")")
    }
}

struct NextTestIntent: AppIntent {
    static var title: LocalizedStringResource = "Mikor lesz a következő dolgozat?"
    static var description = IntentDescription("A legközelebbi bejelentett számonkérés.")

    func perform() async throws -> some IntentResult & ProvidesDialog {
        guard let w = Shared.widgetSnapshot() else { return .result(dialog: "Még nincs adat. Nyisd meg egyszer a Kréta+-t.") }
        guard let t = w.tests.first(where: { $0.date >= KretaDate.startOfDay(Date()) }) else {
            return .result(dialog: "Nincs bejelentett számonkérés. Gyanús, de elfogadjuk.")
        }
        let days = KretaDate.daysBetween(Date(), t.date)
        let when = days == 0 ? "ma" : days == 1 ? "holnap" : "\(days) nap múlva, \(KretaDate.dayLabel(t.date))"
        return .result(dialog: "\(t.subject) \(when)\(t.topic.isEmpty ? "" : ": \(t.topic)").")
    }
}

struct HomeworkTomorrowIntent: AppIntent {
    static var title: LocalizedStringResource = "Mi a házi holnapra?"
    static var description = IntentDescription("A holnapra esedékes házi feladatok.")

    func perform() async throws -> some IntentResult & ProvidesDialog {
        guard let w = Shared.widgetSnapshot() else { return .result(dialog: "Még nincs adat. Nyisd meg egyszer a Kréta+-t.") }
        let tomorrow = KretaDate.addDays(1, to: Date())
        let items = w.homework.filter { KretaDate.isSameDay($0.due, tomorrow) && !$0.done }
        if items.isEmpty { return .result(dialog: "Holnapra nincs házi. Gyanús, de elfogadjuk.") }
        let list = items.map { "\($0.subject): \($0.text.split(separator: "\n").first.map(String.init) ?? "")" }.joined(separator: " ")
        return .result(dialog: "Holnapra \(items.count) házi van. \(list)")
    }
}

struct KretaShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(intent: NextLessonIntent(), phrases: [
            "Mi a következő órám a \(.applicationName)-ban?",
            "\(.applicationName) következő óra",
            "Next lesson in \(.applicationName)",
        ], shortTitle: "Következő óra", systemImageName: "clock")
        AppShortcut(intent: NextTestIntent(), phrases: [
            "Mikor lesz a következő dolgozat a \(.applicationName)-ban?",
            "\(.applicationName) következő dolgozat",
            "Next test in \(.applicationName)",
        ], shortTitle: "Következő dolgozat", systemImageName: "scope")
        AppShortcut(intent: HomeworkTomorrowIntent(), phrases: [
            "Mi a házi holnapra a \(.applicationName)-ban?",
            "\(.applicationName) házi holnapra",
            "Homework for tomorrow in \(.applicationName)",
        ], shortTitle: "Házi holnapra", systemImageName: "checklist")
    }
}
