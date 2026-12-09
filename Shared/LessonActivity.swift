import Foundation
#if canImport(ActivityKit)
import ActivityKit

/// Live Activity: current lesson + time left, then the next one.
struct LessonActivityAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var title: String
        var room: String
        var start: Date
        var end: Date
        var colorKey: String
        var isBreak: Bool
        var nextTitle: String?
        var nextRoom: String?
        var nextStart: Date?
    }
    var studentName: String
}
#endif
