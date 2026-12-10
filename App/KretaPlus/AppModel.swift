import SwiftUI
import KretaKit
import WidgetKit

/// Time source. Demo/UI tests can pin "now" with `-demoNow 2026-12-09T10:12`.
struct AppClock {
    var fixed: Date?
    var now: Date { fixed ?? Date() }

    static func fromLaunchArguments() -> AppClock {
        let args = ProcessInfo.processInfo.arguments
        if let i = args.firstIndex(of: "-demoNow"), i + 1 < args.count, let d = KretaDate.parse(args[i + 1]) {
            return AppClock(fixed: d)
        }
        return AppClock(fixed: nil)
    }
}

enum AppTab: String, Hashable { case today, grades, tests, inbox, more }

struct TestAttachment: Codable, Hashable {
    var note: String = ""
    var photoFiles: [String] = []
}

/// Per-account local state (never sent anywhere).
struct LocalState: Codable {
    var lastOpened: Date?
    var revealedGrades: Set<String> = []
    var testAttachments: [String: TestAttachment] = [:]
    var notifiedGradeIds: Set<String> = []
    var notifiedTestIds: Set<String> = []
    var notifiedCancelIds: Set<String> = []
}

@MainActor
@Observable
final class AppModel {
    enum Phase: Equatable { case loading, login, ready }

    var phase: Phase = .loading
    var accounts: [AccountInfo] = []
    var currentAccountId: String?
    var snapshot: Snapshot?
    var status = SyncStatus()
    var syncing = false
    var lastOutcome: SyncOutcome?
    var local = LocalState()
    var clock = AppClock.fromLaunchArguments()
    var selectedTab: AppTab = .today
    var showWrapped = false
    var wrappedEdition: WrappedEdition?
    var showLoginSheet = false
    var loginPrefill: Credentials?
    /// Grades newer than the previous app open, frozen for this session.
    var newSince: Date?
    var doneHomework: Set<String> = Shared.doneHomework

    let isUITest = ProcessInfo.processInfo.arguments.contains("-uitest")
    private let store: CredentialStore = KeychainCredentialStore()
    private let transport = URLSessionTransport()
    private var engines: [String: (auth: AuthManager, sync: SyncEngine)] = [:]
    private let files = Shared.files
    private let accountsKey = "accounts.v1"
    private let currentKey = "currentAccount.v1"

    var now: Date { clock.now }
    var currentAccount: AccountInfo? { accounts.first { $0.id == currentAccountId } }
    var isDemo: Bool { currentAccount?.isDemo ?? false }

    // MARK: Bootstrap

    func bootstrap() {
        Task { await DebugLog.shared.configure(fileURL: files.url("debug-log.json")) }
        if let data = Shared.defaults.data(forKey: accountsKey), let list = try? JSONDecoder().decode([AccountInfo].self, from: data) {
            accounts = list
        }
        currentAccountId = Shared.defaults.string(forKey: currentKey) ?? accounts.first?.id
        if ProcessInfo.processInfo.arguments.contains("-loginScreen") { phase = .login; return }   // UI tests
        // UI tests open straight into a tab (`-startTab grades`), so they never query the tab bar.
        let args = ProcessInfo.processInfo.arguments
        if let i = args.firstIndex(of: "-startTab"), i + 1 < args.count, let t = AppTab(rawValue: args[i + 1]) { selectedTab = t }
        if ProcessInfo.processInfo.arguments.contains("-demo") {
            startDemo()
            return
        }
        guard let id = currentAccountId, accounts.contains(where: { $0.id == id }) else { phase = .login; return }
        loadCached(id)
        phase = .ready
    }

    private func loadCached(_ id: String) {
        snapshot = files.load(Snapshot.self, from: "snapshot-\(id).json")
        status = files.load(SyncStatus.self, from: "status-\(id).json") ?? SyncStatus()
        local = files.load(LocalState.self, from: "local-\(id).json") ?? LocalState()
        newSince = local.lastOpened
        if accounts.first(where: { $0.id == id })?.isDemo == true { regenerateDemo() }
    }

    private func persist() {
        guard let id = currentAccountId else { return }
        if let snapshot, !isDemo { files.save(snapshot, as: "snapshot-\(id).json") }
        files.save(status, as: "status-\(id).json")
        files.save(local, as: "local-\(id).json")
        if let data = try? JSONEncoder().encode(accounts) { Shared.defaults.set(data, forKey: accountsKey) }
        Shared.defaults.set(currentAccountId, forKey: currentKey)
    }

    // MARK: Demo

