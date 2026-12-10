import Foundation

public enum APIError: Error, CustomStringConvertible, Sendable {
    case http(Int, String)
    case decoding(String, String)
    case emptyBody(String)

    public var description: String {
        switch self {
        case .http(let c, let p): return "HTTP \(c) — \(p)"
        case .decoding(let p, let m): return "Nem értelmezhető válasz (\(p)): \(m)"
        case .emptyBody(let p): return "Üres válasz (\(p)) — lehet, hogy lejárt a munkamenet"
        }
    }
}

/// Authenticated KRÉTA API. Every call: get token → request → on 401/empty body force a
/// refresh (which may silently re-login) → retry once.
public struct KretaAPI: Sendable {
    public static let apiKey = "21ff6c25-d1da-4a68-a811-c881a6057463"
    public static let globalApiKey = "7856d350-1fda-45f5-822d-e1a2f3f1acf0"
    /// Public school directory used by current clients (no API key). The older mobile-API list is a fallback.
    public static let instituteListURL = URL(string: "https://kretaglobalapi.e-kreta.hu/intezmenyek/kreta/publikus")!
    public static let legacyInstituteListURL = URL(string: "https://kretaglobalmobileapi2.ekreta.hu/api/v3/Institute")!
    public static let messagesBase = URL(string: "https://eugyintezes.e-kreta.hu/api/v1/")!

    let auth: AuthManager
    let transport: HTTPTransport
    let log: DebugLog
    public let instituteCode: String

    public init(auth: AuthManager, transport: HTTPTransport, instituteCode: String, log: DebugLog = .shared) {
        self.auth = auth; self.transport = transport; self.instituteCode = instituteCode; self.log = log
    }

    var studentBase: URL { URL(string: "https://\(instituteCode).e-kreta.hu/ellenorzo/v3/sajat/")! }

    func url(_ base: URL, _ path: String, _ query: [(String, String)] = []) -> URL {
        var c = URLComponents(url: base.appendingPathComponent(path), resolvingAgainstBaseURL: false)!
        if !query.isEmpty { c.percentEncodedQuery = FormEncoding.encode(query) }
        return c.url!
    }

    private func exchange(_ url: URL, token: String) async throws -> HTTPResponse {
        let req = HTTPRequest(url: url, headers: ["Authorization": "Bearer \(token)", "apiKey": Self.apiKey,
                                                  "User-Agent": IDPClient.appUserAgent, "Accept": "*/*"])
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

    public func get<T: Decodable>(_ type: T.Type, _ url: URL) async throws -> T {
        var token = try await auth.accessToken()
        var r = try await exchange(url, token: token)
        if r.status == 401 || (r.status == 200 && r.body.isEmpty) {
            await log.add(.warning, "\(r.status) a \(url.path) hívásra — token kényszerített frissítése és újrapróbálás")
            token = try await auth.accessToken(forceRefresh: true)
            r = try await exchange(url, token: token)
        }
        guard r.status == 200 else { throw APIError.http(r.status, url.path) }
        guard !r.body.isEmpty else { throw APIError.emptyBody(url.path) }
        do {
            return try JSONDecoder().decode(T.self, from: r.body)
        } catch {
            throw APIError.decoding(url.path, String(describing: error).prefix(300).description)
        }
    }

    // MARK: Endpoints

    public func student() async throws -> TanuloAdatlapDTO { try await get(TanuloAdatlapDTO.self, url(studentBase, "TanuloAdatlap")) }

    public func grades() async throws -> [Grade] {
        try await get([ErtekelesDTO].self, url(studentBase, "Ertekelesek")).compactMap { $0.toModel() }
    }

    /// Timetable in ≤14-day chunks (the API refuses ranges ≥ 30 days), max 4 chunks concurrently.
    public func timetable(from: Date, to: Date) async throws -> [Lesson] {
        var ranges: [(Date, Date)] = []
        var s = KretaDate.startOfDay(from)
        while s <= to {
            let e = min(KretaDate.addDays(13, to: s), to)
            ranges.append((s, e)); s = KretaDate.addDays(1, to: e)
        }
        var out: [Lesson] = []
        for batch in stride(from: 0, to: ranges.count, by: 4).map({ Array(ranges[$0..<min($0 + 4, ranges.count)]) }) {
            try await withThrowingTaskGroup(of: [Lesson].self) { group in
                for (a, b) in batch {
                    group.addTask {
                        try await get([OrarendElemDTO].self, url(studentBase, "OrarendElemek",
                                                                  [("datumTol", KretaDate.queryString(a)), ("datumIg", KretaDate.queryString(b))]))
                            .compactMap { $0.toModel() }
                    }
                }
                for try await l in group { out += l }
            }
        }
        return out.sorted { $0.start < $1.start }
    }

    public func tests(from: Date) async throws -> [AnnouncedTest] {
        try await get([SzamonkeresDTO].self, url(studentBase, "BejelentettSzamonkeresek", [("datumTol", KretaDate.queryString(from))]))
            .compactMap { $0.toModel() }
    }

    public func homework(from: Date) async throws -> [Homework] {
        try await get([HaziFeladatDTO].self, url(studentBase, "HaziFeladatok", [("datumTol", KretaDate.queryString(from))]))
            .compactMap { $0.toModel() }
    }

    public func absences() async throws -> [Absence] {
        try await get([MulasztasDTO].self, url(studentBase, "Mulasztasok")).compactMap { $0.toModel() }
    }

    public func notes() async throws -> [Note] {
        try await get([FeljegyzesDTO].self, url(studentBase, "Feljegyzesek")).compactMap { $0.toModel() }
    }

    public func classGroups() async throws -> [OsztalyCsoportDTO] {
        try await get([OsztalyCsoportDTO].self, url(studentBase, "OsztalyCsoportok"))
    }

    public func classAverages(educationTaskUid: String) async throws -> [ClassAverage] {
        try await get([OsztalyAtlagDTO].self, url(studentBase, "Ertekelesek/Atlagok/OsztalyAtlagok",
                                                   [("oktatasiNevelesiFeladatUid", educationTaskUid)])).compactMap { $0.toModel() }
    }

    public func schoolCalendar() async throws -> [SchoolCalendarDay] {
        try await get([TanevRendjeDTO].self, url(studentBase, "Intezmenyek/TanevRendjeElemek")).compactMap { $0.toModel() }
    }

    public func messages() async throws -> [Message] {
        try await get([PostaladaElemDTO].self, url(Self.messagesBase, "kommunikacio/postaladaelemek/sajat")).compactMap { $0.toModel() }
    }

    public func message(id: String) async throws -> Message? {
        try await get(PostaladaElemDTO.self, url(Self.messagesBase, "kommunikacio/postaladaelemek/\(id)")).toModel()
    }
}

/// Unauthenticated school search.
public struct InstituteDirectory: Sendable {
    let transport: HTTPTransport
    let log: DebugLog
    public init(transport: HTTPTransport, log: DebugLog = .shared) { self.transport = transport; self.log = log }

