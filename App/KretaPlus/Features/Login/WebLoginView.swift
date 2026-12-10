import SwiftUI
import WebKit
import KretaKit

/// KRÉTA's own login page in a web view — the way current KRÉTA clients log in.
/// The page runs on idp.e-kreta.hu; Kréta+ never sees the password. When KRÉTA redirects to the
/// app's redirect URI, the navigation is cancelled and the one-time code is handed back.
struct WebLoginView: View {
    let institute: Institute
    let username: String
    var onCode: (_ code: String, _ pkce: PKCE) -> Void
    @Environment(\.dismiss) private var dismiss

    @State private var pkce = PKCE.random()
    @State private var state = PKCE.randomToken(16)
    @State private var nonce = PKCE.randomToken(16)
    @State private var loading = true
    @State private var failure: String?

    var body: some View {
        NavigationStack {
            ZStack {
                Theme.ink.ignoresSafeArea()
                KretaWebView(url: IDPClient.webLoginURL(pkce: pkce, state: state, nonce: nonce,
                                                        username: username, instituteCode: institute.code),
                             expectedState: state, loading: $loading,
                             onCode: { code in onCode(code, pkce); dismiss() },
                             onFailure: { failure = $0 })
                    .ignoresSafeArea(edges: .bottom)
                if loading { ProgressView().tint(Theme.paper) }
                if let failure {
                    VStack(spacing: 12) {
                        Text(failure).font(.footnote.weight(.semibold)).foregroundStyle(Theme.redPen)
                            .multilineTextAlignment(.center)
                        Button("Újra") { self.failure = nil; pkce = .random(); state = PKCE.randomToken(16) }
                            .buttonStyle(.borderedProminent).tint(Theme.highlighter).foregroundStyle(Theme.ink)
                    }
                    .padding(20).background(Theme.inkRaised).padding(24)
                }
            }
            .navigationTitle("KRÉTA belépés")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Mégse") { dismiss() } }
            }
        }
    }
}

private struct KretaWebView: UIViewRepresentable {
    let url: URL
    let expectedState: String
    @Binding var loading: Bool
    var onCode: (String) -> Void
    var onFailure: (String) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        // Fresh, throw-away cookie jar for every login: nothing of the KRÉTA session stays in the web view.
        config.websiteDataStore = .nonPersistent()
        let web = WKWebView(frame: .zero, configuration: config)
        web.navigationDelegate = context.coordinator
        web.isOpaque = false
        web.backgroundColor = .clear
        context.coordinator.lastURL = url
        web.load(URLRequest(url: url))
        Task { await DebugLog.shared.add(.auth, "KRÉTA bejelentkező oldal megnyitva", "idp.e-kreta.hu/Account/Login") }
        return web
    }

    func updateUIView(_ web: WKWebView, context: Context) {
        context.coordinator.parent = self
        if context.coordinator.lastURL != url { // "Újra" made a new PKCE/state
            context.coordinator.lastURL = url
            context.coordinator.done = false
            web.load(URLRequest(url: url))
        }
    }

    @MainActor
    final class Coordinator: NSObject, WKNavigationDelegate {
        var parent: KretaWebView
        var lastURL: URL?
        var done = false
        init(_ parent: KretaWebView) { self.parent = parent }

        func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction) async -> WKNavigationActionPolicy {
            guard let url = action.request.url else { return .allow }
            if IDPClient.isRedirect(url) {
                guard !done else { return .cancel }
                done = true
                if let code = IDPClient.code(fromRedirect: url, expectedState: parent.expectedState) {
                    Task { await DebugLog.shared.add(.auth, "KRÉTA oldal: visszairányítás kóddal") }
                    parent.onCode(code)
                } else {
                    let err = URLComponents(url: url, resolvingAgainstBaseURL: false)?
                        .queryItems?.first { $0.name == "error" }?.value ?? "nincs kód"
                    Task { await DebugLog.shared.add(.warning, "KRÉTA oldal: visszairányítás kód nélkül", err) }
                    parent.onFailure("A KRÉTA nem adott belépési kódot (\(err)).")
                }
                return .cancel
            }
            // Only KRÉTA hosts inside the login sheet; anything else (help pages, links) opens in Safari.
            if let host = url.host?.lowercased(), url.scheme == "https", !(host == "e-kreta.hu" || host.hasSuffix(".e-kreta.hu")) {
                UIApplication.shared.open(url, options: [:], completionHandler: nil)
                return .cancel
            }
            return .allow
        }

        func webView(_ webView: WKWebView, didStartProvisionalNavigation navigation: WKNavigation!) { parent.loading = true }
        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            parent.loading = false
            let where_ = (webView.url?.host ?? "") + (webView.url?.path ?? "")
            Task { await DebugLog.shared.add(.auth, "KRÉTA oldal betöltve", where_) }
        }
        func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) { fail(error) }
        func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) { fail(error) }

        private func fail(_ error: Error) {
            parent.loading = false
            let ns = error as NSError
            // Our own cancel of the redirect shows up as "frame load interrupted" (102) / cancelled: not an error.
            if done || ns.code == NSURLErrorCancelled || (ns.domain == "WebKitErrorDomain" && ns.code == 102) { return }
            Task { await DebugLog.shared.add(.warning, "KRÉTA oldal nem töltődött be", "\(ns.domain) \(ns.code): \(ns.localizedDescription)") }
            parent.onFailure("A KRÉTA oldala nem töltődött be: \(ns.localizedDescription)")
        }
    }
}
