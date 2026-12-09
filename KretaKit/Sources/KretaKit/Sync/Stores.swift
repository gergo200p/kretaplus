import Foundation

/// JSON file store for snapshots/status in the App Group container (shared with the widget).
public struct FileStore: Sendable {
    public let directory: URL
    public init(directory: URL) {
        self.directory = directory
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
    }

    public static func appGroup(_ id: String) -> FileStore {
        let base = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: id)
            ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first!
        return FileStore(directory: base.appendingPathComponent("KretaPlus", isDirectory: true))
    }

    static let encoder: JSONEncoder = { let e = JSONEncoder(); e.dateEncodingStrategy = .secondsSince1970; return e }()
    static let decoder: JSONDecoder = { let d = JSONDecoder(); d.dateDecodingStrategy = .secondsSince1970; return d }()

    public func url(_ name: String) -> URL { directory.appendingPathComponent(name) }

    public func save<T: Encodable>(_ value: T, as name: String) {
        guard let data = try? Self.encoder.encode(value) else { return }
        try? data.write(to: url(name), options: [.atomic])
    }

    public func load<T: Decodable>(_ type: T.Type, from name: String) -> T? {
        guard let data = try? Data(contentsOf: url(name)) else { return nil }
        return try? Self.decoder.decode(T.self, from: data)
    }

    public func remove(_ name: String) { try? FileManager.default.removeItem(at: url(name)) }
}

#if !canImport(Darwin)
extension FileManager {
    func containerURL(forSecurityApplicationGroupIdentifier: String) -> URL? { nil }
}
#endif

public struct AccountInfo: Codable, Sendable, Hashable, Identifiable {
    public var id: String
    public var displayName: String
    public var instituteCode: String
    public var schoolName: String
    public var isDemo: Bool

    public init(id: String, displayName: String, instituteCode: String, schoolName: String, isDemo: Bool) {
        self.id = id; self.displayName = displayName; self.instituteCode = instituteCode; self.schoolName = schoolName; self.isDemo = isDemo
    }

    public static func id(instituteCode: String, username: String) -> String {
        SHA256Digest.hex(SHA256Digest.hash("\(instituteCode.lowercased())|\(username.lowercased())")).prefix(16).description
    }
}

/// Small snapshot for widgets, Live Activities and intents (keeps the widget extension light).
public struct WidgetSnapshot: Codable, Sendable, Equatable {
    public struct LessonLite: Codable, Sendable, Equatable, Hashable {
        public var id: String
        public var name: String
        public var room: String
        public var teacher: String
        public var start: Date
        public var end: Date
        public var number: Int?
        public var colorKey: String
        public var cancelled: Bool
        public var substituted: Bool

        public init(id: String, name: String, room: String, teacher: String, start: Date, end: Date, number: Int?,
                    colorKey: String, cancelled: Bool, substituted: Bool) {
            self.id = id; self.name = name; self.room = room; self.teacher = teacher; self.start = start; self.end = end
            self.number = number; self.colorKey = colorKey; self.cancelled = cancelled; self.substituted = substituted
        }
    }
    public struct HomeworkLite: Codable, Sendable, Equatable, Hashable {
        public var id: String
        public var subject: String
        public var text: String
        public var due: Date
        public var colorKey: String
        public var done: Bool

        public init(id: String, subject: String, text: String, due: Date, colorKey: String, done: Bool) {
            self.id = id; self.subject = subject; self.text = text; self.due = due; self.colorKey = colorKey; self.done = done
        }
    }
    public struct TestLite: Codable, Sendable, Equatable, Hashable {
        public var id: String
        public var subject: String
        public var topic: String
        public var date: Date
        public var colorKey: String

        public init(id: String, subject: String, topic: String, date: Date, colorKey: String) {
            self.id = id; self.subject = subject; self.topic = topic; self.date = date; self.colorKey = colorKey
        }
    }

    public var studentFirstName: String
    public var lessons: [LessonLite]
    public var homework: [HomeworkLite]
    public var tests: [TestLite]
    public var latestGrade: Int?
    public var latestGradeSubject: String?
    public var average: Double?
    public var lastSync: Date?
    public var generatedAt: Date

    public static let fileName = "widget.json"

    public init(studentFirstName: String, lessons: [LessonLite], homework: [HomeworkLite], tests: [TestLite], latestGrade: Int?,
                latestGradeSubject: String?, average: Double?, lastSync: Date?, generatedAt: Date) {
        self.studentFirstName = studentFirstName; self.lessons = lessons; self.homework = homework; self.tests = tests
        self.latestGrade = latestGrade; self.latestGradeSubject = latestGradeSubject; self.average = average
        self.lastSync = lastSync; self.generatedAt = generatedAt
    }

    public static func make(from s: Snapshot, doneHomework: Set<String>, lastSync: Date?, now: Date) -> WidgetSnapshot {
        let from = KretaDate.startOfDay(now), to = KretaDate.addDays(8, to: from)
        let lessons = s.lessons.filter { $0.start >= from && $0.start < to }.map {
            LessonLite(id: $0.id, name: $0.displayName, room: $0.room, teacher: $0.substituteTeacher ?? $0.teacher, start: $0.start,
                       end: $0.end, number: $0.number, colorKey: $0.subject?.key ?? $0.name.folded, cancelled: $0.isCancelled,
                       substituted: $0.isSubstituted)
        }
        let hw = s.homework.filter { $0.dueAt >= from && $0.dueAt < to }.sorted { $0.dueAt < $1.dueAt }.map {
            HomeworkLite(id: $0.id, subject: $0.subject.name, text: $0.text, due: $0.dueAt, colorKey: $0.subject.key, done: doneHomework.contains($0.id))
        }
        let tests = s.tests.filter { $0.date >= from }.sorted { $0.date < $1.date }.prefix(6).map {
            TestLite(id: $0.id, subject: $0.subject.name, topic: $0.topic, date: $0.date, colorKey: $0.subject.key)
        }
        let latest = s.grades.filter { $0.value != nil }.max { $0.recordedAt < $1.recordedAt }
        return WidgetSnapshot(studentFirstName: s.student.firstName, lessons: lessons, homework: hw, tests: Array(tests),
                              latestGrade: latest?.value, latestGradeSubject: latest?.subject.name,
                              average: Averages.overall(Averages.summaries(grades: s.grades)), lastSync: lastSync, generatedAt: now)
    }
}
