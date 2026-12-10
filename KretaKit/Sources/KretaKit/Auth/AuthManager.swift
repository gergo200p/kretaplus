import Foundation

/// Owns the token lifecycle for one account. Guarantees:
/// 1. Every token set we receive is written to the store *before* it is used.
/// 2. Only one refresh/login runs at a time (single flight) — a rotated refresh token is
///    never used twice.
/// 3. A rejected refresh triggers a silent re-login with the stored credentials.
/// 4. `.invalidCredentials` is the only error that should send the user to the login screen.
public actor AuthManager {
    public let accountId: String
    private let store: CredentialStore
    private let idp: IDPClient
    private let log: DebugLog
    private let now: @Sendable () -> Date
    private var inFlight: Task<TokenSet, Error>?
    private var cached: TokenSet?

    public private(set) var lastRecovery: String?

    public init(accountId: String, store: CredentialStore, idp: IDPClient, log: DebugLog = .shared, now: @escaping @Sendable () -> Date = { Date() }) {
        self.accountId = accountId; self.store = store; self.idp = idp; self.log = log; self.now = now
    }

    public var instituteCode: String? { (try? store.loadCredentials(account: accountId))?.instituteCode }

    /// First login from the login screen. Saves credentials only if the IdP accepted them.
    public func signIn(_ c: Credentials) async throws {
        let tokens = try await idp.login(c)
        try store.saveCredentials(c, account: accountId)
        try persist(tokens)
        await log.add(.auth, "Bejelentkezés sikeres", "intézmény: \(c.instituteCode)")
    }

    /// Login finished on KRÉTA's own page: there is no password to keep, so only the institute
    /// and user name are stored (an empty password means "no silent re-login possible").
    public func signIn(tokens: TokenSet, instituteCode: String, username: String) async throws {
        try store.saveCredentials(Credentials(instituteCode: instituteCode, username: username, password: ""), account: accountId)
        try persist(tokens)
        await log.add(.auth, "Bejelentkezés sikeres (KRÉTA oldal)", "intézmény: \(instituteCode)")
    }

    public func signOut() {
        try? store.deleteAll(account: accountId)
        cached = nil
    }

    /// A valid access token, refreshing or re-logging in as needed.
    public func accessToken(forceRefresh: Bool = false) async throws -> String {
        if !forceRefresh, let t = currentTokens(), !t.needsRefresh(now: now()) { return t.accessToken }
        return try await renew(force: forceRefresh).accessToken
    }

    private func currentTokens() -> TokenSet? {
        if let cached { return cached }
        cached = try? store.loadTokens(account: accountId)
        return cached
    }

    private func persist(_ t: TokenSet) throws {
        // Write first, then cache. If the write fails we must not use a token we could lose.
        try store.saveTokens(t, account: accountId)
        cached = t
    }

    private func renew(force: Bool) async throws -> TokenSet {
        if let inFlight { return try await inFlight.value }
        let task = Task { try await self.performRenew(force: force) }
        inFlight = task
        defer { inFlight = nil }
        return try await task.value
    }

    private func performRenew(force: Bool) async throws -> TokenSet {
        guard let creds = try store.loadCredentials(account: accountId) else { throw AuthError.noCredentials }
        // Another caller may have refreshed while we waited.
        if !force, let t = currentTokens(), !t.needsRefresh(now: now()) { return t }

        if let t = currentTokens() {
            do {
                let fresh = try await idp.refresh(t, instituteCode: creds.instituteCode)
                try persist(fresh)
                await log.add(.auth, "Token frissítve", "lejár: \(KretaDate.iso(fresh.expiresAt))")
                return fresh
            } catch let e as AuthError where e.isRecoverableByRelogin {
                await log.add(.warning, "Token frissítés sikertelen — csendes újrabejelentkezés", e.description)
                lastRecovery = "refresh → relogin (\(e.description))"
            } catch let e as AuthError {
                // Network/server trouble: a re-login would fail the same way. Keep the old tokens.
                await log.add(.warning, "Token frissítés sikertelen", e.description)
                throw e
            }
        } else {
            await log.add(.auth, "Nincs token — bejelentkezés a mentett adatokkal")
        }

        guard !creds.password.isEmpty else {
            await log.add(.warning, "Nincs mentett jelszó a csendes újrabejelentkezéshez", "Belépés a KRÉTA oldalán kell.")
            throw AuthError.interactiveLoginRequired("lejárt a munkamenet")
        }
        do {
            let fresh = try await idp.login(creds)
            try persist(fresh)
            await log.add(.auth, "Csendes újrabejelentkezés sikeres")
            return fresh
        } catch AuthError.invalidCredentials {
            try? store.deleteTokens(account: accountId)
            cached = nil
            await log.add(.warning, "A jelszót elutasította a KRÉTA", "Új bejelentkezés kell.")
            throw AuthError.invalidCredentials
        } catch let e as AuthError where e.isRecoverableByRelogin {
            // The background login flow itself broke (KRÉTA changed something): ask for the hosted page.
            await log.add(.warning, "Csendes újrabejelentkezés nem sikerült", e.description)
            throw AuthError.interactiveLoginRequired(e.description)
        }
    }
}
