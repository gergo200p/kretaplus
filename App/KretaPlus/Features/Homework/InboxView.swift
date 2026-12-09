import SwiftUI
import KretaKit

/// "Füzet" tab: homework, absences, messages, notes.
struct InboxView: View {
    enum Section: String, CaseIterable, Identifiable { case homework = "Házi", absences = "Hiányzás", messages = "Üzenetek", notes = "Feljegyzés"; var id: String { rawValue } }
    @State private var section: Section = .homework
    @Environment(AppModel.self) private var model

    var body: some View {
        NavigationStack {
            NotebookPage(kind: .lined) {
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        VStack(alignment: .leading, spacing: 0) {
                            Text("füzet").marginNote(Theme.redPen)
                            Text(section.rawValue).font(KFont.condensed(56)).foregroundStyle(Theme.paper)
                                .contentTransition(.opacity)
                        }
                        .padding(.leading, Theme.contentX).padding(.top, 8)
                        Picker("Rész", selection: $section) {
                            ForEach(Section.allCases) { s in Text(s.rawValue).tag(s) }
                        }
                        .pickerStyle(.segmented)
                        .padding(.leading, Theme.contentX).padding(.trailing, 18).padding(.vertical, 10)
                        .accessibilityIdentifier("inboxPicker")

                        if let s = model.snapshot {
                            switch section {
                            case .homework: HomeworkList(snapshot: s)
                            case .absences: AbsencesOverview(snapshot: s)
                            case .messages: MessagesList(snapshot: s)
                            case .notes: NotesList(snapshot: s)
                            }
                        }
                        Color.clear.frame(height: 40)
                    }
                }
                .refreshable { await model.sync(reason: "lehúzás") }
            }
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(for: Message.self) { MessageDetail(message: $0) }
        }
    }
}

// MARK: Homework

struct HomeworkList: View {
    let snapshot: Snapshot
    @Environment(AppModel.self) private var model
    @State private var exportResult: String?
    @State private var showDone = false

    var body: some View {
        let today = KretaDate.startOfDay(model.now)
        let open = snapshot.homework.filter { $0.dueAt >= today }.sorted { $0.dueAt < $1.dueAt }
        let visible = showDone ? open : open.filter { !model.doneHomework.contains($0.id) }
        let groups = Dictionary(grouping: visible, by: { KretaDate.startOfDay($0.dueAt) }).sorted { $0.key < $1.key }
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 10) {
                Button {
                    Task {
                        do {
                            let n = try await EventExport.exportHomeworkToReminders(open.filter { !model.doneHomework.contains($0.id) })
                            exportResult = "\(n) házi bekerült az Emlékeztetőkbe."
                        } catch { exportResult = error.localizedDescription }
                    }
                } label: { Label("Emlékeztetőkbe", systemImage: "checklist").font(.caption.weight(.semibold)) }
                .buttonStyle(.bordered).tint(Theme.highlighter)
                Toggle("Kész is", isOn: $showDone).toggleStyle(.button).font(.caption.weight(.semibold)).tint(Theme.pencil)
                Spacer()
            }
            .padding(.leading, Theme.contentX).padding(.bottom, 6)
            if let exportResult { Text(exportResult).font(.caption).foregroundStyle(Theme.highlighter).padding(.leading, Theme.contentX) }

            if visible.isEmpty {
                EmptyNote(text: open.isEmpty ? "Nincs házi. Gyanús, de elfogadjuk." : "Minden kész. Mehet a Netflix.")
            }
            ForEach(groups, id: \.key) { day, items in
                SectionHeader(title: dueLabel(day, today: today), trailing: "\(items.count) db")
                ForEach(items) { h in HomeworkRow(hw: h) }
            }
        }
    }

    func dueLabel(_ d: Date, today: Date) -> String {
        switch KretaDate.daysBetween(today, d) {
        case 0: return "Mára"
        case 1: return "Holnapra"
        default: return KretaDate.dayLabel(d).capitalized
        }
    }
}

