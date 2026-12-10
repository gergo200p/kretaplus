import SwiftUI
import PhotosUI
import KretaKit

struct TestRadarView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        NavigationStack {
            NotebookPage(kind: .grid) {
                ScrollView {
                    if let s = model.snapshot {
                        let today = KretaDate.startOfDay(model.now)
                        let upcoming = s.tests.filter { $0.date >= today }.sorted { $0.date < $1.date }
                        let past = s.tests.filter { $0.date < today }.sorted { $0.date > $1.date }.prefix(12)
                        VStack(alignment: .leading, spacing: 0) {
                            VStack(alignment: .leading, spacing: 0) {
                                Text("radar · \(upcoming.count) közelgő").marginNote(Theme.redPen)
                                Text("Számonkérés").font(KFont.condensed(56)).foregroundStyle(Theme.paper)
                                    .lineLimit(1).minimumScaleFactor(0.6)
                            }
                            .padding(.leading, Theme.contentX).padding(.trailing, 18).padding(.top, 8)

                            if upcoming.isEmpty {
                                EmptyNote(text: "Nincs bejelentett számonkérés. Gyanús, de elfogadjuk.")
                            }
                            RadarStrip(tests: upcoming, now: model.now).padding(.vertical, 12)
                            VStack(alignment: .leading, spacing: 26) {
                                ForEach(upcoming) { t in
                                    NavigationLink(value: t.id) { NextTestSlip(test: t, now: model.now) }.buttonStyle(.plain)
                                        .accessibilityIdentifier("testRow")
                                }
                            }
                            .padding(.leading, Theme.contentX).padding(.trailing, 28).padding(.top, 10)

                            if !past.isEmpty {
                                SectionHeader(title: "Már megvolt")
                                ForEach(Array(past)) { t in PastTestRow(test: t, grade: matchingGrade(t, in: s)) }
                            }
                            Color.clear.frame(height: 40)
                        }
                        .navigationDestination(for: String.self) { id in
                            if let t = s.tests.first(where: { $0.id == id }) { TestDetailView(test: t) }
                        }
                    }
                }
                .refreshable { await model.sync(reason: "lehúzás") }
            }
            .toolbar(.hidden, for: .navigationBar)
        }
    }

    func matchingGrade(_ t: AnnouncedTest, in s: Snapshot) -> Grade? {
        s.grades.filter { $0.subject.key == t.subject.key && $0.date >= t.date && $0.date <= KretaDate.addDays(14, to: t.date) }
            .min { $0.date < $1.date }
    }
}

/// A 21-day ruler; tests are dropped on it as subject-coloured pins.
private struct RadarStrip: View {
    let tests: [AnnouncedTest]
    let now: Date
    var body: some View {
        let days = 21
        GeometryReader { geo in
            let w = geo.size.width - Theme.contentX - 18
            ZStack(alignment: .topLeading) {
                Rectangle().fill(Theme.paper.opacity(0.4)).frame(width: w, height: 1).offset(y: 30)
                ForEach(0..<days, id: \.self) { d in
                    let x = w * CGFloat(d) / CGFloat(days - 1)
                    Rectangle().fill(Theme.paper.opacity(d % 7 == 0 ? 0.6 : 0.25)).frame(width: 1, height: d % 7 == 0 ? 12 : 6).offset(x: x, y: 30 - (d % 7 == 0 ? 6 : 3))
                    if d % 7 == 0 {
                        Text(d == 0 ? "ma" : "+\(d)").font(.caption2.monospacedDigit()).foregroundStyle(Theme.pencil).offset(x: x - 4, y: 40)
                    }
                }
                // Same-day tests stack upwards as dots; names live in the list below (no colliding labels).
                let byDay = Dictionary(grouping: tests.filter { (0..<days).contains(KretaDate.daysBetween(now, $0.date)) },
                                       by: { KretaDate.daysBetween(now, $0.date) })
                ForEach(byDay.keys.sorted(), id: \.self) { d in
                    let x = w * CGFloat(d) / CGFloat(days - 1)
                    ForEach(Array((byDay[d] ?? []).enumerated()), id: \.element.id) { i, t in
                        Circle().fill(SubjectPalette.color(t.subject.key)).frame(width: 14, height: 14)
                            .overlay(Circle().stroke(Theme.ink, lineWidth: 2))
                            .offset(x: x - 7, y: 23 - CGFloat(i) * 12)
                    }
                }
            }
            .padding(.leading, Theme.contentX)
        }
        .frame(height: 64)
        .padding(.top, 8)
        .accessibilityHidden(true)
    }
}