    func startDemo() {
        let demo = AccountInfo(id: DemoData.accountId, displayName: "Fazekas Lili (demó)", instituteCode: DemoData.instituteCode,
                               schoolName: "Gesztenyés Gimnázium", isDemo: true)
        if !accounts.contains(where: { $0.id == demo.id }) { accounts.append(demo) }
        currentAccountId = demo.id
        local = files.load(LocalState.self, from: "local-\(demo.id).json") ?? LocalState()
        if isUITest { local = LocalState() }
        // In demo the "previous open" was yesterday, so the three fresh grades show up as new.
        newSince = now.addingTimeInterval(-20 * 3600)
        regenerateDemo()
        status = SyncStatus(lastSuccess: now.addingTimeInterval(-4 * 60), lastAttempt: now.addingTimeInterval(-4 * 60))
        phase = .ready
        persist()
        afterDataChange()
    }

    private func regenerateDemo() {
        snapshot = DemoData.snapshot(now: now)
    }

    // MARK: Login

    func signIn(institute: Institute, username: String, password: String) async throws {
        let creds = Credentials(instituteCode: institute.code, username: username.trimmingCharacters(in: .whitespaces), password: password)
        let id = AccountInfo.id(instituteCode: creds.instituteCode, username: creds.username)
        let auth = AuthManager(accountId: id, store: store, idp: IDPClient(transport: transport))
        try await auth.signIn(creds)
        await finishSignIn(id: id, username: creds.username, institute: institute)
    }

    /// Login finished on KRÉTA's own page (WebLoginView): exchange the code, store the tokens.
    /// No password is kept, so when the refresh token dies the user logs in on the page again.
    func completeWebLogin(institute: Institute, typedUsername: String, code: String, pkce: PKCE) async throws {
        let idp = IDPClient(transport: transport)
        let tokens = try await idp.exchange(code: code, verifier: pkce.verifier)
        let typed = typedUsername.trimmingCharacters(in: .whitespaces)
        let username = tokens.kretaUserName ?? (typed.isEmpty ? "fiók" : typed)
        var inst = institute
        if let fromToken = tokens.kretaInstituteCode, fromToken != inst.code {
            await DebugLog.shared.add(.auth, "Intézmény a tokenből", "\(inst.code) → \(fromToken)")
            inst = Institute(code: fromToken, name: inst.name == inst.code ? fromToken : inst.name, city: inst.city)
        }
        let id = AccountInfo.id(instituteCode: inst.code, username: username)
        let auth = AuthManager(accountId: id, store: store, idp: idp)
        try await auth.signIn(tokens: tokens, instituteCode: inst.code, username: username)
        await finishSignIn(id: id, username: username, institute: inst)
    }

    private func finishSignIn(id: String, username: String, institute: Institute) async {
        let info = AccountInfo(id: id, displayName: username, instituteCode: institute.code, schoolName: institute.name, isDemo: false)
        accounts.removeAll { $0.id == id }
        accounts.append(info)
        currentAccountId = id
        engines[id] = nil
        loadCached(id)
        phase = .ready
        showLoginSheet = false
        persist()
        await sync(reason: "bejelentkezés")
    }

    func savedCredentials(for id: String) -> Credentials? { try? store.loadCredentials(account: id) }

    private func engine(for id: String) -> (auth: AuthManager, sync: SyncEngine)? {
        if let e = engines[id] { return e }
        guard let creds = try? store.loadCredentials(account: id) else { return nil }
        let auth = AuthManager(accountId: id, store: store, idp: IDPClient(transport: transport))
        let api = KretaAPI(auth: auth, transport: transport, instituteCode: creds.instituteCode)
        let e = (auth, SyncEngine(api: api, auth: auth, status: status))
        engines[id] = e
        return e
    }

    // MARK: Sync

    private var lastSyncReason: String?
    private var lastSyncStart: Date?

    /// Called on launch, on every foreground and on pull-to-refresh.
    func sync(reason: String) async {
        guard let id = currentAccountId, !syncing else { return }
        // Launch and the first "became active" arrive together; one sync is enough.
        if reason == lastSyncReason, let t = lastSyncStart, Date().timeIntervalSince(t) < 10 { return }
        lastSyncReason = reason; lastSyncStart = Date()
        syncing = true
        defer { syncing = false }
        await DebugLog.shared.add(.sync, "Szinkron kérés: \(reason)")

        if isDemo {
            try? await Task.sleep(nanoseconds: isUITest ? 0 : 600_000_000)
            regenerateDemo()
            status.lastSuccess = now; status.lastAttempt = now; status.lastError = nil; status.consecutiveFailures = 0
            lastOutcome = .success(partial: [])
            persist(); afterDataChange()
            return
        }

        guard let e = engine(for: id) else {
            loginPrefill = nil
            phase = .login
            return
        }
        let before = snapshot
        let (snap, outcome) = await e.sync.sync(cached: snapshot)
        status = await e.sync.status
        lastOutcome = outcome
        if let snap { snapshot = snap }
        switch outcome {
        case .needsLogin:
            loginPrefill = savedCredentials(for: id)
            showLoginSheet = true
        case .success:
            if let before, let snap { Notifier.notifyChanges(old: before, new: snap, local: &local, now: now) }
            else if let snap { Notifier.markAllSeen(snap, local: &local) }
        case .failed: break
        }
        persist()
        afterDataChange()
    }

