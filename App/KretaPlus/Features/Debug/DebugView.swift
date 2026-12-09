import SwiftUI
import KretaKit

/// Copyable request/response log. Passwords, tokens and auth codes are redacted at write time.
struct DebugView: View {
    @Environment(AppModel.self) private var model
    @State private var entries: [DebugEntry] = []
    @State private var expanded: Set<UUID> = []
    @State private var copied = false
    @State private var exportText = ""

    var body: some View {
        NotebookPage(kind: .plain) {
            List {
                Section {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("jelszavak és tokenek kitakarva").marginNote(Theme.redPen)
                        Text("Hibakereső").font(KFont.condensed(48)).foregroundStyle(Theme.paper)
                        statusBlock
                    }
                    .listRowBackground(Color.clear)
                    HStack {
                        Button { UIPasteboard.general.string = exportText; copied = true; Haptics.shared.tick() } label: {
                            Label(copied ? "Kimásolva" : "Másolás", systemImage: copied ? "checkmark" : "doc.on.doc")
                        }
                        .buttonStyle(.borderedProminent).tint(Theme.highlighter).foregroundStyle(Theme.ink)
                        .accessibilityIdentifier("copyLog")
                        ShareLink(item: exportText, subject: Text("Kréta+ napló")) { Label("Küldés", systemImage: "square.and.arrow.up") }
                            .buttonStyle(.bordered)
                        Spacer()
                        Button(role: .destructive) { Task { await DebugLog.shared.clear(); await reload() } } label: { Image(systemName: "trash") }
                    }
                    .listRowBackground(Color.clear)
                }
                Section("\(entries.count) bejegyzés") {
                    ForEach(entries.reversed()) { e in
                        VStack(alignment: .leading, spacing: 4) {
                            HStack(alignment: .firstTextBaseline) {
                                Text(e.kind.rawValue.uppercased()).font(KFont.note(10)).foregroundStyle(color(e.kind))
                                Text(e.title).font(.caption.weight(.semibold)).foregroundStyle(Theme.paper).lineLimit(expanded.contains(e.id) ? nil : 2)
                                Spacer()
                                Text(KretaDate.time(e.date)).font(.caption2.monospacedDigit()).foregroundStyle(Theme.pencil)
                            }
                            if expanded.contains(e.id), !e.detail.isEmpty {
                                Text(e.detail).font(.system(size: 11, design: .monospaced)).foregroundStyle(Theme.paper.opacity(0.85)).textSelection(.enabled)
                            }
                        }
                        .contentShape(Rectangle())
                        .onTapGesture { if expanded.contains(e.id) { expanded.remove(e.id) } else { expanded.insert(e.id) } }
                        .listRowBackground(Theme.inkRaised)
                    }
                }
            }
            .scrollContentBackground(.hidden)
        }
        .navigationBarTitleDisplayMode(.inline)
        .task { await reload() }
        .refreshable { await reload() }
    }

    private var statusBlock: some View {
        let s = model.status
        return VStack(alignment: .leading, spacing: 2) {
            Text(s.label(now: model.now)).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.paper)
            if let a = s.lastAttempt { Text("Utolsó próbálkozás: \(KretaDate.dayLabel(a, weekday: false)) \(KretaDate.time(a))").font(.caption).foregroundStyle(Theme.pencil) }
            if let e = s.lastError { Text("Hiba: \(e)").font(.caption).foregroundStyle(Theme.redPen) }
            if s.consecutiveFailures > 0 { Text("Egymás utáni sikertelen szinkron: \(s.consecutiveFailures)").font(.caption).foregroundStyle(Theme.redPen) }
            Text("Fiók: \(model.currentAccount?.displayName ?? "–") · \(model.currentAccount?.instituteCode ?? "")").font(.caption).foregroundStyle(Theme.pencil)
        }
    }

    private func color(_ k: DebugEntry.Kind) -> Color {
        switch k {
        case .warning: return Theme.redPen
        case .auth: return Theme.highlighter
        case .sync: return SubjectPalette.hex(0x3DDC97)
        default: return Theme.pencil
        }
    }

    private func reload() async {
        entries = await DebugLog.shared.entries
        let header = "Kréta+ debug log — \(Date())\nSzinkron: \(model.status.label(now: model.now))\nHiba: \(model.status.lastError ?? "nincs")\n\n"
        exportText = header + (await DebugLog.shared.exportText())
        copied = false
    }
}
