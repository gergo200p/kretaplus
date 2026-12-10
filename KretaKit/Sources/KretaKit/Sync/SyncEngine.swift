import Foundation

public struct SyncStatus: Codable, Sendable, Equatable {
    public var lastSuccess: Date?
    public var lastAttempt: Date?
    public var lastError: String?
    /// Endpoints that failed in the last otherwise-successful sync
    public var partialFailures: [String]
    public var consecutiveFailures: Int
    public var lastBackfill: Date?

    public init(lastSuccess: Date? = nil, lastAttempt: Date? = nil, lastError: String? = nil, partialFailures: [String] = [],
                consecutiveFailures: Int = 0, lastBackfill: Date? = nil) {
        self.lastSuccess = lastSuccess; self.lastAttempt = lastAttempt; self.lastError = lastError
        self.partialFailures = partialFailures; self.consecutiveFailures = consecutiveFailures; self.lastBackfill = lastBackfill
    }

    public static let staleAfter: TimeInterval = 6 * 3600

    public enum Health: Equatable, Sendable { case fresh, stale, failing, never }

    public func health(now: Date) -> Health {
        guard let s = lastSuccess else { return lastError == nil ? .never : .failing }
        if consecutiveFailures > 0 && lastError != nil { return .failing }
        return now.timeIntervalSince(s) > Self.staleAfter ? .stale : .fresh
    }

    /// „Utolsó szinkron: 12 perce”
    public func label(now: Date) -> String {
        guard let s = lastSuccess else { return "Még nem volt szinkron" }
        return "Szinkron: \(KretaDate.relativePast(from: s, now: now))"
    }
}

public enum SyncOutcome: Sendable, Equatable {
    case success(partial: [String])
    case failed(String)
    case needsLogin
}