    /// Background refresh entry point (best-effort).
    func backgroundRefresh() async {
        await sync(reason: "háttérfrissítés")
    }

    func afterDataChange() {
        guard let snapshot else { return }
        let w = WidgetSnapshot.make(from: snapshot, doneHomework: doneHomework, lastSync: status.lastSuccess, now: now)
        files.save(w, as: WidgetSnapshot.fileName)
        WidgetCenter.shared.reloadAllTimelines()
        LiveActivityManager.shared.update(snapshot: snapshot, now: now, studentName: snapshot.student.firstName)
        Notifier.scheduleMorningBrief(snapshot: snapshot, now: now)
    }

    // MARK: Lifecycle

    func didBecomeActive() {
        if let route = Shared.defaults.string(forKey: Shared.pendingRouteKey) {
            Shared.defaults.removeObject(forKey: Shared.pendingRouteKey)
            if route == "today" { selectedTab = .today }
        }
        doneHomework = Shared.doneHomework
        Task { await sync(reason: "megnyitás") }
    }

    func didEnterBackground() {
        if !isDemo { local.lastOpened = now }
        persist()
    }

    // MARK: Accounts

    func switchAccount(_ id: String) {
        guard id != currentAccountId else { return }
        persist()
        currentAccountId = id
        if accounts.first(where: { $0.id == id })?.isDemo == true { startDemo(); return }
        loadCached(id)
        persist()
        afterDataChange()
        Task { await sync(reason: "fiókváltás") }
    }

    func removeAccount(_ id: String) {
        if let e = engines[id] { Task { await e.auth.signOut() } } else { try? store.deleteAll(account: id) }
        engines[id] = nil
        accounts.removeAll { $0.id == id }
        for f in ["snapshot", "status", "local"] { files.remove("\(f)-\(id).json") }
        if currentAccountId == id {
            currentAccountId = accounts.first?.id
            if let next = currentAccountId { loadCached(next) } else { snapshot = nil; phase = .login }
        }
        persist()
    }

    // MARK: Local actions

    func toggleHomework(_ id: String) {
        Shared.toggleHomework(id)
        doneHomework = Shared.doneHomework
        afterDataChange()
    }

    func reveal(_ gradeId: String) {
        local.revealedGrades.insert(gradeId)
        persist()
    }

    func isNew(_ g: Grade) -> Bool {
        guard let since = newSince else { return false }
        return g.recordedAt > since
    }

    func isHidden(_ g: Grade) -> Bool { isNew(g) && !local.revealedGrades.contains(g.id) && UserDefaults.standard.bool(forKey: "gradeReveal", default: true) }

    func attachment(for testId: String) -> TestAttachment { local.testAttachments[testId] ?? TestAttachment() }

    func setAttachment(_ a: TestAttachment, for testId: String) {
        local.testAttachments[testId] = a
        persist()
    }

    /// Message bodies are not in the list endpoint; fetch on open.
    func loadMessage(_ m: Message) async -> Message {
        if m.body != nil || isDemo { return m }
        guard let id = currentAccountId, let e = engine(for: id), let full = await e.sync.loadMessage(id: m.id) else { return m }
        if let i = snapshot?.messages.firstIndex(where: { $0.id == m.id }) {
            snapshot?.messages[i].body = full.body
            snapshot?.messages[i].isRead = true
            persist()
        }
        return full
    }

    /// Which on-screen element the Wrapped story zooms out of (matched transition source id).
    var wrappedSource = "teaser"

    /// Built once when the story opens (not on every body evaluation).
    var wrappedReport: WrappedReport?

    func openWrapped(_ edition: WrappedEdition, source: String = "teaser") {
        guard let snap = snapshot else { return }
        wrappedSource = source
        wrappedEdition = edition
        wrappedReport = WrappedEngine.build(snap, edition: edition, now: now)
        showWrapped = true
    }
}

extension UserDefaults {
    func bool(forKey key: String, default def: Bool) -> Bool { object(forKey: key) == nil ? def : bool(forKey: key) }
}
