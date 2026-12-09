import Foundation

public struct DebugEntry: Codable, Sendable, Identifiable, Hashable {
    public enum Kind: String, Codable, Sendable { case request, sync, auth, warning, info }
    public var id: UUID
    public var date: Date
    public var kind: Kind
    public var title: String
    public var detail: String

    public init(kind: Kind, title: String, detail: String = "", date: Date = Date()) {
        self.id = UUID(); self.date = date; self.kind = kind; self.title = title; self.detail = detail
    }
}

/// Request/response log shown on the Debug screen. Passwords, tokens, PKCE secrets and
/// auth codes are redacted **before** anything is stored.
public actor DebugLog {
    public static let shared = DebugLog()

    private(set) public var entries: [DebugEntry] = []
    private let limit = 400
    private var fileURL: URL?

    public init(fileURL: URL? = nil) {
        self.fileURL = fileURL
    }

    public func configure(fileURL: URL) {
        self.fileURL = fileURL
        if let data = try? Data(contentsOf: fileURL), let saved = try? JSONDecoder().decode([DebugEntry].self, from: data) {
            entries = saved + entries
        }
    }

    public func add(_ entry: DebugEntry) {
        entries.append(entry)
        if entries.count > limit { entries.removeFirst(entries.count - limit) }
        persist()
    }

    public func add(_ kind: DebugEntry.Kind, _ title: String, _ detail: String = "") {
        add(DebugEntry(kind: kind, title: Redactor.redact(title), detail: Redactor.redact(detail)))
    }

    public func logExchange(_ req: HTTPRequest, _ resp: HTTPResponse?, error: Error?, duration: TimeInterval) {
        var d = "→ \(req.method) \(req.url.absoluteString)\n"
        for (k, v) in req.headers.sorted(by: { $0.key < $1.key }) { d += "  \(k): \(v)\n" }
        if let b = req.body, !b.isEmpty { d += "  body: \(String(decoding: b.prefix(4000), as: UTF8.self))\n" }
        if let resp {
            d += "← \(resp.status) (\(Int(duration * 1000)) ms)\n"
            for k in ["Location", "Content-Type", "Date"] { if let v = resp.header(k) { d += "  \(k): \(v)\n" } }
            let text = String(decoding: resp.body.prefix(6000), as: UTF8.self)
            d += "  \(text)\(resp.body.count > 6000 ? "\n  … (\(resp.body.count) bytes)" : "")\n"
        }
        if let error { d += "✕ \(error)\n" }
        let title = "\(req.method) \(req.url.host ?? "")\(req.url.path) → \(resp.map { String($0.status) } ?? "hiba")"
        add(DebugEntry(kind: .request, title: Redactor.redact(title), detail: Redactor.redact(d)))
    }

    public func clear() { entries.removeAll(); persist() }

    public func exportText() -> String {
        let f = ISO8601DateFormatter()
        return entries.map { "[\(f.string(from: $0.date))] \($0.kind.rawValue.uppercased()) \($0.title)\n\($0.detail)" }.joined(separator: "\n\n")
    }

    private func persist() {
        guard let fileURL else { return }
        let tail = Array(entries.suffix(200))
        if let data = try? JSONEncoder().encode(tail) { try? data.write(to: fileURL, options: .atomic) }
    }
}

public enum Redactor {
    /// Keys whose values never appear in logs.
    static let secretKeys = ["Password", "password", "refresh_token", "access_token", "id_token", "code_verifier", "code",
                             "__RequestVerificationToken", "token", "client_secret"]

    public static func redact(_ s: String) -> String {
        var out = s
        // form / query fields: key=value
        for k in secretKeys {
            out = out.replacingOccurrences(of: "(?<![A-Za-z_])\(NSRegularExpression.escapedPattern(for: k))=[^&\\s\"]*",
                                           with: "\(k)=[REDACTED]", options: .regularExpression)
            // JSON: "key":"value"
            out = out.replacingOccurrences(of: "\"\(NSRegularExpression.escapedPattern(for: k))\"\\s*:\\s*\"[^\"]*\"",
                                           with: "\"\(k)\":\"[REDACTED]\"", options: .regularExpression)
        }
        // Authorization headers
        out = out.replacingOccurrences(of: "(?i)(authorization:\\s*bearer\\s+)[A-Za-z0-9._\\-]+", with: "$1[REDACTED]", options: .regularExpression)
        // Bare JWTs anywhere
        out = out.replacingOccurrences(of: "eyJ[A-Za-z0-9_\\-]+\\.[A-Za-z0-9_\\-]+\\.[A-Za-z0-9_\\-]+", with: "[JWT REDACTED]", options: .regularExpression)
        // Hidden password inputs echoed back in HTML
        out = out.replacingOccurrences(of: "(name=\"Password\"[^>]*value=\")[^\"]*", with: "$1[REDACTED]", options: .regularExpression)
        return out
    }
}
