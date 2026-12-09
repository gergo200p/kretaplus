import Foundation
import KretaKit

/// Things the app, the widget extension and App Intents share through the App Group.
enum Shared {
    static let appGroup = "group.hu.kretaplus.shared"
    static var defaults: UserDefaults { UserDefaults(suiteName: appGroup) ?? .standard }
    static var files: FileStore { FileStore.appGroup(appGroup) }

    static let doneHomeworkKey = "doneHomework"
    static let pendingRouteKey = "pendingRoute"

    static var doneHomework: Set<String> {
        get { Set(defaults.stringArray(forKey: doneHomeworkKey) ?? []) }
        set { defaults.set(Array(newValue).sorted(), forKey: doneHomeworkKey) }
    }

    static func toggleHomework(_ id: String) {
        var s = doneHomework
        if s.contains(id) { s.remove(id) } else { s.insert(id) }
        doneHomework = s
    }

    static func widgetSnapshot() -> WidgetSnapshot? {
        guard var w = files.load(WidgetSnapshot.self, from: WidgetSnapshot.fileName) else { return nil }
        let done = doneHomework
        w.homework = w.homework.map { var h = $0; h.done = done.contains(h.id); return h }
        return w
    }
}
