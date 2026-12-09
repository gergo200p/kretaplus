import Foundation
import EventKit
import KretaKit

/// Calendar export (tests + next two weeks' timetable) and Apple Reminders export (homework).
enum EventExport {
    static let store = EKEventStore()

    static func exportToCalendar(_ s: Snapshot, now: Date, includeTimetable: Bool) async throws -> Int {
        guard try await store.requestWriteOnlyAccessToEvents() else { throw err("Nincs naptár-hozzáférés.") }
        guard let cal = store.defaultCalendarForNewEvents else { throw err("Nincs alapértelmezett naptár.") }
        var n = 0
        for t in s.tests where t.date >= KretaDate.startOfDay(now) {
            let e = EKEvent(eventStore: store)
            e.calendar = cal
            e.title = "\(t.subject.name): \(t.mode.lowercased())"
            e.notes = t.topic
            if let l = s.lessons.first(where: { KretaDate.isSameDay($0.start, t.date) && $0.number == t.lessonNumber }) {
                e.startDate = l.start; e.endDate = l.end
            } else { e.isAllDay = true; e.startDate = t.date; e.endDate = t.date }
            e.addAlarm(EKAlarm(relativeOffset: -18 * 3600))
            try store.save(e, span: .thisEvent, commit: false); n += 1
        }
        if includeTimetable {
            let end = KretaDate.addDays(14, to: now)
            for l in s.lessons where l.start > now && l.start < end && !l.isCancelled {
                let e = EKEvent(eventStore: store)
                e.calendar = cal
                e.title = l.displayName
                e.location = l.room
                e.notes = l.substituteTeacher.map { "Helyettesít: \($0)" } ?? l.teacher
                e.startDate = l.start; e.endDate = l.end
                try store.save(e, span: .thisEvent, commit: false); n += 1
            }
        }
        try store.commit()
        return n
    }

    static func exportHomeworkToReminders(_ items: [Homework]) async throws -> Int {
        guard try await store.requestFullAccessToReminders() else { throw err("Nincs hozzáférés az Emlékeztetőkhöz.") }
        guard let list = store.defaultCalendarForNewReminders() else { throw err("Nincs alapértelmezett emlékeztető-lista.") }
        var n = 0
        for h in items {
            let r = EKReminder(eventStore: store)
            r.calendar = list
            r.title = "\(h.subject.name): \(h.text.split(separator: "\n").first.map(String.init) ?? "házi")"
            r.notes = h.text
            r.dueDateComponents = KretaDate.calendar.dateComponents([.year, .month, .day, .hour, .minute],
                                                                    from: KretaDate.addDays(-1, to: h.dueAt).addingTimeInterval(18 * 3600))
            try store.save(r, commit: false); n += 1
        }
        try store.commit()
        return n
    }

    private static func err(_ m: String) -> NSError { NSError(domain: "Export", code: 1, userInfo: [NSLocalizedDescriptionKey: m]) }
}
