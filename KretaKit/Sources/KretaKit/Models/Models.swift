import Foundation

// Clean domain models. They are Codable for the offline cache and the
// widget snapshot; KRÉTA's own JSON is decoded by the DTOs in DTO.swift.

public struct Subject: Codable, Hashable, Sendable, Identifiable {
    public var id: String
    /// Display name, e.g. "Matematika"
    public var name: String
    /// KRÉTA category key, e.g. "matematika"
    public var category: String

    public init(id: String, name: String, category: String) {
        self.id = id; self.name = name; self.category = category
    }

    /// Key used to group grades/lessons of the same subject.
    public var key: String { name.folded }
}

public enum GradeType: String, Codable, Sendable {
    case midYear      // évközi
    case quarter      // negyedéves
    case halfYear     // félévi
    case endOfYear    // év végi
    case other
}

public struct Grade: Codable, Hashable, Sendable, Identifiable {
    public var id: String
    /// When the grade was given (KeszitesDatuma)
    public var date: Date
    /// When it was entered into the system (RogzitesDatuma)
    public var recordedAt: Date
    public var seenAt: Date?
    public var subject: Subject
    public var topic: String?
    /// e.g. "Írásbeli témazáró dolgozat"
    public var mode: String?
    public var type: GradeType
    /// 1…5 for normal grades, nil for text-only evaluations
    public var value: Int?
    public var textValue: String
    public var weightPercent: Int
    public var teacher: String

    public init(id: String, date: Date, recordedAt: Date, seenAt: Date? = nil, subject: Subject, topic: String?, mode: String?,
                type: GradeType, value: Int?, textValue: String, weightPercent: Int, teacher: String) {
        self.id = id; self.date = date; self.recordedAt = recordedAt; self.seenAt = seenAt; self.subject = subject
        self.topic = topic; self.mode = mode; self.type = type; self.value = value; self.textValue = textValue
        self.weightPercent = weightPercent; self.teacher = teacher
    }

    public var countsInAverage: Bool { type == .midYear && value != nil && weightPercent > 0 }
}

public enum LessonState: String, Codable, Sendable {
    case normal, cancelled
}

public struct Lesson: Codable, Hashable, Sendable, Identifiable {
    public var id: String
    public var date: Date
    public var start: Date
    public var end: Date
    public var subject: Subject?
    public var name: String
    public var number: Int?
    public var teacher: String
    public var substituteTeacher: String?
    public var room: String
    public var topic: String?
    public var state: LessonState
    public var announcedTestId: String?
    public var homeworkId: String?
    /// "Jelen", "Hianyzas", "Keses" when the lesson was registered
    public var presence: String?

    public init(id: String, date: Date, start: Date, end: Date, subject: Subject?, name: String, number: Int?, teacher: String,
                substituteTeacher: String?, room: String, topic: String?, state: LessonState, announcedTestId: String? = nil,
                homeworkId: String? = nil, presence: String? = nil) {
        self.id = id; self.date = date; self.start = start; self.end = end; self.subject = subject; self.name = name
        self.number = number; self.teacher = teacher; self.substituteTeacher = substituteTeacher; self.room = room
        self.topic = topic; self.state = state; self.announcedTestId = announcedTestId; self.homeworkId = homeworkId
        self.presence = presence
    }

    public var isCancelled: Bool { state == .cancelled }
    public var isSubstituted: Bool { !(substituteTeacher ?? "").isEmpty }
    public var displayName: String { subject?.name ?? name }
}

public struct AnnouncedTest: Codable, Hashable, Sendable, Identifiable {
    public var id: String
    public var date: Date
    public var announcedAt: Date
    public var subject: Subject
    public var topic: String
    public var mode: String
    public var teacher: String
    public var lessonNumber: Int?

    public init(id: String, date: Date, announcedAt: Date, subject: Subject, topic: String, mode: String, teacher: String, lessonNumber: Int?) {
        self.id = id; self.date = date; self.announcedAt = announcedAt; self.subject = subject; self.topic = topic
        self.mode = mode; self.teacher = teacher; self.lessonNumber = lessonNumber
    }
}

public struct Homework: Codable, Hashable, Sendable, Identifiable {
    public var id: String
    public var subject: Subject
    public var teacher: String
    public var text: String
    public var postedAt: Date
    public var dueAt: Date

    public init(id: String, subject: Subject, teacher: String, text: String, postedAt: Date, dueAt: Date) {
        self.id = id; self.subject = subject; self.teacher = teacher; self.text = text; self.postedAt = postedAt; self.dueAt = dueAt
    }
}

public enum AbsenceKind: String, Codable, Sendable { case absence, late }
public enum Justification: String, Codable, Sendable { case justified, pending, unjustified }

public struct Absence: Codable, Hashable, Sendable, Identifiable {
    public var id: String
    public var subject: Subject?
    public var date: Date
    public var lessonStart: Date?
    public var lessonEnd: Date?
    public var lessonNumber: Int?
    public var kind: AbsenceKind
    public var justification: Justification
    public var justificationType: String?
    public var minutesLate: Int?
    public var teacher: String

    public init(id: String, subject: Subject?, date: Date, lessonStart: Date?, lessonEnd: Date?, lessonNumber: Int?, kind: AbsenceKind,
                justification: Justification, justificationType: String?, minutesLate: Int?, teacher: String) {
        self.id = id; self.subject = subject; self.date = date; self.lessonStart = lessonStart; self.lessonEnd = lessonEnd
        self.lessonNumber = lessonNumber; self.kind = kind; self.justification = justification
        self.justificationType = justificationType; self.minutesLate = minutesLate; self.teacher = teacher
    }
}