/// Pulls everything for one account, merges into the cached snapshot and records status.
public actor SyncEngine {
    private let api: KretaAPI
    private let auth: AuthManager
    private let log: DebugLog
    private let now: @Sendable () -> Date
    public private(set) var status: SyncStatus
    private var running: Task<(Snapshot?, SyncOutcome), Never>?

    public init(api: KretaAPI, auth: AuthManager, status: SyncStatus = SyncStatus(), log: DebugLog = .shared,
                now: @escaping @Sendable () -> Date = { Date() }) {
        self.api = api; self.auth = auth; self.status = status; self.log = log; self.now = now
    }

    /// Coalesces concurrent calls (foreground + pull-to-refresh at the same time).
    public func sync(cached: Snapshot?) async -> (Snapshot?, SyncOutcome) {
        if let running { return await running.value }
        let t = Task { await self.perform(cached: cached) }
        running = t
        let r = await t.value
        running = nil
        return r
    }

    private func perform(cached: Snapshot?) async -> (Snapshot?, SyncOutcome) {
        let t = now()
        status.lastAttempt = t
        await log.add(.sync, "Szinkron indul")
        // Make sure auth is OK first: this is where refresh / silent re-login happens.
        do { _ = try await auth.accessToken() } catch {
            return fail(cached, error)
        }

        let year = BreakCountdown.schoolYear(containing: t)
        let needsBackfill = cached == nil || status.lastBackfill.map { t.timeIntervalSince($0) > 7 * 86400 } ?? true
        let lessonFrom = needsBackfill ? year.lowerBound : KretaDate.addDays(-14, to: KretaDate.startOfWeek(t))
        let lessonTo = KretaDate.addDays(20, to: KretaDate.startOfWeek(t))
        var failures: [String] = []
        let api = self.api

        let studentF = await fetch("Tanuló") { try await api.student() }
        guard let studentDTO = studentF.value else {
            return fail(cached, AuthError.protocolError("a tanulói adatlap nem érhető el (\(studentF.error ?? "?"))"))
        }
        let groupsF = await fetch("Osztályok") { try await api.classGroups() }
        let groups = groupsF.value ?? []
        let mainGroup = groups.first { ($0.Tipus ?? "").folded.contains("osztaly") && $0.IsAktiv != false } ?? groups.first
        let taskUid = mainGroup?.OktatasNevelesiFeladat?.Uid
        let student = Student(name: studentDTO.Nev ?? "Diák", schoolName: studentDTO.IntezmenyNev ?? "",
                              instituteCode: studentDTO.IntezmenyAzonosito ?? api.instituteCode,
                              className: mainGroup?.Nev, educationTaskUid: taskUid)

        async let gradesF = fetch("Jegyek") { try await api.grades() }
        async let lessonsF = fetch("Órarend") { try await api.timetable(from: lessonFrom, to: lessonTo) }
        async let testsF = fetch("Számonkérések") { try await api.tests(from: year.lowerBound) }
        async let homeworkF = fetch("Házi feladatok") { try await api.homework(from: KretaDate.addDays(-30, to: t)) }
        async let absencesF = fetch("Mulasztások") { try await api.absences() }
        async let notesF = fetch("Feljegyzések") { try await api.notes() }
        async let calendarF = fetch("Tanév rendje") { try await api.schoolCalendar() }
        async let messagesF = fetch("Üzenetek") { try await api.messages() }
        let averagesF: Fetched<[ClassAverage]> = taskUid == nil ? Fetched(value: [], failure: nil, error: nil)
            : await fetch("Osztályátlag") { try await api.classAverages(educationTaskUid: taskUid!) }
        let grades = await gradesF, lessons = await lessonsF, tests = await testsF, homework = await homeworkF
        let absences = await absencesF, notes = await notesF, calendar = await calendarF, messages = await messagesF
        for f in [groupsF.failure, grades.failure, lessons.failure, tests.failure, homework.failure, absences.failure,
                  notes.failure, calendar.failure, messages.failure, averagesF.failure].compactMap({ $0 }) {
            failures.append(f)
        }
        for (name, err) in [("Jegyek", grades.error), ("Órarend", lessons.error), ("Üzenetek", messages.error), ("Számonkérések", tests.error)] {
            if let err { await log.add(.warning, "\(name) lekérése sikertelen", err) }
        }

        let fresh = Snapshot(student: student, grades: grades.value ?? cached?.grades ?? [], lessons: lessons.value ?? [],
                             tests: tests.value ?? cached?.tests ?? [], homework: homework.value ?? [],
                             absences: absences.value ?? cached?.absences ?? [], notes: notes.value ?? cached?.notes ?? [],
                             messages: messages.value ?? [], calendar: calendar.value ?? [], classAverages: averagesF.value ?? [],
                             fetchedAt: t)
        let lessonsOK = !failures.contains("Órarend")
        let merged = cached.map { $0.merging(fresh, lessonRange: lessonsOK ? lessonFrom...lessonTo : nil) } ?? fresh
        if lessonsOK && needsBackfill { status.lastBackfill = t }

        // Core data missing entirely → count as failed sync, but still keep what we got.
        let core = ["Jegyek", "Órarend"]
        if failures.filter(core.contains).count == core.count {
            return fail(merged, AuthError.protocolError("jegyek és órarend sem jött le"))
        }
        status.lastSuccess = t
        status.lastError = failures.isEmpty ? nil : "Részleges: \(failures.joined(separator: ", "))"
        status.partialFailures = failures
        status.consecutiveFailures = 0
        await log.add(.sync, failures.isEmpty ? "Szinkron kész" : "Szinkron kész, hiányzik: \(failures.joined(separator: ", "))",
                      "\(merged.grades.count) jegy, \(merged.lessons.count) óra, \(merged.tests.count) számonkérés")
        return (merged, .success(partial: failures))
    }

    private func fail(_ snapshot: Snapshot?, _ error: Error) -> (Snapshot?, SyncOutcome) {
        status.consecutiveFailures += 1
        let auth = error as? AuthError
        let message = (auth?.description) ?? String(describing: error)
        status.lastError = message
        Task { await log.add(.warning, "Szinkron sikertelen", message) }
        if auth == .invalidCredentials || auth == .noCredentials { return (snapshot, .needsLogin) }
        if case .interactiveLoginRequired? = auth { return (snapshot, .needsLogin) }
        return (snapshot, .failed(message))
    }

    /// Loads the body of a single message on demand.
    public func loadMessage(id: String) async -> Message? { try? await api.message(id: id) }
}

struct Fetched<T: Sendable>: Sendable {
    var value: T?
    var failure: String?
    var error: String?
}

func fetch<T: Sendable>(_ name: String, _ op: @Sendable () async throws -> T) async -> Fetched<T> {
    do { return Fetched(value: try await op(), failure: nil, error: nil) } catch {
        return Fetched(value: nil, failure: name, error: String(describing: error))
    }
}
