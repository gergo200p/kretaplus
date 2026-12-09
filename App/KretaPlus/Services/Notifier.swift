import Foundation
import UserNotifications
import KretaKit

/// Local notifications: new grades, new tests, cancelled lessons, morning brief.
enum Notifier {
    static func requestAuthorization() async {
        _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])
    }

    private static func post(_ id: String, title: String, body: String) {
        let c = UNMutableNotificationContent()
        c.title = title; c.body = body; c.sound = .default
        UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: id, content: c, trigger: nil))
    }

    static func markAllSeen(_ s: Snapshot, local: inout LocalState) {
        local.notifiedGradeIds = Set(s.grades.map(\.id))
        local.notifiedTestIds = Set(s.tests.map(\.id))
        local.notifiedCancelIds = Set(s.lessons.filter(\.isCancelled).map(\.id))
    }

    static func notifyChanges(old: Snapshot, new: Snapshot, local: inout LocalState, now: Date) {
        let d = UserDefaults.standard
        if local.notifiedGradeIds.isEmpty { markAllSeen(old, local: &local) }
        let newGrades = new.grades.filter { !local.notifiedGradeIds.contains($0.id) }
        if d.bool(forKey: "notifyGrades", default: true) {
            for g in newGrades.prefix(5) {
                let hide = d.bool(forKey: "gradeReveal", default: true)
                post("grade-\(g.id)", title: "Új jegy: \(g.subject.name)",
                     body: hide ? "Nyisd meg, és kapard le. \(g.mode ?? "")" : "\(gradeText(g)) — \(g.topic ?? g.mode ?? "")")
            }
        }
        local.notifiedGradeIds.formUnion(newGrades.map(\.id))

        let newTests = new.tests.filter { !local.notifiedTestIds.contains($0.id) && $0.date >= KretaDate.startOfDay(now) }
        if d.bool(forKey: "notifyTests", default: true) {
            for t in newTests.prefix(5) {
                post("test-\(t.id)", title: "Új számonkérés: \(t.subject.name)", body: "\(KretaDate.dayLabel(t.date)) — \(t.topic.isEmpty ? t.mode : t.topic)")
            }
        }
        local.notifiedTestIds.formUnion(new.tests.map(\.id))

        let cancelled = new.lessons.filter { $0.isCancelled && $0.start > now && !local.notifiedCancelIds.contains($0.id) }
        if d.bool(forKey: "notifyCancel", default: true) {
            for l in cancelled.prefix(3) {
                post("cancel-\(l.id)", title: "Elmarad: \(l.displayName)", body: "\(KretaDate.dayLabel(l.start)), \(KretaDate.time(l.start))")
            }
        }
        local.notifiedCancelIds.formUnion(cancelled.map(\.id))
    }

    /// Morning brief for the next school day at the chosen time (default 6:30).
    static func scheduleMorningBrief(snapshot s: Snapshot, now: Date) {
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: ["morning-brief"])
        guard UserDefaults.standard.bool(forKey: "morningBrief", default: true) else { return }
        let minutes = UserDefaults.standard.object(forKey: "morningBriefMinutes") as? Int ?? 390
        var day = KretaDate.startOfDay(now)
        let todayBrief = KretaDate.calendar.date(byAdding: .minute, value: minutes, to: day)!
        if todayBrief <= now { day = KretaDate.addDays(1, to: day) }
        guard case let (lessonDay, lessons)? = TodayLogic.nextSchoolDay(after: KretaDate.addDays(-1, to: day), in: s.lessons),
              KretaDate.isSameDay(lessonDay, day) else { return }
        let real = lessons.filter { !$0.isCancelled }
        guard let first = real.first else { return }
        let tests = s.tests.filter { KretaDate.isSameDay($0.date, day) }
        let hw = s.homework.filter { KretaDate.isSameDay($0.dueAt, day) }
        var parts = ["Első óra \(KretaDate.time(first.start)): \(first.displayName), \(first.room)."]
        if !tests.isEmpty { parts.append("Ma: " + tests.map { "\($0.subject.name) \($0.mode.lowercased())" }.joined(separator: ", ") + ".") }
        if !hw.isEmpty { parts.append("\(hw.count) házi esedékes.") }
        let changes = lessons.filter { $0.isCancelled || $0.isSubstituted }.count
        if changes > 0 { parts.append("\(changes) változás az órarendben.") }
        let c = UNMutableNotificationContent()
        c.title = "Reggeli összefoglaló"
        c.body = parts.joined(separator: " ")
        var comps = KretaDate.calendar.dateComponents([.year, .month, .day], from: day)
        comps.hour = minutes / 60; comps.minute = minutes % 60
        center.add(UNNotificationRequest(identifier: "morning-brief", content: c, trigger: UNCalendarNotificationTrigger(dateMatching: comps, repeats: false)))
    }
}
