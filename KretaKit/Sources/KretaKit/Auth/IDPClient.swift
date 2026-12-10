import Foundation

/// Talks to idp.e-kreta.hu: headless PKCE login and refresh-token grant.
public struct IDPClient: Sendable {
    public static let base = URL(string: "https://idp.e-kreta.hu")!
    /// The Android client id: the one maintained open-source clients (Firka, KRETEN) use with this redirect URI.
    public static let clientId = "kreta-ellenorzo-student-mobile-android"
    public static let redirectURI = "https://mobil.e-kreta.hu/ellenorzo-student/prod/oauthredirect"
    public static let scope = "openid email offline_access kreta-ellenorzo-webapi.public kreta-eugyintezes-webapi.public kreta-fileservice-webapi.public kreta-mobile-global-webapi.public kreta-dkt-webapi.public kreta-ier-webapi.public"
    public static let appUserAgent = "eKretaStudent/264745 CFNetwork/1494.0.7 Darwin/23.4.0"
    static let browserUserAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1"

    let transport: HTTPTransport
    let log: DebugLog
    let now: @Sendable () -> Date
    let pkceFactory: @Sendable () -> PKCE

    public init(transport: HTTPTransport, log: DebugLog = .shared, now: @escaping @Sendable () -> Date = { Date() },
                pkceFactory: @escaping @Sendable () -> PKCE = { PKCE.random() }) {
        self.transport = transport; self.log = log; self.now = now; self.pkceFactory = pkceFactory
    }

    /// Query of /connect/authorize/callback (decoded form; percent-encoded when sent).
    static func authorizeQuery(pkce: PKCE, state: String, nonce: String) -> [(String, String)] {
        [("prompt", "login"), ("nonce", nonce), ("response_type", "code"), ("code_challenge_method", "S256"),
         ("scope", scope), ("code_challenge", pkce.challenge), ("redirect_uri", redirectURI),
         ("client_id", clientId), ("state", state), ("suppressed_prompt", "login")]
    }

    static func callbackPath(pkce: PKCE, state: String, nonce: String) -> String {
        "/connect/authorize/callback?" + FormEncoding.encode(authorizeQuery(pkce: pkce, state: state, nonce: nonce))
    }

    private func send(_ req: HTTPRequest) async throws -> HTTPResponse {
        let t0 = Date()
        do {
            let r = try await transport.send(req)
            await log.logExchange(req, r, error: nil, duration: Date().timeIntervalSince(t0))
            return r
        } catch {
            await log.logExchange(req, nil, error: error, duration: Date().timeIntervalSince(t0))
            throw AuthError.network(String(describing: error))
        }
    }

    /// Full username/password login. Throws `.invalidCredentials` only when the IdP clearly
    /// rejected the password.
    public func login(_ c: Credentials) async throws -> TokenSet {
        await transport.resetCookies()
        let pkce = pkceFactory()
        let state = PKCE.randomToken(16)
        let callback = Self.callbackPath(pkce: pkce, state: state, nonce: state)
        let headers = ["User-Agent": Self.browserUserAgent, "Accept": "text/html,application/xhtml+xml"]

        // 1. Login page → anti-forgery token
        var loginURL = URLComponents(url: Self.base.appendingPathComponent("Account/Login"), resolvingAgainstBaseURL: false)!
        loginURL.percentEncodedQuery = "ReturnUrl=" + FormEncoding.escape(callback)
        let page = try await send(HTTPRequest(url: loginURL.url!, headers: headers))
        guard page.status == 200 else { throw AuthError.server(page.status, "bejelentkező oldal") }
        guard let rvt = Self.extractVerificationToken(page.text) else {
            throw AuthError.protocolError("nincs __RequestVerificationToken a bejelentkező oldalon")
        }

        // 2. Post the form
        let form: [(String, String)] = [("ReturnUrl", callback), ("IsTemporaryLogin", "False"), ("UserName", c.username),
                                        ("Password", c.password), ("InstituteCode", c.instituteCode),
                                        ("loginType", "InstituteLogin"), ("__RequestVerificationToken", rvt)]
        var post = HTTPRequest.form(Self.base.appendingPathComponent("account/login"), fields: form, headers: headers, followRedirects: false)
        post.headers["Origin"] = Self.base.absoluteString
        post.headers["Referer"] = loginURL.url!.absoluteString
        let posted = try await send(post)
        switch posted.status {
        case 200, 302, 303:
            if posted.status == 200, Self.looksLikeRejectedLogin(posted.text) { throw AuthError.invalidCredentials }
            // Bounced back to the login page without an error message: the form flow itself failed
            // (cookies, anti-forgery, a changed page) — that is not proof of a wrong password.
            if let loc = posted.header("Location"), loc.lowercased().contains("account/login") {
                throw AuthError.protocolError("a KRÉTA visszadobott a bejelentkező oldalra")
            }
        case 400, 401, 403:
            throw AuthError.protocolError("a bejelentkező űrlapot elutasította (\(posted.status))")
        case 429:
            throw AuthError.server(429, "túl sok próbálkozás")
        default:
            throw AuthError.server(posted.status, "bejelentkezés")
        }

        // 3. Authorize callback → code
        let cb = try await send(HTTPRequest(url: URL(string: Self.base.absoluteString + callback)!, headers: headers, followRedirects: false))
        guard let location = cb.header("Location") ?? (cb.url?.absoluteString.contains("code=") == true ? cb.url?.absoluteString : nil) else {
            throw AuthError.protocolError("nincs átirányítás a kódhoz (\(cb.status))")
        }
        if location.lowercased().contains("account/login") { throw AuthError.protocolError("nem jött létre KRÉTA munkamenet") }
        guard let code = Self.extractCode(location) else { throw AuthError.protocolError("nincs code az átirányításban") }

        // 4. Exchange
        return try await exchange(code: code, verifier: pkce.verifier)
    }

