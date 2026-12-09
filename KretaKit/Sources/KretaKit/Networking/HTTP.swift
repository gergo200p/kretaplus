import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

public struct HTTPRequest: Sendable {
    public var method: String
    public var url: URL
    public var headers: [String: String]
    public var body: Data?
    public var followRedirects: Bool
    public var timeout: TimeInterval

    public init(method: String = "GET", url: URL, headers: [String: String] = [:], body: Data? = nil, followRedirects: Bool = true, timeout: TimeInterval = 20) {
        self.method = method; self.url = url; self.headers = headers; self.body = body
        self.followRedirects = followRedirects; self.timeout = timeout
    }

    public static func form(_ url: URL, fields: [(String, String)], headers: [String: String] = [:], followRedirects: Bool = true) -> HTTPRequest {
        var h = headers
        h["Content-Type"] = "application/x-www-form-urlencoded; charset=UTF-8"
        return HTTPRequest(method: "POST", url: url, headers: h, body: Data(FormEncoding.encode(fields).utf8), followRedirects: followRedirects)
    }
}

public struct HTTPResponse: Sendable {
    public var status: Int
    public var headers: [String: String]
    public var body: Data
    public var url: URL?

    public init(status: Int, headers: [String: String] = [:], body: Data = Data(), url: URL? = nil) {
        self.status = status; self.headers = headers; self.body = body; self.url = url
    }

    public func header(_ name: String) -> String? {
        headers.first { $0.key.caseInsensitiveCompare(name) == .orderedSame }?.value
    }

    public var text: String { String(decoding: body, as: UTF8.self) }
}

/// Abstracts the network so every auth path can be unit-tested with a fake server.
public protocol HTTPTransport: Sendable {
    func send(_ request: HTTPRequest) async throws -> HTTPResponse
    /// Drop cookies (IdP login uses a cookie jar).
    func resetCookies() async
}

public extension HTTPTransport {
    func resetCookies() async {}
}

public enum FormEncoding {
    static let allowed: CharacterSet = {
        var c = CharacterSet.alphanumerics
        c.insert(charactersIn: "-._~")
        return c
    }()

    public static func escape(_ s: String) -> String {
        s.addingPercentEncoding(withAllowedCharacters: allowed) ?? s
    }

    public static func encode(_ fields: [(String, String)]) -> String {
        fields.map { "\(escape($0.0))=\(escape($0.1))" }.joined(separator: "&")
    }

    public static func decode(_ s: String) -> [String: String] {
        var out: [String: String] = [:]
        for pair in s.split(separator: "&") {
            let kv = pair.split(separator: "=", maxSplits: 1).map(String.init)
            let k = kv[0].replacingOccurrences(of: "+", with: " ").removingPercentEncoding ?? kv[0]
            let v = kv.count > 1 ? (kv[1].replacingOccurrences(of: "+", with: " ").removingPercentEncoding ?? kv[1]) : ""
            out[k] = v
        }
        return out
    }
}

/// Production transport on URLSession with an isolated cookie jar and optional redirect blocking.
public final class URLSessionTransport: NSObject, HTTPTransport, @unchecked Sendable {
    private let session: URLSession
    private let cookies: HTTPCookieStorage
    private let noRedirectKey = "kp-no-redirect"

    public override init() {
        let config = URLSessionConfiguration.ephemeral
        cookies = config.httpCookieStorage ?? HTTPCookieStorage.shared
        config.httpShouldSetCookies = true
        config.httpCookieAcceptPolicy = .always
        config.timeoutIntervalForRequest = 25
        config.requestCachePolicy = .reloadIgnoringLocalCacheData
        config.waitsForConnectivity = false
        let delegate = RedirectDelegate()
        session = URLSession(configuration: config, delegate: delegate, delegateQueue: nil)
        super.init()
    }

    public func resetCookies() async {
        for c in cookies.cookies ?? [] { cookies.deleteCookie(c) }
    }

    public func send(_ request: HTTPRequest) async throws -> HTTPResponse {
        var r = URLRequest(url: request.url)
        r.httpMethod = request.method
        r.httpBody = request.body
        r.timeoutInterval = request.timeout
        for (k, v) in request.headers { r.setValue(v, forHTTPHeaderField: k) }
        if !request.followRedirects { r.setValue("1", forHTTPHeaderField: "X-KP-No-Redirect") }
        return try await withCheckedThrowingContinuation { cont in
            let task = session.dataTask(with: r) { data, resp, err in
                if let err { cont.resume(throwing: err); return }
                guard let http = resp as? HTTPURLResponse else { cont.resume(throwing: URLError(.badServerResponse)); return }
                var h: [String: String] = [:]
                for (k, v) in http.allHeaderFields { h[String(describing: k)] = String(describing: v) }
                cont.resume(returning: HTTPResponse(status: http.statusCode, headers: h, body: data ?? Data(), url: http.url))
            }
            task.resume()
        }
    }

    private final class RedirectDelegate: NSObject, URLSessionTaskDelegate, @unchecked Sendable {
        func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                        newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
            if task.originalRequest?.value(forHTTPHeaderField: "X-KP-No-Redirect") == "1" {
                completionHandler(nil)
            } else {
                completionHandler(request)
            }
        }
    }
}
