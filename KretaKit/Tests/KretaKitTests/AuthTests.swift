import XCTest
@testable import KretaKit

final class AuthTests: XCTestCase {

    func testHeadlessLoginStoresCredentialsAndTokens() async throws {
        let h = Harness()
        try await h.auth.signIn(h.creds)
        XCTAssertEqual(h.server.loginPosts, 1)
        XCTAssertEqual(h.server.tokenExchanges, 1)
        XCTAssertEqual(h.server.lastLoginForm["loginType"], "InstituteLogin")
        XCTAssertEqual(h.server.lastLoginForm["IsTemporaryLogin"], "False")
        XCTAssertEqual(try h.store.loadCredentials(account: "acc"), h.creds)
        XCTAssertEqual(try h.store.loadTokens(account: "acc")?.accessToken, "access-1")
        let token = try await h.auth.accessToken()
        XCTAssertEqual(token, "access-1")
        XCTAssertEqual(h.server.refreshCalls, 0, "a fresh token must not be refreshed")
    }

    func testWrongPasswordOnFirstLoginIsRejectedAndNothingSaved() async throws {
        let h = Harness()
        var bad = h.creds; bad.password = "rossz"
        do { try await h.auth.signIn(bad); XCTFail("should throw") } catch let e as AuthError {
            XCTAssertEqual(e, .invalidCredentials)
        }
        XCTAssertNil(try h.store.loadCredentials(account: "acc"))
        XCTAssertNil(try h.store.loadTokens(account: "acc"))
    }

    // MARK: Expired token path

    func testExpiredAccessTokenIsRefreshedAndRotatedTokenPersisted() async throws {
        let h = Harness()
        try await h.auth.signIn(h.creds)
        h.clock.advance(1800 + 5) // access token expired

        let token = try await h.auth.accessToken()
        XCTAssertEqual(token, "access-2")
        XCTAssertEqual(h.server.refreshCalls, 1)
        XCTAssertEqual(h.server.loginPosts, 1, "refresh must not trigger a re-login")
        // Rotated refresh token is in the store, and the old one is dead on the server.
        XCTAssertEqual(try h.store.loadTokens(account: "acc")?.refreshToken, "refresh-2")
        XCTAssertFalse(h.server.validRefreshTokens.contains("refresh-1"))
        // Persisted before it was handed out: the last write is the token we got.
        XCTAssertEqual(h.store.tokenWrites.last?.accessToken, token)
    }

    func testTokenAboutToExpireIsRefreshedProactively() async throws {
        let h = Harness()
        try await h.auth.signIn(h.creds)
        h.clock.advance(1800 - 60) // 60 s left < 120 s margin
        _ = try await h.auth.accessToken()
        XCTAssertEqual(h.server.refreshCalls, 1)
    }

    func testRepeatedRotationNeverReusesARefreshToken() async throws {
        let h = Harness()
        try await h.auth.signIn(h.creds)
        for i in 2...6 {
            h.clock.advance(1900)
            let t = try await h.auth.accessToken()
            XCTAssertEqual(t, "access-\(i)")
        }
        XCTAssertEqual(h.server.refreshCalls, 5)
        XCTAssertEqual(h.server.loginPosts, 1, "rotation chain must survive without re-login")
    }

    func testConcurrentCallersShareOneRefresh() async throws {
        let h = Harness()
        try await h.auth.signIn(h.creds)
        h.clock.advance(4000)
        h.server.refreshDelay = 50_000_000
        let auth = h.auth
        let tokens = try await withThrowingTaskGroup(of: String.self) { g -> [String] in
            for _ in 0..<8 { g.addTask { try await auth.accessToken() } }
            var out: [String] = []
            for try await t in g { out.append(t) }
            return out
        }
        XCTAssertEqual(Set(tokens), ["access-2"])
        XCTAssertEqual(h.server.refreshCalls, 1, "single-flight: a rotating refresh token must be used once")
    }

    // MARK: Failed refresh path

    func testFailedRefreshSilentlyRelogsInWithStoredCredentials() async throws {
        let h = Harness()
        try await h.auth.signIn(h.creds)
        h.clock.advance(4000)
        h.server.validRefreshTokens.removeAll() // server forgot our refresh token (the "Firka bug")

        let token = try await h.auth.accessToken()
        XCTAssertEqual(h.server.refreshCalls, 1)
        XCTAssertEqual(h.server.loginPosts, 2, "silent re-login with stored credentials")
        XCTAssertEqual(token, "access-2")
        XCTAssertEqual(try h.store.loadTokens(account: "acc")?.accessToken, "access-2")
        let recovery = await h.auth.lastRecovery
        XCTAssertNotNil(recovery)
    }

    func testRefreshRejectedWith401AlsoRelogs() async throws {
        let h = Harness()
        try await h.auth.signIn(h.creds)
        h.clock.advance(4000)
        h.server.failRefreshWith = 401
        let token = try await h.auth.accessToken()
        XCTAssertEqual(token, "access-2")
        XCTAssertEqual(h.server.loginPosts, 2)
    }