struct HomeworkRow: View {
    let hw: Homework
    @Environment(AppModel.self) private var model
    var body: some View {
        let done = model.doneHomework.contains(hw.id)
        HStack(alignment: .top, spacing: 0) {
            Button {
                withAnimation(.snappy) { model.toggleHomework(hw.id) }
                if !done { Haptics.shared.tick() }
            } label: {
                ZStack {
                    RoundedRectangle(cornerRadius: 2).stroke(Theme.paper.opacity(0.6), lineWidth: 1.5).frame(width: 22, height: 22)
                    if done {
                        Path { p in p.move(to: .init(x: 3, y: 12)); p.addLine(to: .init(x: 9, y: 19)); p.addLine(to: .init(x: 24, y: -2)) }
                            .stroke(Theme.redPen, style: StrokeStyle(lineWidth: 3, lineCap: .round, lineJoin: .round))
                            .frame(width: 22, height: 22)
                    }
                }
                .frame(width: Theme.marginX, height: 30)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(done ? "Kész, visszavonás" : "Megjelölés készként")
            .padding(.trailing, Theme.contentX - Theme.marginX - 4)

            VStack(alignment: .leading, spacing: 4) {
                SubjectTag(name: hw.subject.name, key: hw.subject.key)
                Text(hw.text).font(.body).foregroundStyle(Theme.paper.opacity(done ? 0.4 : 0.95))
                    .strikethrough(done, color: Theme.redPen)
                Text(hw.teacher).font(.caption).foregroundStyle(Theme.pencil)
            }
            Spacer(minLength: 0)
        }
        .padding(.vertical, 10).padding(.trailing, 18)
    }
}

// MARK: Absences

struct AbsencesOverview: View {
    let snapshot: Snapshot
    @Environment(AppModel.self) private var model

    var body: some View {
        let year = BreakCountdown.schoolYear(containing: model.now)
        let list = snapshot.absences.filter { year.contains($0.date) }
        let missed = list.filter { $0.kind == .absence }
        let lates = list.filter { $0.kind == .late }
        let pending = missed.filter { $0.justification == .pending }.count
        let unjust = missed.filter { $0.justification == .unjustified }.count
        let bySubject = Dictionary(grouping: missed.compactMap { $0.subject }, by: \.key).map { ($0.value[0], $0.value.count) }.sorted { $0.1 > $1.1 }
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .lastTextBaseline, spacing: 10) {
                Text("\(missed.count)").font(KFont.condensed(110)).foregroundStyle(Theme.paper)
                VStack(alignment: .leading) {
                    Text("hiányzott óra").font(KFont.semi(20)).foregroundStyle(Theme.paper)
                    Text("ebben a tanévben").marginNote()
                }
            }
            .padding(.leading, Theme.contentX)
            HStack(spacing: 12) {
                stat("\(missed.count - pending - unjust)", "igazolt", SubjectPalette.hex(0x3DDC97))
                stat("\(pending)", "igazolandó", Theme.highlighter)
                stat("\(unjust)", "igazolatlan", Theme.redPen)
                stat("\(lates.count)", "késés", Theme.paper)
            }
            .padding(.leading, Theme.contentX).padding(.vertical, 8)
            if pending > 0 {
                Text("\(pending) óra még igazolásra vár. Szólj otthon, mielőtt igazolatlan lesz belőle.")
                    .font(.footnote.weight(.semibold)).foregroundStyle(Theme.highlighter)
                    .padding(.leading, Theme.contentX).padding(.trailing, 24)
            }
            if !bySubject.isEmpty {
                SectionHeader(title: "Tárgyanként")
                ForEach(bySubject.prefix(8), id: \.0.key) { subj, n in
                    HStack(spacing: 10) {
                        Text(subj.name).font(.subheadline).foregroundStyle(Theme.paper).frame(width: 150, alignment: .leading).lineLimit(1)
                        Rectangle().fill(SubjectPalette.color(subj.key)).frame(width: CGFloat(n) / CGFloat(max(1, bySubject[0].1)) * 140, height: 12)
                        Text("\(n)").font(.caption.monospacedDigit()).foregroundStyle(Theme.pencil)
                    }
                    .padding(.leading, Theme.contentX).padding(.vertical, 3)
                }
            }
            SectionHeader(title: "Napló")
            let days = Dictionary(grouping: list, by: { KretaDate.startOfDay($0.date) }).sorted { $0.key > $1.key }
            if days.isEmpty { EmptyNote(text: "Egyetlen hiányzás sem. Ennyi erővel bérelhetnél padot.") }
            ForEach(days.prefix(30), id: \.key) { day, items in
                HStack(alignment: .top, spacing: 12) {
                    Text(KretaDate.dayLabel(day, weekday: false)).font(.caption.monospacedDigit()).foregroundStyle(Theme.pencil)
                        .frame(width: Theme.marginX - 4, alignment: .trailing)
                    VStack(alignment: .leading, spacing: 3) {
                        ForEach(items.sorted { ($0.lessonNumber ?? 0) < ($1.lessonNumber ?? 0) }) { a in
                            HStack(spacing: 6) {
                                Circle().fill(color(a)).frame(width: 7, height: 7)
                                Text("\(a.lessonNumber.map { "\($0). " } ?? "")\(a.subject?.name ?? "óra")").font(.subheadline).foregroundStyle(Theme.paper.opacity(0.9))
                                if a.kind == .late { Text("késés \(a.minutesLate ?? 0) p").marginNote(Theme.highlighter, size: 10) }
                            }
                        }
                    }
                    Spacer()
                }
                .padding(.vertical, 6)
            }
        }
    }

    func color(_ a: Absence) -> Color {
        switch a.justification {
        case .justified: return SubjectPalette.hex(0x3DDC97)
        case .pending: return Theme.highlighter
        case .unjustified: return Theme.redPen
        }
    }

    func stat(_ n: String, _ label: String, _ c: Color) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(n).font(KFont.condensed(30)).foregroundStyle(c)
            Text(label).marginNote(size: 10)
        }
    }
}