private struct PastTestRow: View {
    let test: AnnouncedTest
    let grade: Grade?
    var body: some View {
        HStack(spacing: 12) {
            Text(KretaDate.dayLabel(test.date, weekday: false)).font(.caption.monospacedDigit()).foregroundStyle(Theme.pencil)
                .frame(width: Theme.marginX - 4, alignment: .trailing)
            RoundedRectangle(cornerRadius: 1).fill(SubjectPalette.color(test.subject.key)).frame(width: 4, height: 30)
            VStack(alignment: .leading, spacing: 2) {
                Text(test.subject.name).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.paper.opacity(0.8))
                Text(test.topic.isEmpty ? test.mode : test.topic).font(.caption).foregroundStyle(Theme.paper.opacity(0.5))
            }
            Spacer()
            if let g = grade { CircledGrade(text: gradeText(g), size: 24, seed: g.id.count, animate: false) }
        }
        .padding(.vertical, 6).padding(.trailing, 18)
    }
}

struct TestDetailView: View {
    let test: AnnouncedTest
    @Environment(AppModel.self) private var model
    @State private var note = ""
    @State private var photos: [PhotosPickerItem] = []
    @State private var images: [(String, UIImage)] = []
    @AppStorage("revisionDone") private var revisionDoneRaw = ""

