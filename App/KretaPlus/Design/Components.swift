import SwiftUI
import KretaKit

/// Huge screen title, top-left, overlapping the grid.
struct PageTitle: View {
    var title: String
    var note: String?
    @Environment(\.colorScheme) private var scheme
    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            if let note { Text(note).marginNote() }
            Text(title)
                .font(KFont.condensed(54))
                .foregroundStyle(Theme.pageText(scheme))
                .minimumScaleFactor(0.6)
                .lineLimit(1)
                .accessibilityAddTraits(.isHeader)
        }
        .padding(.leading, Theme.contentX)
        .padding(.trailing, 20)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// Section header written in the margin + a pen underline.
struct SectionHeader: View {
    var title: String
    var trailing: String? = nil
    @Environment(\.colorScheme) private var scheme
    var body: some View {
        HStack(alignment: .firstTextBaseline) {
            Text(title)
                .font(KFont.semi(22))
                .foregroundStyle(Theme.pageText(scheme))
                .accessibilityAddTraits(.isHeader)
            Spacer()
            if let trailing { Text(trailing).marginNote() }
        }
        .padding(.leading, Theme.contentX)
        .padding(.trailing, 20)
        .padding(.top, 22)
        .padding(.bottom, 6)
    }
}

/// Sync status sticker: "Szinkron: 12 perce" or a red warning.
struct SyncBadge: View {
    var status: SyncStatus
    var syncing: Bool
    var isDemo: Bool
    var onTap: () -> Void = {}

    var body: some View {
        TimelineView(.periodic(from: .now, by: 30)) { tl in
            let health = status.health(now: tl.date)
            Button(action: onTap) {
                HStack(spacing: 6) {
                    if syncing {
                        ProgressView().controlSize(.mini).tint(Theme.ink)
                        Text("Szinkron…")
                    } else if isDemo {
                        Text("Demó mód")
                    } else {
                        switch health {
                        case .fresh: Text(status.label(now: tl.date))
                        case .stale: Image(systemName: "exclamationmark.triangle.fill"); Text("Régi adat · \(status.label(now: tl.date))")
                        case .failing: Image(systemName: "exclamationmark.triangle.fill"); Text("Nem sikerült frissíteni")
                        case .never: Text("Még nem volt szinkron")
                        }
                    }
                }
                .font(.caption.weight(.semibold))
                .foregroundStyle(!isDemo && (health == .failing || health == .stale) ? Theme.paper : Theme.ink)
                .padding(.horizontal, 10).padding(.vertical, 6)
                .background(health == .failing || health == .stale ? (isDemo ? Theme.highlighter : Theme.redPen) : Theme.highlighter)
                .clipShape(RoundedRectangle(cornerRadius: 3))
                .shadow(color: .black.opacity(0.4), radius: 0, x: 0, y: 2)
                .rotationEffect(.degrees(-2))
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("syncBadge")
            .accessibilityHint("Részletek a hibakereső naplóban")
        }
    }
}

/// Subject colour bar + name, used in rows.
struct SubjectTag: View {
    var name: String
    var key: String
    var body: some View {
        HStack(spacing: 6) {
            RoundedRectangle(cornerRadius: 1).fill(SubjectPalette.color(key)).frame(width: 4, height: 14)
            Text(name).marginNote(size: 11)
        }
    }
}

/// Empty state in the student's voice.
struct EmptyNote: View {
    var text: String
    @Environment(\.colorScheme) private var scheme
    var body: some View {
        Text(text)
            .font(KFont.semi(20))
            .foregroundStyle(Theme.pageText(scheme).opacity(0.75))
            .padding(.leading, Theme.contentX)
            .padding(.trailing, 40)
            .padding(.vertical, 24)
            .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// Grade color: 5 green-ish? No — DESIGN: grades are red pen. Value only changes the weight.
func gradeText(_ g: Grade) -> String { g.value.map(String.init) ?? String(g.textValue.prefix(3)) }