// MARK: Messages

struct MessagesList: View {
    let snapshot: Snapshot
    var body: some View {
        if snapshot.messages.isEmpty { EmptyNote(text: "Üres a postaláda. A tanárok most pihennek.") }
        ForEach(snapshot.messages) { m in
            NavigationLink(value: m) {
                HStack(alignment: .top, spacing: 0) {
                    VStack {
                        if !m.isRead { Circle().fill(Theme.redPen).frame(width: 9, height: 9).padding(.top, 6) }
                    }
                    .frame(width: Theme.contentX - 4)
                    VStack(alignment: .leading, spacing: 3) {
                        HStack {
                            Text(m.sender).font(.subheadline.weight(m.isRead ? .regular : .bold)).foregroundStyle(Theme.paper)
                            Spacer()
                            Text(KretaDate.relativePast(from: m.sentAt, now: Date())).font(.caption).foregroundStyle(Theme.pencil)
                        }
                        Text(m.subject).font(.body.weight(m.isRead ? .regular : .semibold)).foregroundStyle(Theme.paper.opacity(0.9)).lineLimit(2)
                            .multilineTextAlignment(.leading)
                        if !m.attachmentNames.isEmpty {
                            Label("\(m.attachmentNames.count) melléklet", systemImage: "paperclip").font(.caption).foregroundStyle(Theme.pencil)
                        }
                    }
                }
                .padding(.vertical, 10).padding(.trailing, 18)
            }
            .accessibilityIdentifier("messageRow")
            .buttonStyle(.plain)
        }
    }
}

struct MessageDetail: View {
    let message: Message
    @State private var full: Message?
    @Environment(AppModel.self) private var model
    var body: some View {
        let m = full ?? message
        NotebookPage(kind: .lined) {
            ScrollView {
                VStack(alignment: .leading, spacing: 10) {
                    Text("\(m.sender)\(m.senderTitle.map { " · \($0)" } ?? "")").marginNote(Theme.redPen)
                    Text(m.subject).font(KFont.display(30)).foregroundStyle(Theme.paper)
                    Text(KretaDate.dayLabel(m.sentAt) + " " + KretaDate.time(m.sentAt)).font(.caption).foregroundStyle(Theme.pencil)
                    if let body = m.body {
                        Text(body).font(.body).foregroundStyle(Theme.ink).textSelection(.enabled)
                            .paperSlip(id: "msg-\(m.id)", tape: Theme.highlighter, tilt: 0.5)
                            .padding(.top, 10)
                    } else {
                        ProgressView().tint(Theme.paper)
                    }
                    ForEach(m.attachmentNames, id: \.self) { a in Label(a, systemImage: "paperclip").font(.caption).foregroundStyle(Theme.pencil) }
                }
                .padding(.leading, Theme.contentX).padding(.trailing, 24).padding(.top, 8)
            }
        }
        .navigationBarTitleDisplayMode(.inline)
        .task { full = await model.loadMessage(message) }
    }
}

// MARK: Notes

struct NotesList: View {
    let snapshot: Snapshot
    var body: some View {
        if snapshot.notes.isEmpty { EmptyNote(text: "Nincs feljegyzés. Se dicséret, se intő — a tökéletes egyensúly.") }
        VStack(alignment: .leading, spacing: 24) {
            ForEach(snapshot.notes) { n in
                VStack(alignment: .leading, spacing: 4) {
                    Text(n.kind).marginNote(Theme.redPen, size: 10)
                    Text(n.title).font(KFont.semi(19)).foregroundStyle(Theme.ink)
                    Text(n.body).font(.subheadline).foregroundStyle(Theme.ink.opacity(0.85))
                    Text("\(n.teacher) · \(KretaDate.dayLabel(n.date, weekday: false))").font(.caption).foregroundStyle(Theme.ink.opacity(0.55))
                }
                .paperSlip(id: n.id, tape: n.kind.lowercased().contains("dics") ? SubjectPalette.hex(0x3DDC97) : Theme.redPen)
            }
        }
        .padding(.leading, Theme.contentX).padding(.trailing, 28).padding(.top, 14)
    }
}
