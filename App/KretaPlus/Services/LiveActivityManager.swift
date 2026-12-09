import Foundation
import ActivityKit
import KretaKit

/// Keeps one Live Activity alive during the school day: current lesson + time left, then the next one.
@MainActor
final class LiveActivityManager {
    static let shared = LiveActivityManager()

    var enabled: Bool { UserDefaults.standard.bool(forKey: "liveActivity", default: true) }

    func update(snapshot: Snapshot, now: Date, studentName: String) {
        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        let today = TodayLogic.lessons(on: now, in: snapshot.lessons).filter { !$0.isCancelled }
        guard enabled, let first = today.first, let last = today.last,
              now >= first.start.addingTimeInterval(-45 * 60), now < last.end else {
            endAll()
            return
        }
        let state: LessonActivityAttributes.ContentState
        if let cur = today.first(where: { $0.start <= now && now < $0.end }) {
            let next = today.first { $0.start >= cur.end }
            state = .init(title: cur.displayName, room: cur.room, start: cur.start, end: cur.end, colorKey: cur.subject?.key ?? cur.name,
                          isBreak: false, nextTitle: next?.displayName, nextRoom: next?.room, nextStart: next?.start)
        } else if let next = today.first(where: { $0.start > now }) {
            let prevEnd = today.last(where: { $0.end <= now })?.end ?? now
            state = .init(title: "Szünet", room: "", start: prevEnd, end: next.start, colorKey: next.subject?.key ?? next.name,
                          isBreak: true, nextTitle: next.displayName, nextRoom: next.room, nextStart: next.start)
        } else { endAll(); return }

        let content = ActivityContent(state: state, staleDate: state.end)
        if let a = Activity<LessonActivityAttributes>.activities.first {
            Task { await a.update(content) }
        } else {
            _ = try? Activity.request(attributes: LessonActivityAttributes(studentName: studentName), content: content, pushType: nil)
        }
    }

    func endAll() {
        for a in Activity<LessonActivityAttributes>.activities {
            Task { await a.end(nil, dismissalPolicy: .immediate) }
        }
    }
}
