import Foundation
@testable import KretaKit

final class TestClock: @unchecked Sendable {
    private let lock = NSLock()
    private var t: Date
    init(_ t: Date) { self.t = t }
    var now: Date { lock.lock(); defer { lock.unlock() }; return t }
    func advance(_ s: TimeInterval) { lock.lock(); t = t.addingTimeInterval(s); lock.unlock() }
}

enum Fixture {
    static func data(_ name: String) -> Data {
        let url = Bundle.module.url(forResource: name, withExtension: nil, subdirectory: "Fixtures")
            ?? Bundle.module.url(forResource: (name as NSString).deletingPathExtension, withExtension: (name as NSString).pathExtension)!
        return try! Data(contentsOf: url)
    }
}

/// An in-process fake of idp.e-kreta.hu + the ellenőrző API with rotating refresh tokens.
final class FakeKreta: HTTPTransport, @unchecked Sendable {
    let lock = NSLock()
    let clock: TestClock
    var password = "helyes-jelszo"
    var username = "72345678901"
    var institute = "demo-iskola"
    var tokenLifetime = 1800

    // state
    var loggedInSession = false
    var validRefreshTokens: Set<String> = []
    var validAccessTokens: [String: Date] = [:]
    var issued = 0
    var refreshDelay: UInt64 = 0
    var failRefreshWith: Int? = nil          // force HTTP status on refresh
    var refreshNetworkError = false
    var apiReturns401Once = false
    var loginReturnsLoginPageRedirect = false

    // counters
    var loginPosts = 0
    var refreshCalls = 0
    var tokenExchanges = 0
    var apiCalls: [String] = []
    var lastLoginForm: [String: String] = [:]

    init(clock: TestClock) { self.clock = clock }

    func resetCookies() async { lock.withLock { loggedInSession = false } }

    private func issueTokens() -> Data {
        issued += 1
        let at = "access-\(issued)", rt = "refresh-\(issued)"
        validAccessTokens[at] = clock.now.addingTimeInterval(TimeInterval(tokenLifetime))
        validRefreshTokens.insert(rt)
        return #"{"access_token":"\#(at)","refresh_token":"\#(rt)","id_token":"id-\#(issued)","expires_in":\#(tokenLifetime),"token_type":"Bearer","scope":"openid"}"#.data(using: .utf8)!
    }

    func send(_ request: HTTPRequest) async throws -> HTTPResponse {
        if request.url.path == "/connect/token", refreshDelay > 0 { try await Task.sleep(nanoseconds: refreshDelay) }
        return try lock.withLock { try handle(request) }
    }

