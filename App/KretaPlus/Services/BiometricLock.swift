import SwiftUI
import LocalAuthentication

/// Optional Face ID lock, shown over the app when it comes to the foreground.
@MainActor
@Observable
final class BiometricLock {
    var locked = false
    var enabled: Bool { UserDefaults.standard.bool(forKey: "faceIDLock") }

    func lockIfNeeded() { if enabled { locked = true } }

    func unlock() {
        let ctx = LAContext()
        var error: NSError?
        guard ctx.canEvaluatePolicy(.deviceOwnerAuthentication, error: &error) else { locked = false; return }
        ctx.evaluatePolicy(.deviceOwnerAuthentication, localizedReason: "Kréta+ feloldása") { ok, _ in
            Task { @MainActor in if ok { self.locked = false } }
        }
    }
}

struct LockScreen: View {
    var lock: BiometricLock
    var body: some View {
        ZStack {
            Theme.ink.ignoresSafeArea()
            GridPaper().ignoresSafeArea()
            VStack(alignment: .leading, spacing: 18) {
                Text("Zárva.").font(KFont.condensed(88)).foregroundStyle(Theme.paper)
                Text("A jegyeid csak a tieid.").font(KFont.semi(20)).foregroundStyle(Theme.paper.opacity(0.7))
                Button { lock.unlock() } label: {
                    Label("Feloldás", systemImage: "faceid").font(.headline)
                        .padding(.horizontal, 18).padding(.vertical, 12)
                        .background(Theme.highlighter).foregroundStyle(Theme.ink)
                        .clipShape(RoundedRectangle(cornerRadius: 3))
                }
            }
            .padding(.leading, Theme.contentX)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .onAppear { lock.unlock() }
    }
}