    public func fetchAll() async throws -> [Institute] {
        var lastError: Error = APIError.http(0, "Institute")
        let sources: [(URL, [String: String])] = [
            (KretaAPI.instituteListURL, ["Accept": "application/json"]),
            (KretaAPI.legacyInstituteListURL, ["apiKey": KretaAPI.globalApiKey, "User-Agent": IDPClient.appUserAgent]),
        ]
        for (url, headers) in sources {
            let req = HTTPRequest(url: url, headers: headers)
            let t0 = Date()
            do {
                let r = try await transport.send(req)
                await log.logExchange(req, HTTPResponse(status: r.status, headers: r.headers, body: r.body.prefix(1500), url: r.url),
                                      error: nil, duration: Date().timeIntervalSince(t0))
                guard r.status == 200 else { lastError = APIError.http(r.status, "Institute"); continue }
                let list = Self.parse(r.body)
                if !list.isEmpty { return list }
                lastError = APIError.http(r.status, "Institute (üres lista)")
            } catch {
                await log.logExchange(req, nil, error: error, duration: Date().timeIntervalSince(t0))
                lastError = AuthError.network("\(error)")
            }
        }
        throw lastError
    }

    /// Tolerant decoding: a bare array or one wrapped in `institutes`/`items`, camelCase or PascalCase keys.
    /// Codes must be a single DNS label, because they become `{code}.e-kreta.hu`.
    public static func parse(_ data: Data) -> [Institute] {
        guard let json = try? JSONSerialization.jsonObject(with: data) else { return [] }
        var rows: [Any] = []
        if let a = json as? [Any] { rows = a }
        else if let d = json as? [String: Any] {
            rows = (d["institutes"] ?? d["Institutes"] ?? d["items"] ?? d["Items"] ?? d["data"]) as? [Any] ?? []
        }
        func str(_ row: [String: Any], _ keys: [String]) -> String? {
            for k in keys { if let v = row[k] as? String, !v.isEmpty { return v } }
            return nil
        }
        var seen = Set<String>()
        var out: [Institute] = []
        for case let row as [String: Any] in rows {
            guard let raw = str(row, ["instituteCode", "InstituteCode", "code", "Code", "azonosito", "Azonosito"]) else { continue }
            let code = raw.trimmingCharacters(in: .whitespaces).lowercased()
            guard isValidCode(code), seen.insert(code).inserted else { continue }
            out.append(Institute(code: code, name: str(row, ["name", "Name", "nev", "Nev"]) ?? code,
                                 city: str(row, ["city", "City", "varos", "Varos"]) ?? ""))
        }
        return out.sorted { $0.name.localizedCompare($1.name) == .orderedAscending }
    }

    public static func isValidCode(_ code: String) -> Bool {
        let allowed = Set("abcdefghijklmnopqrstuvwxyz0123456789-")
        return !code.isEmpty && code.count <= 63 && code.allSatisfy { allowed.contains($0) }
            && code.first != "-" && code.last != "-"
    }

    /// Diacritic- and case-insensitive search over name, city and code; every word must match.
    public static func search(_ query: String, in list: [Institute], limit: Int = 50) -> [Institute] {
        let words = query.folded.split(separator: " ").map(String.init)
        guard !words.isEmpty else { return Array(list.prefix(limit)) }
        return Array(list.filter { inst in
            let hay = "\(inst.name) \(inst.city) \(inst.code)".folded
            return words.allSatisfy { hay.contains($0) }
        }.prefix(limit))
    }
}
