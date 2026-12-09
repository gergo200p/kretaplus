import AppIntents
import WidgetKit
import Foundation

/// Interactive homework widget: tick a homework as done (runs in the widget process).
struct ToggleHomeworkIntent: AppIntent {
    static var title: LocalizedStringResource = "Házi feladat kész"
    static var isDiscoverable: Bool = false

    @Parameter(title: "Házi azonosító") var homeworkId: String

    init() {}
    init(homeworkId: String) { self.homeworkId = homeworkId }

    func perform() async throws -> some IntentResult {
        Shared.toggleHomework(homeworkId)
        WidgetCenter.shared.reloadTimelines(ofKind: "HomeworkWidget")
        return .result()
    }
}

/// Control Center control: opens today's timetable.
struct OpenTimetableIntent: AppIntent {
    static var title: LocalizedStringResource = "Mai órarend megnyitása"
    static var description = IntentDescription("Megnyitja a Kréta+ mai nézetét.")
    static var openAppWhenRun: Bool = true

    init() {}

    func perform() async throws -> some IntentResult {
        Shared.defaults.set("today", forKey: Shared.pendingRouteKey)
        return .result()
    }
}
