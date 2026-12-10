import Foundation

public struct Credentials: Codable, Sendable, Equatable {
    public var instituteCode: String
    public var username: String
    public var password: String

    public init(instituteCode: String, username: String, password: String) {
        self.instituteCode = instituteCode; self.username = username; self.password = password
    }
}

public struct TokenSet: Codable, Sendable, Equatable {
    public var accessToken: String
    public var refreshToken: String
    public var idToken: String?
    public var expiresAt: Date
    public var obtainedAt: Date

    public init(accessToken: String, refreshToken: String, idToken: String?, expiresAt: Date, obtainedAt: Date) {
        self.accessToken = accessToken; self.refreshToken = refreshToken; self.idToken = idToken
        self.expiresAt = expiresAt; self.obtainedAt = obtainedAt
    }

    /// Refresh when less than `margin` seconds are left (Firka uses 60 s; we use 120 s).
    public func needsRefresh(now: Date, margin: TimeInterval = 120) -> Bool {
        expiresAt.timeIntervalSince(now) < margin
    }
}

public enum AuthError: Error, Equatable, Sendable, CustomStringConvertible {
    /// The IdP rejected the username/password. Only this one sends the user to the login screen.
    case invalidCredentials
    /// Refresh token rejected (invalid_grant). Recoverable by silent re-login.
    case refreshRejected(String)
    case noCredentials
    case network(String)
    case server(Int, String)
    case protocolError(String)
    /// The background login could not finish (not a rejected password): the user has to log in on KRÉTA's own page.
    case interactiveLoginRequired(String)

    public var description: String {
        switch self {
        case .invalidCredentials: return "A KRÉTA elutasította a felhasználónevet vagy a jelszót."
        case .refreshRejected(let m): return "A frissítő token lejárt vagy érvénytelen (\(m))."
        case .noCredentials: return "Nincs elmentett belépési adat."
        case .network(let m): return "Hálózati hiba: \(m)"
        case .server(let c, let m): return "A KRÉTA szerver hibát adott (\(c)): \(m)"
        case .protocolError(let m): return "Váratlan válasz a KRÉTA-tól: \(m)"
        case .interactiveLoginRequired(let m): return "Újra be kell lépni a KRÉTA oldalán (\(m))."
        }
    }

    /// Errors that a silent re-login can fix.
    public var isRecoverableByRelogin: Bool {
        switch self {
        case .refreshRejected, .protocolError: return true
        case .server(let c, _): return c == 400 || c == 401 || c == 403
        default: return false
        }
    }

    static func from(_ error: Error) -> AuthError {
        if let a = error as? AuthError { return a }
        return .network(String(describing: error))
    }
}

/// Where secrets live. Production: Keychain. Tests: in-memory.
/// Every write must be atomic and durable before the call returns.
public protocol CredentialStore: Sendable {
    func loadCredentials(account: String) throws -> Credentials?
    func saveCredentials(_ c: Credentials, account: String) throws
    func loadTokens(account: String) throws -> TokenSet?
    func saveTokens(_ t: TokenSet, account: String) throws
    func deleteTokens(account: String) throws
    func deleteAll(account: String) throws
}

public final class InMemoryCredentialStore: CredentialStore, @unchecked Sendable {
    private let lock = NSLock()
    private var creds: [String: Credentials] = [:]
    private var tokens: [String: TokenSet] = [:]
    /// Ordered record of writes, so tests can assert "persisted before used".
    public private(set) var tokenWrites: [TokenSet] = []

    public init() {}

    public func loadCredentials(account: String) throws -> Credentials? { lock.lock(); defer { lock.unlock() }; return creds[account] }
    public func saveCredentials(_ c: Credentials, account: String) throws { lock.lock(); creds[account] = c; lock.unlock() }
    public func loadTokens(account: String) throws -> TokenSet? { lock.lock(); defer { lock.unlock() }; return tokens[account] }
    public func saveTokens(_ t: TokenSet, account: String) throws { lock.lock(); tokens[account] = t; tokenWrites.append(t); lock.unlock() }
    public func deleteTokens(account: String) throws { lock.lock(); tokens[account] = nil; lock.unlock() }
    public func deleteAll(account: String) throws { lock.lock(); tokens[account] = nil; creds[account] = nil; lock.unlock() }
}

#if canImport(Security)
import Security

/// Keychain-backed store. Items are `kSecClassGenericPassword`, accessible after first unlock
/// (so background refresh works), never synced to iCloud. A token write is a single
/// SecItemUpdate/SecItemAdd of one JSON blob, so access + refresh token change atomically.
public final class KeychainCredentialStore: CredentialStore, @unchecked Sendable {
    private let service: String
    public init(service: String = "hu.kretaplus.credentials") { self.service = service }

    private func key(_ account: String, _ kind: String) -> String { "\(account).\(kind)" }

    private func read(_ account: String) throws -> Data? {
        let q: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service,
                                kSecAttrAccount as String: account, kSecReturnData as String: true,
                                kSecMatchLimit as String: kSecMatchLimitOne]
        var out: CFTypeRef?
        let status = SecItemCopyMatching(q as CFDictionary, &out)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess else { throw AuthError.protocolError("Keychain olvasási hiba \(status)") }
        return out as? Data
    }

    private func write(_ data: Data, _ account: String) throws {
        let q: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service,
                                kSecAttrAccount as String: account]
        let attrs: [String: Any] = [kSecValueData as String: data,
                                    kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly]
        var status = SecItemUpdate(q as CFDictionary, attrs as CFDictionary)
        if status == errSecItemNotFound {
            var add = q; attrs.forEach { add[$0.key] = $0.value }
            status = SecItemAdd(add as CFDictionary, nil)
        }
        guard status == errSecSuccess else { throw AuthError.protocolError("Keychain írási hiba \(status)") }
    }

    private func delete(_ account: String) {
        let q: [String: Any] = [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service,
                                kSecAttrAccount as String: account]
        SecItemDelete(q as CFDictionary)
    }

    public func loadCredentials(account: String) throws -> Credentials? {
        try read(key(account, "credentials")).flatMap { try? JSONDecoder().decode(Credentials.self, from: $0) }
    }
    public func saveCredentials(_ c: Credentials, account: String) throws {
        try write(JSONEncoder().encode(c), key(account, "credentials"))
    }
    public func loadTokens(account: String) throws -> TokenSet? {
        try read(key(account, "tokens")).flatMap { try? JSONDecoder().decode(TokenSet.self, from: $0) }
    }
    public func saveTokens(_ t: TokenSet, account: String) throws {
        try write(JSONEncoder().encode(t), key(account, "tokens"))
    }
    public func deleteTokens(account: String) throws { delete(key(account, "tokens")) }
    public func deleteAll(account: String) throws { delete(key(account, "tokens")); delete(key(account, "credentials")) }
}
#endif