    /// Authorization-code exchange (shared by the headless login and the in-app KRÉTA page).
    public func exchange(code: String, verifier: String) async throws -> TokenSet {
        let body: [(String, String)] = [("code", code), ("code_verifier", verifier), ("redirect_uri", Self.redirectURI),
                                        ("client_id", Self.clientId), ("grant_type", "authorization_code")]
        let tok = try await send(.form(Self.base.appendingPathComponent("connect/token"), fields: body,
                                       headers: ["User-Agent": Self.appUserAgent, "Accept": "*/*"]))
        return try parseTokenResponse(tok, previousRefresh: nil)
    }

    /// KRÉTA's own hosted login page (what current clients show in a web view). After login the IdP
    /// redirects to `redirectURI?code=…&state=…`, which the app intercepts and passes to `exchange`.
    public static func webLoginURL(pkce: PKCE, state: String, nonce: String, username: String?, instituteCode: String?) -> URL {
        var query = authorizeQuery(pkce: pkce, state: state, nonce: nonce)
        if let u = username?.trimmingCharacters(in: .whitespaces), !u.isEmpty { query.append(("login_hint", u)) }
        if let i = instituteCode?.trimmingCharacters(in: .whitespaces).lowercased(), InstituteDirectory.isValidCode(i) {
            query.append(("institute_code", i))
        }
        let ret = "/connect/authorize/callback?" + FormEncoding.encode(query)
        var c = URLComponents(url: base.appendingPathComponent("Account/Login"), resolvingAgainstBaseURL: false)!
        c.percentEncodedQuery = "ReturnUrl=" + FormEncoding.escape(ret)
        return c.url!
    }

    /// The authorization code from the redirect, only if it is our redirect URI with the expected state.
    public static func code(fromRedirect url: URL, expectedState: String) -> String? {
        guard let expected = URL(string: redirectURI), url.scheme == expected.scheme, url.host == expected.host,
              url.path == expected.path, let q = url.query else { return nil }
        let pairs = FormEncoding.decode(q)
        guard pairs["error"] == nil, pairs["state"] == expectedState, let code = pairs["code"], !code.isEmpty else { return nil }
        return code
    }

    /// True for any navigation to our redirect URI (success or error), so the web view can stop there.
    public static func isRedirect(_ url: URL) -> Bool {
        guard let expected = URL(string: redirectURI) else { return false }
        return url.host == expected.host && url.path == expected.path
    }

    /// Refresh-token grant. Throws `.refreshRejected` on invalid_grant / 400 / 401.
    public func refresh(_ tokens: TokenSet, instituteCode: String) async throws -> TokenSet {
        let body: [(String, String)] = [("institute_code", instituteCode), ("refresh_token", tokens.refreshToken),
                                        ("grant_type", "refresh_token"), ("client_id", Self.clientId)]
        let r = try await send(.form(Self.base.appendingPathComponent("connect/token"), fields: body,
                                     headers: ["User-Agent": Self.appUserAgent, "Accept": "*/*"]))
        if r.status == 400 || r.status == 401 {
            let dto = try? JSONDecoder().decode(TokenResponseDTO.self, from: r.body)
            throw AuthError.refreshRejected(dto?.error ?? "HTTP \(r.status)")
        }
        return try parseTokenResponse(r, previousRefresh: tokens.refreshToken)
    }

    func parseTokenResponse(_ r: HTTPResponse, previousRefresh: String?) throws -> TokenSet {
        guard r.status == 200 else {
            let dto = try? JSONDecoder().decode(TokenResponseDTO.self, from: r.body)
            if dto?.error == "invalid_grant" { throw AuthError.refreshRejected("invalid_grant") }
            throw AuthError.server(r.status, dto?.error ?? "token")
        }
        guard let dto = try? JSONDecoder().decode(TokenResponseDTO.self, from: r.body), let access = dto.access_token, !access.isEmpty else {
            throw AuthError.protocolError("üres token válasz")
        }
        guard let refresh = dto.refresh_token ?? previousRefresh else { throw AuthError.protocolError("nincs refresh_token") }
        let t = now()
        return TokenSet(accessToken: access, refreshToken: refresh, idToken: dto.id_token,
                        expiresAt: t.addingTimeInterval(TimeInterval(dto.expires_in ?? 1800)), obtainedAt: t)
    }

    static func extractVerificationToken(_ html: String) -> String? {
        // <input name="__RequestVerificationToken" type="hidden" value="...">  (attribute order varies)
        guard let r = html.range(of: "<input[^>]*__RequestVerificationToken[^>]*>", options: .regularExpression) else { return nil }
        let tag = String(html[r])
        guard let v = tag.range(of: "value=\"[^\"]*\"", options: .regularExpression) else { return nil }
        return String(tag[v].dropFirst(7).dropLast())
    }

    static func extractCode(_ location: String) -> String? {
        guard let q = location.split(separator: "?", maxSplits: 1).last, location.contains("?") else { return nil }
        let code = FormEncoding.decode(String(q.split(separator: "#").first ?? q))["code"]
        return code?.isEmpty == false ? code : nil
    }

    static func looksLikeRejectedLogin(_ html: String) -> Bool {
        let h = html.folded
        return h.contains("validation-summary-errors") || h.contains("hibas felhasznalonev") || h.contains("hibas jelszo")
            || h.contains("invalid username or password") || h.contains("helytelen")
    }
}
