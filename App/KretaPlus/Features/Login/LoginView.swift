import SwiftUI
import KretaKit

struct LoginView: View {
    var prefill: Credentials?
    var isReauth = false
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss

    @State private var institutes: [Institute] = []
    @State private var loadingSchools = false
    @State private var schoolError: String?
    @State private var query = ""
    @State private var selected: Institute?
    @State private var manualCode = ""
    @State private var username = ""
    @State private var password = ""
    @State private var busy = false
    @State private var error: String?
    @State private var showWebLogin = false
    @State private var showDebug = false
    @FocusState private var focus: Field?
    enum Field { case search, user, pass, code }

    var body: some View {
        NotebookPage(kind: .lined) {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    header
                    if selected == nil { schoolPicker } else { credentialsForm }
                    if !isReauth { demoButton }
                    debugLink
                }
                .padding(.bottom, 60)
            }
            .scrollDismissesKeyboard(.interactively)
        }
        .task { await loadSchools() }
        .sheet(isPresented: $showWebLogin) {
            if let selected {
                WebLoginView(institute: selected, username: username) { code, pkce in
                    Task { await webSubmit(code: code, pkce: pkce) }
                }
            }
        }
        .sheet(isPresented: $showDebug) {
            NavigationStack {
                DebugView()
                    .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Kész") { showDebug = false } } }
            }
        }
        .onAppear {
            if let p = prefill {
                username = p.username
                selected = Institute(code: p.instituteCode, name: p.instituteCode, city: "")
            }
        }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(isReauth ? "A KRÉTA kidobott" : "e-napló, csak szebben").marginNote(Theme.redPen)
            Text(isReauth ? (webAccount ? "Lépj be újra." : "Jelszó kell.") : "Kréta+")
                .font(KFont.condensed(isReauth ? 64 : 96))
                .foregroundStyle(Theme.paper)
            if isReauth && webAccount {
                Text("Lejárt a KRÉTA munkamenet. Lépj be újra a KRÉTA saját oldalán, és megy tovább a szinkron.")
                    .font(.subheadline).foregroundStyle(Theme.paper.opacity(0.75))
            } else if isReauth {
                Text("A mentett jelszavadat a KRÉTA már nem fogadja el — valószínűleg megváltoztattad. Írd be az újat, és megy tovább a szinkron.")
                    .font(.subheadline).foregroundStyle(Theme.paper.opacity(0.75))
            }
        }
        .padding(.leading, Theme.contentX).padding(.trailing, 24).padding(.top, 40).padding(.bottom, 20)
    }

    private var schoolPicker: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("1. Iskola").font(KFont.semi(22)).foregroundStyle(Theme.paper)
            TextField("", text: $query, prompt: Text("Iskola neve, városa vagy azonosítója").foregroundStyle(Theme.pencil))
                .textInputAutocapitalization(.never).autocorrectionDisabled()
                .focused($focus, equals: .search)
                .padding(12).background(Theme.inkRaised).foregroundStyle(Theme.paper)
                .overlay(Rectangle().frame(height: 2).foregroundStyle(Theme.highlighter), alignment: .bottom)
                .accessibilityIdentifier("schoolSearch")
            if loadingSchools { ProgressView().tint(Theme.paper).padding(.vertical, 8) }
            if let schoolError {
                Text(schoolError).font(.footnote).foregroundStyle(Theme.redPen)
                Text("Add meg kézzel az intézmény azonosítóját (pl. klik012345001) — megtalálod az intezmenykereso.e-kreta.hu oldalon.")
                    .font(.footnote).foregroundStyle(Theme.paper.opacity(0.7))
                HStack {
                    TextField("", text: $manualCode, prompt: Text("intézményazonosító").foregroundStyle(Theme.pencil))
                        .textInputAutocapitalization(.never).autocorrectionDisabled()
                        .padding(10).background(Theme.inkRaised).foregroundStyle(Theme.paper)
                    Button("Tovább") { selected = Institute(code: manualCode.trimmingCharacters(in: .whitespaces).lowercased(), name: manualCode, city: "") }
                        .buttonStyle(.borderedProminent).disabled(manualCode.count < 3)
                }
            }
            ForEach(InstituteDirectory.search(query, in: institutes, limit: query.isEmpty ? 0 : 30)) { inst in
                Button { selected = inst; focus = .user } label: {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(inst.name).font(.body.weight(.semibold)).foregroundStyle(Theme.paper).multilineTextAlignment(.leading)
                        Text("\(inst.city) · \(inst.code)").marginNote(size: 11)
                    }
                    .padding(.vertical, 8).frame(maxWidth: .infinity, alignment: .leading)
                }
                Divider().overlay(Theme.pencil.opacity(0.3))
            }
        }
        .padding(.leading, Theme.contentX).padding(.trailing, 24)
    }

    private var credentialsForm: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading) {
                    Text(selected?.name ?? "").font(KFont.semi(20)).foregroundStyle(Theme.paper)
                    Text(selected?.code ?? "").marginNote(size: 11)
                }
                Spacer()
                if !isReauth { Button("Másik iskola") { selected = nil }.font(.footnote).tint(Theme.highlighter) }
            }
            Text("2. Belépés").font(KFont.semi(22)).foregroundStyle(Theme.paper).padding(.top, 10)
            TextField("", text: $username, prompt: Text("Felhasználónév (oktatási azonosító)").foregroundStyle(Theme.pencil))
                .textContentType(.username).keyboardType(.asciiCapable)
                .textInputAutocapitalization(.never).autocorrectionDisabled()
                .focused($focus, equals: .user)
                .padding(12).background(Theme.inkRaised).foregroundStyle(Theme.paper)
            SecureField("", text: $password, prompt: Text("Jelszó").foregroundStyle(Theme.pencil))
                .textContentType(.password)
                .focused($focus, equals: .pass)
                .padding(12).background(Theme.inkRaised).foregroundStyle(Theme.paper)
                .onSubmit { Task { await submit() } }
            if let error {
                Text(error).font(.footnote.weight(.semibold)).foregroundStyle(Theme.redPen)
                    .padding(.vertical, 4)
            }
            Button { Task { await submit() } } label: {
                HStack {
                    if busy { ProgressView().tint(Theme.ink) }
                    Text(busy ? "Belépés…" : "Belépés").font(.headline)
                }
                .frame(maxWidth: .infinity).padding(.vertical, 14)
                .background(Theme.highlighter).foregroundStyle(Theme.ink)
                .clipShape(RoundedRectangle(cornerRadius: 3))
                .shadow(color: .black.opacity(0.5), radius: 0, x: 0, y: 3)
            }
            .disabled(busy || username.isEmpty || password.isEmpty)
            Button { error = nil; showWebLogin = true } label: {
                VStack(spacing: 2) {
                    Text("Belépés a KRÉTA saját oldalán").font(.headline)
                    Text("ha a fenti nem megy — itt a KRÉTA kéri a jelszót, nem mi").font(.caption2)
                }
                .frame(maxWidth: .infinity).padding(.vertical, 10)
                .foregroundStyle(Theme.paper)
                .overlay(RoundedRectangle(cornerRadius: 3).stroke(Theme.highlighter, lineWidth: 1.5))
            }
            .disabled(busy)
            .accessibilityIdentifier("webLoginButton")
            Text("A jelszavad csak ennek az iPhone-nak a kulcskarikájában (Keychain) van. Arra kell, hogy ha a KRÉTA egyszer kidob, a Kréta+ csendben vissza tudjon lépni helyetted.")
                .font(.footnote).foregroundStyle(Theme.paper.opacity(0.6)).padding(.top, 6)
        }
        .padding(.leading, Theme.contentX).padding(.trailing, 24)
    }

    private var demoButton: some View {
        Button { model.startDemo() } label: {
            VStack(alignment: .leading, spacing: 4) {
                Text("Csak nézelődöm").font(KFont.semi(20))
                Text("Demó: egy kitalált diák teljes tanéve, Wrappeddel együtt.").font(.footnote)
            }
            .foregroundStyle(Theme.ink)
            .paperSlip(id: "demo-button", tape: Theme.highlighter)
        }
        .buttonStyle(.plain)
        .padding(.leading, Theme.contentX).padding(.trailing, 32).padding(.top, 40)
        .accessibilityIdentifier("demoButton")
    }

    private func loadSchools() async {
        guard institutes.isEmpty else { return }
        loadingSchools = true
        defer { loadingSchools = false }
        if let cached = Shared.files.load([Institute].self, from: "institutes.json"), !cached.isEmpty { institutes = cached }
        do {
            let list = try await InstituteDirectory(transport: URLSessionTransport()).fetchAll()
            institutes = list
            Shared.files.save(list, as: "institutes.json")
        } catch {
            if institutes.isEmpty {
                schoolError = "Az iskolalista most nem érhető el."
                await DebugLog.shared.add(.warning, "Iskolalista: \(error)")
            }
        }
    }

    private func submit() async {
        guard let selected else { return }
        busy = true; error = nil
        defer { busy = false }
        do {
            try await model.signIn(institute: selected, username: username, password: password)
            password = ""
            if isReauth { dismiss() }
        } catch AuthError.invalidCredentials {
            error = "A KRÉTA szerint hibás a felhasználónév vagy a jelszó. Ha biztosan jó, próbáld a „Belépés a KRÉTA saját oldalán” gombot."
        } catch {
            await DebugLog.shared.add(.warning, "Háttér-bejelentkezés sikertelen", "\(error)")
            self.error = "A háttérben nem sikerült belépni (\(error)). Lépj be a KRÉTA saját oldalán — lent a gomb."
        }
    }

    private func webSubmit(code: String, pkce: PKCE) async {
        guard let selected else { return }
        busy = true; error = nil
        defer { busy = false }
        do {
            try await model.completeWebLogin(institute: selected, typedUsername: username, code: code, pkce: pkce)
            password = ""
            if isReauth { dismiss() }
        } catch {
            await DebugLog.shared.add(.warning, "KRÉTA oldali belépés: tokencsere sikertelen", "\(error)")
            self.error = "A KRÉTA oldalán sikerült, de a belépés befejezése nem (\(error)). A részletek a Hibakereső naplóban."
        }
    }

    /// An account that logged in on KRÉTA's page has no stored password.
    private var webAccount: Bool { prefill.map { $0.password.isEmpty } ?? false }

    private var debugLink: some View {
        Button { showDebug = true } label: {
            Label("Hibakereső napló", systemImage: "ladybug").font(.footnote)
        }
        .tint(Theme.pencil)
        .padding(.leading, Theme.contentX).padding(.top, 28)
        .accessibilityIdentifier("loginDebugLink")
    }
}