    func testFailedRefreshAndChangedPasswordRequiresLogin() async throws {
        let h = Harness()
        try await h.auth.signIn(h.creds)
        h.clock.advance(4000)
        h.server.validRefreshTokens.removeAll()
        h.server.password = "uj-jelszo" // user changed password elsewhere

        do { _ = try await h.auth.accessToken(); XCTFail("should throw") } catch let e as AuthError {
            XCTAssertEqual(e, .invalidCredentials, "only a rejected password may surface the login screen")
        }
        XCTAssertNil(try h.store.loadTokens(account: "acc"))
        XCTAssertNotNil(try h.store.loadCredentials(account: "acc"), "credentials are kept so the login form can be prefilled")
    }

    func testNetworkErrorDuringRefreshKeepsTokensAndDoesNotRelogin() async throws {
        let h = Harness()
        try await h.auth.signIn(h.creds)
        h.clock.advance(4000)
        h.server.refreshNetworkError = true
        do { _ = try await h.auth.accessToken(); XCTFail("should throw") } catch let e as AuthError {
            if case .network = e {} else { XCTFail("expected network error, got \(e)") }
        }
        XCTAssertEqual(h.server.loginPosts, 1)
        XCTAssertEqual(try h.store.loadTokens(account: "acc")?.refreshToken, "refresh-1", "refresh token must survive offline periods")
        // Back online: the same refresh token still works.
        h.server.refreshNetworkError = false
        let t = try await h.auth.accessToken()
        XCTAssertEqual(t, "access-2")
    }

    func testMissingTokensWithStoredCredentialsLogsInSilently() async throws {
        let h = Harness()
        try h.store.saveCredentials(h.creds, account: "acc")
        let t = try await h.auth.accessToken()
        XCTAssertEqual(t, "access-1")
        XCTAssertEqual(h.server.loginPosts, 1)
    }

    func testNoCredentialsAtAll() async throws {
        let h = Harness()
        do { _ = try await h.auth.accessToken(); XCTFail() } catch let e as AuthError { XCTAssertEqual(e, .noCredentials) }
    }

    // MARK: API-level recovery

    func testAPI401ForcesRefreshAndRetries() async throws {
        let h = Harness()
        try await h.auth.signIn(h.creds)
        h.server.apiReturns401Once = true
        let grades = try await h.api.grades()
        XCTAssertFalse(grades.isEmpty)
        XCTAssertEqual(h.server.refreshCalls, 1)
        XCTAssertEqual(h.server.apiCalls.filter { $0.hasSuffix("Ertekelesek") }.count, 2)
    }

    func testAPICallWithExpiredTokenAndDeadRefreshStillSucceeds() async throws {
        let h = Harness()
        try await h.auth.signIn(h.creds)
        h.clock.advance(86400 * 30) // a month in a drawer
        h.server.validRefreshTokens.removeAll()
        let lessons = try await h.api.timetable(from: KretaDate.make(2026, 12, 7), to: KretaDate.make(2026, 12, 11))
        XCTAssertFalse(lessons.isEmpty)
        XCTAssertEqual(h.server.loginPosts, 2)
    }

    // MARK: Helpers

    func testVerificationTokenAndCodeExtraction() {
        let html = String(decoding: Fixture.data("LoginPage.html"), as: UTF8.self)
        XCTAssertEqual(IDPClient.extractVerificationToken(html), "CfDJ8FAKE-anti-forgery_token123")
        XCTAssertEqual(IDPClient.extractCode("https://mobil.e-kreta.hu/ellenorzo-student/prod/oauthredirect?code=ABC%2B1&scope=openid&state=x"), "ABC+1")
        XCTAssertNil(IDPClient.extractCode("https://mobil.e-kreta.hu/x?error=access_denied"))
        XCTAssertTrue(IDPClient.looksLikeRejectedLogin("<div class=\"validation-summary-errors\">Hibás jelszó</div>"))
    }

    func testAuthorizeQueryContainsPKCEAndClient() {
        let p = PKCE(verifier: "DSpuqj_HhDX4wzQIbtn8lr8NLE5wEi1iVLMtMK0jY6c")
        let path = IDPClient.callbackPath(pkce: p, state: "s", nonce: "n")
        XCTAssertTrue(path.hasPrefix("/connect/authorize/callback?"))
        let q = FormEncoding.decode(String(path.split(separator: "?")[1]))
        XCTAssertEqual(q["client_id"], "kreta-ellenorzo-student-mobile-ios")
        XCTAssertEqual(q["code_challenge"], "HByZRRnPGb-Ko_wTI7ibIba1HQ6lor0ws4bcgReuYSQ")
        XCTAssertEqual(q["code_challenge_method"], "S256")
        XCTAssertEqual(q["redirect_uri"], IDPClient.redirectURI)
        XCTAssertTrue(q["scope"]!.contains("offline_access"))
    }
}