    private func handle(_ request: HTTPRequest) throws -> HTTPResponse {
        let host = request.url.host ?? ""
        let path = request.url.path
        let form = request.body.map { FormEncoding.decode(String(decoding: $0, as: UTF8.self)) } ?? [:]

        if host == "idp.e-kreta.hu" {
            switch (request.method, path) {
            case ("GET", "/Account/Login"):
                return HTTPResponse(status: 200, body: Fixture.data("LoginPage.html"))
            case ("POST", "/account/login"):
                loginPosts += 1
                lastLoginForm = form
                if loginReturnsLoginPageRedirect { return HTTPResponse(status: 302, headers: ["Location": "/Account/Login?ReturnUrl=x"]) }
                guard form["__RequestVerificationToken"] == "CfDJ8FAKE-anti-forgery_token123" else { return HTTPResponse(status: 400) }
                if form["UserName"] == username && form["Password"] == password && form["InstituteCode"] == institute {
                    loggedInSession = true
                    return HTTPResponse(status: 302, headers: ["Location": form["ReturnUrl"] ?? "/"])
                }
                return HTTPResponse(status: 200, body: Data("<div class=\"validation-summary-errors\">Hibás felhasználónév vagy jelszó</div>".utf8))
            case ("GET", "/connect/authorize/callback"):
                let q = FormEncoding.decode(request.url.query ?? "")
                guard loggedInSession else { return HTTPResponse(status: 302, headers: ["Location": "/Account/Login?ReturnUrl=x"]) }
                return HTTPResponse(status: 302, headers: ["Location": "\(IDPClient.redirectURI)?code=AUTHCODE&scope=openid&state=\(q["state"] ?? "")"])
            case ("POST", "/connect/token"):
                if form["grant_type"] == "authorization_code" {
                    tokenExchanges += 1
                    guard form["code"] == "AUTHCODE", form["code_verifier"]?.isEmpty == false, form["client_id"] == IDPClient.clientId else {
                        return HTTPResponse(status: 400, body: Data(#"{"error":"invalid_grant"}"#.utf8))
                    }
                    return HTTPResponse(status: 200, body: issueTokens())
                }
                if form["grant_type"] == "refresh_token" {
                    refreshCalls += 1
                    if refreshNetworkError { throw URLError(.timedOut) }
                    if let s = failRefreshWith { return HTTPResponse(status: s, body: Data(#"{"error":"invalid_grant"}"#.utf8)) }
                    guard let rt = form["refresh_token"], validRefreshTokens.contains(rt) else {
                        return HTTPResponse(status: 400, body: Data(#"{"error":"invalid_grant"}"#.utf8))
                    }
                    validRefreshTokens.remove(rt) // rotation: single use
                    return HTTPResponse(status: 200, body: issueTokens())
                }
                return HTTPResponse(status: 400)
            default:
                return HTTPResponse(status: 404)
            }
        }

        // API
        let auth = request.headers["Authorization"] ?? ""
        let token = auth.replacingOccurrences(of: "Bearer ", with: "")
        apiCalls.append(path)
        if apiReturns401Once { apiReturns401Once = false; return HTTPResponse(status: 401) }
        guard let exp = validAccessTokens[token], exp > clock.now else { return HTTPResponse(status: 401) }
        let name: String
        switch path {
        case let p where p.hasSuffix("/TanuloAdatlap"): name = "TanuloAdatlap.json"
        case let p where p.hasSuffix("/OsztalyAtlagok"): name = "OsztalyAtlagok.json"
        case let p where p.hasSuffix("/Ertekelesek"): name = "Ertekelesek.json"
        case let p where p.hasSuffix("/OrarendElemek"): name = "OrarendElemek.json"
        case let p where p.hasSuffix("/BejelentettSzamonkeresek"): name = "BejelentettSzamonkeresek.json"
        case let p where p.hasSuffix("/HaziFeladatok"): name = "HaziFeladatok.json"
        case let p where p.hasSuffix("/Mulasztasok"): name = "Mulasztasok.json"
        case let p where p.hasSuffix("/Feljegyzesek"): name = "Feljegyzesek.json"
        case let p where p.hasSuffix("/OsztalyCsoportok"): name = "OsztalyCsoportok.json"
        case let p where p.hasSuffix("/TanevRendjeElemek"): name = "TanevRendjeElemek.json"
        case let p where p.hasSuffix("/postaladaelemek/sajat"): name = "postaladaelemek.json"
        case let p where p.hasSuffix("/postaladaelemek/9001"): name = "postaladaelem_9001.json"
        default: return HTTPResponse(status: 404)
        }
        return HTTPResponse(status: 200, body: Fixture.data(name))
    }
}

struct Harness {
    let clock: TestClock
    let server: FakeKreta
    let store: InMemoryCredentialStore
    let auth: AuthManager
    let api: KretaAPI
    let creds: Credentials

    init(start: Date = KretaDate.make(2026, 12, 9, 10, 0)) {
        clock = TestClock(start)
        server = FakeKreta(clock: clock)
        store = InMemoryCredentialStore()
        let c = clock
        let idp = IDPClient(transport: server, log: DebugLog(), now: { c.now }, pkceFactory: { PKCE(verifier: "test-verifier-0123456789-abcdefghijklmnop") })
        auth = AuthManager(accountId: "acc", store: store, idp: idp, log: DebugLog(), now: { c.now })
        api = KretaAPI(auth: auth, transport: server, instituteCode: "demo-iskola", log: DebugLog())
        creds = Credentials(instituteCode: "demo-iskola", username: "72345678901", password: "helyes-jelszo")
    }
}