    var body: some View {
        let color = SubjectPalette.color(test.subject.key)
        let days = KretaDate.daysBetween(model.now, test.date)
        let plan = RevisionPlanner.plan(for: test, now: model.now, otherTests: model.snapshot?.tests ?? [])
        NotebookPage(kind: .lined) {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    VStack(alignment: .leading, spacing: 0) {
                        Text(test.mode).marginNote(Theme.redPen)
                        Text(test.subject.name).font(KFont.condensed(52)).foregroundStyle(Theme.paper).lineLimit(2).minimumScaleFactor(0.6)
                        if !test.topic.isEmpty { Text(test.topic).font(KFont.semi(22)).foregroundStyle(color) }
                        HStack(alignment: .firstTextBaseline, spacing: 8) {
                            Text("\(max(0, days))").font(KFont.condensed(120)).foregroundStyle(Theme.highlighter).monospacedDigit()
                                .contentTransition(.numericText())
                            Text(days <= 0 ? "ma van" : "nap van hátra").font(KFont.semi(20)).foregroundStyle(Theme.paper)
                        }
                        Text("\(KretaDate.dayLabel(test.date))\(test.lessonNumber.map { ", \($0). óra" } ?? "") · \(test.teacher)").font(.subheadline).foregroundStyle(Theme.paper.opacity(0.7))
                    }
                    .padding(.leading, Theme.contentX).padding(.trailing, 18).padding(.top, 8)

                    SectionHeader(title: "Ismétlési terv", trailing: plan.isEmpty ? nil : "\(plan.reduce(0) { $0 + $1.minutes }) perc")
                    if plan.isEmpty {
                        EmptyNote(text: days <= 0 ? "Ma már csak a mély levegő segít." : "Holnap lesz. Egy gyors átnézés belefér.")
                    }
                    ForEach(plan) { session in
                        let done = revisionDone.contains(session.id)
                        Button { toggle(session.id) } label: {
                            HStack(alignment: .top, spacing: 12) {
                                Text(KretaDate.dayLabel(session.day, weekday: false)).font(.caption.monospacedDigit()).foregroundStyle(Theme.pencil)
                                    .frame(width: Theme.marginX - 4, alignment: .trailing)
                                Image(systemName: done ? "checkmark.square.fill" : "square").foregroundStyle(done ? Theme.redPen : Theme.paper.opacity(0.6))
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(session.task).font(.subheadline).foregroundStyle(Theme.paper.opacity(done ? 0.4 : 0.95))
                                        .strikethrough(done, color: Theme.redPen)
                                        .multilineTextAlignment(.leading)
                                    Text("\(session.minutes) perc").marginNote(size: 10)
                                }
                                Spacer()
                            }
                            .padding(.vertical, 7).padding(.trailing, 18)
                        }
                        .buttonStyle(.plain)
                    }

                    SectionHeader(title: "Jegyzet és fotók")
                    VStack(alignment: .leading, spacing: 10) {
                        TextField("pl. a 4. feladattípus biztos lesz", text: $note, axis: .vertical)
                            .lineLimit(3...8).font(.body).foregroundStyle(Theme.ink)
                            .onChange(of: note) { _, v in var a = model.attachment(for: test.id); a.note = v; model.setAttachment(a, for: test.id) }
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 10) {
                                ForEach(images, id: \.0) { item in
                                    Image(uiImage: item.1).resizable().scaledToFill().frame(width: 92, height: 120).clipped()
                                        .overlay(alignment: .top) { WashiTape(color: color, width: 40).offset(y: -6) }
                                        .rotationEffect(slipAngle(item.0, range: 3))
                                        .contextMenu { Button("Törlés", role: .destructive) { remove(item.0) } }
                                }
                                PhotosPicker(selection: $photos, maxSelectionCount: 6, matching: .images) {
                                    VStack(spacing: 6) {
                                        Image(systemName: "photo.badge.plus").font(.title2)
                                        Text("Fotó a füzetből").font(.caption2)
                                    }
                                    .foregroundStyle(Theme.ink.opacity(0.7))
                                    .frame(width: 92, height: 120)
                                    .overlay(RoundedRectangle(cornerRadius: 2).stroke(style: StrokeStyle(lineWidth: 1.5, dash: [5, 4])).foregroundStyle(Theme.ink.opacity(0.4)))
                                }
                            }
                            .padding(.vertical, 8)
                        }
                    }
                    .paperSlip(id: "note-\(test.id)", tape: color, tilt: 0.6)
                    .padding(.leading, Theme.contentX).padding(.trailing, 24)
                    Color.clear.frame(height: 40)
                }
            }
        }
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { load() }
        .onChange(of: photos) { _, items in Task { await importPhotos(items) } }
    }

    private var revisionDone: Set<String> { Set(revisionDoneRaw.split(separator: "|").map(String.init)) }
    private func toggle(_ id: String) {
        var s = revisionDone
        if s.contains(id) { s.remove(id) } else { s.insert(id); Haptics.shared.tick() }
        revisionDoneRaw = s.sorted().joined(separator: "|")
    }

    private var dir: URL {
        let d = Shared.files.url("test-photos")
        try? FileManager.default.createDirectory(at: d, withIntermediateDirectories: true)
        return d
    }

    private func load() {
        let a = model.attachment(for: test.id)
        note = a.note
        images = a.photoFiles.compactMap { f in UIImage(contentsOfFile: dir.appendingPathComponent(f).path).map { (f, $0) } }
    }

    private func importPhotos(_ items: [PhotosPickerItem]) async {
        var a = model.attachment(for: test.id)
        for item in items {
            guard let data = try? await item.loadTransferable(type: Data.self), let img = UIImage(data: data),
                  let jpg = img.jpegData(compressionQuality: 0.7) else { continue }
            let name = "\(test.id)-\(UUID().uuidString.prefix(8)).jpg"
            try? jpg.write(to: dir.appendingPathComponent(name), options: .completeFileProtection)
            a.photoFiles.append(name)
        }
        model.setAttachment(a, for: test.id)
        photos = []
        load()
    }

    private func remove(_ name: String) {
        var a = model.attachment(for: test.id)
        a.photoFiles.removeAll { $0 == name }
        try? FileManager.default.removeItem(at: dir.appendingPathComponent(name))
        model.setAttachment(a, for: test.id)
        load()
    }
}
