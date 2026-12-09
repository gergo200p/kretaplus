import Foundation
import SwiftUI
import KretaKit
#if canImport(AlarmKit)
import AlarmKit
#endif

/// Smart alarm: rings `leadMinutes` before tomorrow's first (non-cancelled) lesson.
@MainActor
enum AlarmService {
    static var leadMinutes: Int {
        get { UserDefaults.standard.object(forKey: "alarmLead") as? Int ?? 75 }
        set { UserDefaults.standard.set(newValue, forKey: "alarmLead") }
    }

    static func wakeTime(snapshot: Snapshot, now: Date) -> (Date, Lesson)? {
        guard case let (_, lessons)? = TodayLogic.nextSchoolDay(after: now, in: snapshot.lessons),
              let first = lessons.first(where: { !$0.isCancelled }) else { return nil }
        return (first.start.addingTimeInterval(-Double(leadMinutes) * 60), first)
    }

    #if canImport(AlarmKit)
    struct WakeMetadata: AlarmMetadata {}

    static func schedule(at date: Date, lesson: Lesson) async throws {
        let manager = AlarmManager.shared
        let auth = try await manager.requestAuthorization()
        guard auth == .authorized else { throw NSError(domain: "Alarm", code: 1, userInfo: [NSLocalizedDescriptionKey: "Nincs engedély az ébresztőhöz."]) }
        if let old = UserDefaults.standard.string(forKey: "alarmId").flatMap(UUID.init(uuidString:)) {
            try? manager.cancel(id: old)
        }
        let stop = AlarmButton(text: "Felkeltem", textColor: .white, systemImageName: "sunrise.fill")
        let alert = AlarmPresentation.Alert(title: "Első óra \(KretaDate.time(lesson.start)): \(lesson.displayName)", stopButton: stop)
        let attributes = AlarmAttributes<WakeMetadata>(presentation: AlarmPresentation(alert: alert), metadata: WakeMetadata(), tintColor: Theme.redPen)
        let config = AlarmManager.AlarmConfiguration<WakeMetadata>(schedule: .fixed(date), attributes: attributes)
        let id = UUID()
        _ = try await manager.schedule(id: id, configuration: config)
        UserDefaults.standard.set(id.uuidString, forKey: "alarmId")
        UserDefaults.standard.set(date.timeIntervalSince1970, forKey: "alarmDate")
    }

    static func cancel() {
        if let old = UserDefaults.standard.string(forKey: "alarmId").flatMap(UUID.init(uuidString:)) {
            try? AlarmManager.shared.cancel(id: old)
        }
        UserDefaults.standard.removeObject(forKey: "alarmId")
        UserDefaults.standard.removeObject(forKey: "alarmDate")
    }
    #else
    static func schedule(at date: Date, lesson: Lesson) async throws {}
    static func cancel() {}
    #endif

    static var scheduledDate: Date? {
        let t = UserDefaults.standard.double(forKey: "alarmDate")
        return t > 0 ? Date(timeIntervalSince1970: t) : nil
    }
}