public struct Note: Codable, Hashable, Sendable, Identifiable {
    public var id: String
    public var title: String
    public var body: String
    public var date: Date
    public var teacher: String
    public var kind: String

    public init(id: String, title: String, body: String, date: Date, teacher: String, kind: String) {
        self.id = id; self.title = title; self.body = body; self.date = date; self.teacher = teacher; self.kind = kind
    }
}

public struct Message: Codable, Hashable, Sendable, Identifiable {
    public var id: String
    public var messageId: String
    public var isRead: Bool
    public var sender: String
    public var senderTitle: String?
    public var subject: String
    public var sentAt: Date
    public var body: String?
    public var attachmentNames: [String]

    public init(id: String, messageId: String, isRead: Bool, sender: String, senderTitle: String?, subject: String, sentAt: Date,
                body: String?, attachmentNames: [String]) {
        self.id = id; self.messageId = messageId; self.isRead = isRead; self.sender = sender; self.senderTitle = senderTitle
        self.subject = subject; self.sentAt = sentAt; self.body = body; self.attachmentNames = attachmentNames
    }
}

public enum CalendarDayKind: String, Codable, Sendable {
    case schoolDay, schoolBreak, noTeachingWorkday, firstDay, lastDay, semesterEnd, holiday, other
}

public struct SchoolCalendarDay: Codable, Hashable, Sendable, Identifiable {
    public var id: String
    public var date: Date
    public var kind: CalendarDayKind
    public var label: String

    public init(id: String, date: Date, kind: CalendarDayKind, label: String) {
        self.id = id; self.date = date; self.kind = kind; self.label = label
    }
}

public struct ClassAverage: Codable, Hashable, Sendable {
    public var subjectKey: String
    public var studentAverage: Double?
    public var classAverage: Double?

    public init(subjectKey: String, studentAverage: Double?, classAverage: Double?) {
        self.subjectKey = subjectKey; self.studentAverage = studentAverage; self.classAverage = classAverage
    }
}

public struct Student: Codable, Hashable, Sendable {
    public var name: String
    public var schoolName: String
    public var instituteCode: String
    public var className: String?
    /// oktatasiNevelesiFeladatUid needed for class averages
    public var educationTaskUid: String?

    public init(name: String, schoolName: String, instituteCode: String, className: String?, educationTaskUid: String? = nil) {
        self.name = name; self.schoolName = schoolName; self.instituteCode = instituteCode; self.className = className
        self.educationTaskUid = educationTaskUid
    }

    public var firstName: String {
        // Hungarian order: family name first.
        let parts = name.split(separator: " ")
        return parts.count > 1 ? String(parts[1]) : name
    }
}

public struct Institute: Codable, Hashable, Sendable, Identifiable {
    public var id: String { code }
    public var code: String
    public var name: String
    public var city: String

    public init(code: String, name: String, city: String) {
        self.code = code; self.name = name; self.city = city
    }
}

/// Everything we know about one account at one moment. Persisted as the offline cache.
public struct Snapshot: Codable, Sendable, Equatable {
    public var student: Student
    public var grades: [Grade]
    public var lessons: [Lesson]
    public var tests: [AnnouncedTest]
    public var homework: [Homework]
    public var absences: [Absence]
    public var notes: [Note]
    public var messages: [Message]
    public var calendar: [SchoolCalendarDay]
    public var classAverages: [ClassAverage]
    public var fetchedAt: Date

    public init(student: Student, grades: [Grade] = [], lessons: [Lesson] = [], tests: [AnnouncedTest] = [], homework: [Homework] = [],
                absences: [Absence] = [], notes: [Note] = [], messages: [Message] = [], calendar: [SchoolCalendarDay] = [],
                classAverages: [ClassAverage] = [], fetchedAt: Date) {
        self.student = student; self.grades = grades; self.lessons = lessons; self.tests = tests; self.homework = homework
        self.absences = absences; self.notes = notes; self.messages = messages; self.calendar = calendar
        self.classAverages = classAverages; self.fetchedAt = fetchedAt
    }

    /// Merge a freshly fetched window into the cache: items with the same id are replaced,
    /// lessons in the fetched date range are replaced wholesale (handles deletions).
    public func merging(_ fresh: Snapshot, lessonRange: ClosedRange<Date>?) -> Snapshot {
        var out = fresh
        func union<T: Identifiable>(_ old: [T], _ new: [T]) -> [T] where T.ID == String {
            let ids = Set(new.map(\.id))
            return old.filter { !ids.contains($0.id) } + new
        }
        if let r = lessonRange {
            out.lessons = lessons.filter { !r.contains($0.start) } + fresh.lessons
        } else {
            out.lessons = union(lessons, fresh.lessons)
        }
        out.lessons.sort { $0.start < $1.start }
        out.grades = union(grades, fresh.grades).sorted { $0.date > $1.date }
        out.tests = union(tests, fresh.tests).sorted { $0.date < $1.date }
        out.homework = union(homework, fresh.homework).sorted { $0.dueAt < $1.dueAt }
        out.absences = union(absences, fresh.absences).sorted { $0.date > $1.date }
        out.notes = union(notes, fresh.notes).sorted { $0.date > $1.date }
        // Keep previously downloaded message bodies.
        let oldBodies = Dictionary(messages.compactMap { m in m.body.map { (m.id, $0) } }, uniquingKeysWith: { a, _ in a })
        out.messages = union(messages, fresh.messages).map { m in
            var m = m; if m.body == nil { m.body = oldBodies[m.id] }; return m
        }.sorted { $0.sentAt > $1.sentAt }
        out.calendar = fresh.calendar.isEmpty ? calendar : fresh.calendar
        out.classAverages = fresh.classAverages.isEmpty ? classAverages : fresh.classAverages
        return out
    }
}
