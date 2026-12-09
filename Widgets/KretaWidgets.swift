import WidgetKit
import SwiftUI
import AppIntents
import KretaKit

@main
struct KretaWidgetBundle: WidgetBundle {
    var body: some Widget {
        TodayWidget()
        HomeworkWidget()
        NextTestWidget()
        TimetableControl()
        LessonLiveActivity()
    }
}

// MARK: Timeline

struct SnapshotEntry: TimelineEntry {
    let date: Date
    let snapshot: WidgetSnapshot?
}

struct SnapshotProvider: TimelineProvider {
    func placeholder(in context: Context) -> SnapshotEntry { SnapshotEntry(date: Date(), snapshot: Self.sample) }
    func getSnapshot(in context: Context, completion: @escaping (SnapshotEntry) -> Void) {
        completion(SnapshotEntry(date: Date(), snapshot: Shared.widgetSnapshot() ?? Self.sample))
    }
    func getTimeline(in context: Context, completion: @escaping (Timeline<SnapshotEntry>) -> Void) {
        let snap = Shared.widgetSnapshot()
        let now = Date()
        // One entry now and one at every lesson boundary today, so "current/next" flips on time.
        var dates: [Date] = [now]
        for l in snap?.lessons ?? [] where l.start > now && l.start < now.addingTimeInterval(86400) { dates.append(l.start); dates.append(l.end) }
        let entries = Array(Set(dates)).sorted().prefix(40).map { SnapshotEntry(date: $0, snapshot: snap) }
        completion(Timeline(entries: entries, policy: .after(now.addingTimeInterval(3600))))
    }

    static var sample: WidgetSnapshot {
        let now = Date()
        return WidgetSnapshot(studentFirstName: "Lili", lessons: [
            .init(id: "1", name: "Matematika", room: "204", teacher: "Kovács Bence", start: now.addingTimeInterval(-600), end: now.addingTimeInterval(2100), number: 2, colorKey: "matematika", cancelled: false, substituted: false),
            .init(id: "2", name: "Angol nyelv", room: "301", teacher: "Nagy Emma", start: now.addingTimeInterval(2700), end: now.addingTimeInterval(5400), number: 3, colorKey: "angol", cancelled: false, substituted: true),
        ], homework: [.init(id: "h", subject: "Matematika", text: "Tankönyv 112/4–9.", due: now.addingTimeInterval(86400), colorKey: "matematika", done: false)],
           tests: [.init(id: "t", subject: "Fizika", topic: "Munka és energia", date: now.addingTimeInterval(86400 * 2), colorKey: "fizika")],
           latestGrade: 5, latestGradeSubject: "Angol nyelv", average: 4.31, lastSync: now, generatedAt: now)
    }
}

let inkW = SubjectPalette.ink
let paperW = SubjectPalette.paper
let redW = SubjectPalette.hex(0xE5322D)
let yellowW = SubjectPalette.hex(0xF4E04D)

func displayFont(_ size: CGFloat) -> Font { .custom("KretaDisplay-CondensedExtraBold", size: size) }

// MARK: Today widget (home, lock screen, StandBy)

struct TodayWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "TodayWidget", provider: SnapshotProvider()) { entry in
            TodayWidgetView(entry: entry)
                .containerBackground(for: .widget) { inkW }
                .widgetURL(URL(string: "kretaplus://today"))
        }
        .configurationDisplayName("Kréta+ ma")
        .description("A mostani és a következő óra, teremmel.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge, .accessoryRectangular, .accessoryCircular, .accessoryInline])
    }
}

struct TodayWidgetView: View {
    let entry: SnapshotEntry
    @Environment(\.widgetFamily) private var family
    @Environment(\.widgetRenderingMode) private var renderingMode

    var body: some View {
        let lessons = (entry.snapshot?.lessons ?? []).filter { !$0.cancelled || KretaDate.isSameDay($0.start, entry.date) }
        let current = lessons.first { !$0.cancelled && $0.start <= entry.date && entry.date < $0.end }
        let next = lessons.first { !$0.cancelled && $0.start > entry.date }
        switch family {
        case .accessoryInline:
            if let c = current { Text("\(c.name) · \(c.room) · \(c.end, style: .timer)") }
            else if let n = next { Text("\(KretaDate.time(n.start)) \(n.name) · \(n.room)") }
            else { Text("Ma nincs több óra") }
        case .accessoryCircular:
            if let c = current {
                ProgressView(timerInterval: c.start...c.end, countsDown: true) { Text(String(c.name.prefix(3))) }
                    .progressViewStyle(.circular)
            } else if let n = next {
                VStack(spacing: 0) { Text(KretaDate.time(n.start)).font(.headline); Text(String(n.name.prefix(4))).font(.caption2) }
            } else { Image(systemName: "moon.zzz") }
        case .accessoryRectangular:
            VStack(alignment: .leading, spacing: 1) {
                if let c = current {
                    Text(c.name).font(.headline).widgetAccentable()
                    Text("\(c.room) · még \(c.end, style: .timer)").font(.caption)
                    if let n = next { Text("utána: \(n.name)").font(.caption2) }
                } else if let n = next {
                    Text("Következő").font(.caption2)
                    Text(n.name).font(.headline).widgetAccentable()
                    Text("\(KretaDate.dayLabel(n.start, weekday: false)) \(KretaDate.time(n.start)) · \(n.room)").font(.caption)
                } else { Text("Nincs óra").font(.headline) }
            }
        case .systemSmall:
            small(current: current, next: next)
        default:
            big(lessons: lessons, current: current, next: next)
        }
    }

    private func small(current: WidgetSnapshot.LessonLite?, next: WidgetSnapshot.LessonLite?) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            if let c = current {
                Text("MOST · \(c.room)").font(.caption2.weight(.heavy)).foregroundStyle(yellowW)
                Text(c.end, style: .timer).font(displayFont(40)).foregroundStyle(paperW).monospacedDigit().minimumScaleFactor(0.6)
                Text(c.name).font(.subheadline.weight(.bold)).foregroundStyle(inkW)
                    .padding(.horizontal, 4).background(SubjectPalette.color(c.colorKey)).lineLimit(1)
                Spacer(minLength: 0)
                if let n = next { Text("utána: \(n.name)").font(.caption2).foregroundStyle(paperW.opacity(0.7)).lineLimit(1) }
            } else if let n = next {
                Text(KretaDate.isSameDay(n.start, entry.date) ? "KÖVETKEZŐ" : KretaDate.dayLabel(n.start, weekday: true).uppercased())
                    .font(.caption2.weight(.heavy)).foregroundStyle(yellowW).lineLimit(1)
                Text(KretaDate.time(n.start)).font(displayFont(46)).foregroundStyle(paperW)
                Text(n.name).font(.subheadline.weight(.bold)).foregroundStyle(inkW)
                    .padding(.horizontal, 4).background(SubjectPalette.color(n.colorKey)).lineLimit(1)
                Text(n.room).font(.caption).foregroundStyle(paperW.opacity(0.7))
            } else {
                Text("Mára\nennyi.").font(displayFont(38)).foregroundStyle(paperW)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }

    private func big(lessons: [WidgetSnapshot.LessonLite], current: WidgetSnapshot.LessonLite?, next: WidgetSnapshot.LessonLite?) -> some View {
        let day = current?.start ?? next?.start ?? entry.date
        let todays = lessons.filter { KretaDate.isSameDay($0.start, day) }
        return HStack(alignment: .top, spacing: 12) {
            small(current: current, next: next).frame(width: 120)
            VStack(alignment: .leading, spacing: 3) {
                Text(KretaDate.dayLabel(day).uppercased()).font(.caption2.weight(.heavy)).foregroundStyle(redW)
                ForEach(todays.prefix(family == .systemLarge ? 9 : 5), id: \.id) { l in
                    HStack(spacing: 6) {
                        Text(KretaDate.time(l.start)).font(.caption2.monospacedDigit()).foregroundStyle(paperW.opacity(0.5)).frame(width: 32, alignment: .trailing)
                        Rectangle().fill(SubjectPalette.color(l.colorKey)).frame(width: 3, height: 12)
                        Text(l.name).font(.caption.weight(l.id == current?.id ? .heavy : .regular))
                            .foregroundStyle(l.cancelled ? redW : paperW).strikethrough(l.cancelled, color: redW).lineLimit(1)
                        Spacer(minLength: 0)
                        Text(l.room).font(.caption2).foregroundStyle(paperW.opacity(0.5)).lineLimit(1)
                    }
                }
                if family == .systemLarge, let t = entry.snapshot?.tests.first {
                    Spacer(minLength: 4)
                    Text("Következő számonkérés").font(.caption2.weight(.heavy)).foregroundStyle(yellowW)
                    Text("\(t.subject) · \(KretaDate.dayLabel(t.date, weekday: false))").font(.caption.weight(.bold)).foregroundStyle(paperW)
                }
            }
        }
    }
}

// MARK: Interactive homework widget

struct HomeworkWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "HomeworkWidget", provider: SnapshotProvider()) { entry in
            HomeworkWidgetView(entry: entry)
                .containerBackground(for: .widget) { paperW }
        }
        .configurationDisplayName("Házi")
        .description("Pipáld ki a házit a kezdőképernyőről.")
        .supportedFamilies([.systemMedium, .systemLarge])
    }
}

struct HomeworkWidgetView: View {
    let entry: SnapshotEntry
    @Environment(\.widgetFamily) private var family
    var body: some View {
        let items = (entry.snapshot?.homework ?? []).filter { $0.due >= KretaDate.startOfDay(entry.date) }
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Text("Házi").font(displayFont(24)).foregroundStyle(inkW)
                Spacer()
                Text("\(items.filter { !$0.done }.count) nyitott").font(.caption2.weight(.heavy)).foregroundStyle(redW)
            }
            if items.isEmpty { Text("Nincs házi. Gyanús, de elfogadjuk.").font(.caption).foregroundStyle(inkW.opacity(0.7)) }
            ForEach(items.prefix(family == .systemLarge ? 7 : 3), id: \.id) { h in
                Button(intent: ToggleHomeworkIntent(homeworkId: h.id)) {
                    HStack(alignment: .top, spacing: 8) {
                        Image(systemName: h.done ? "checkmark.square.fill" : "square").foregroundStyle(h.done ? redW : inkW)
                        VStack(alignment: .leading, spacing: 0) {
                            Text("\(h.subject) · \(KretaDate.dayLabel(h.due, weekday: false))").font(.caption2.weight(.heavy)).foregroundStyle(SubjectPalette.color(h.colorKey).mix(with: inkW, by: 0.35))
                            Text(h.text).font(.caption).foregroundStyle(inkW.opacity(h.done ? 0.4 : 1)).strikethrough(h.done, color: redW).lineLimit(1)
                        }
                        Spacer(minLength: 0)
                    }
                }
                .buttonStyle(.plain)
            }
            Spacer(minLength: 0)
        }
    }
}

// MARK: Next test (small, lock screen)

struct NextTestWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "NextTestWidget", provider: SnapshotProvider()) { entry in
            NextTestView(entry: entry).containerBackground(for: .widget) { SubjectPalette.hex(0xF4E04D) }
        }
        .configurationDisplayName("Következő számonkérés")
        .description("Hány nap van a következő dolgozatig.")
        .supportedFamilies([.systemSmall, .accessoryRectangular])
    }
}

struct NextTestView: View {
    let entry: SnapshotEntry
    @Environment(\.widgetFamily) private var family
    var body: some View {
        let t = entry.snapshot?.tests.first { $0.date >= KretaDate.startOfDay(entry.date) }
        let days = t.map { KretaDate.daysBetween(entry.date, $0.date) }
        if family == .accessoryRectangular {
            VStack(alignment: .leading) {
                Text(t?.subject ?? "Nincs dolgozat").font(.headline).widgetAccentable()
                if let d = days { Text(d == 0 ? "ma" : "\(d) nap múlva").font(.caption) }
            }
        } else {
            VStack(alignment: .leading, spacing: 0) {
                Text("DOLGOZAT").font(.caption2.weight(.heavy)).foregroundStyle(inkW.opacity(0.6))
                Text(days.map { $0 == 0 ? "MA" : "\($0)" } ?? "–").font(displayFont(64)).foregroundStyle(redW)
                Text(days == nil || days == 0 ? "" : "nap múlva").font(.caption2.weight(.bold)).foregroundStyle(inkW)
                Spacer(minLength: 0)
                Text(t?.subject ?? "Semmi a láthatáron").font(.subheadline.weight(.heavy)).foregroundStyle(inkW).lineLimit(1)
                if let topic = t?.topic, !topic.isEmpty { Text(topic).font(.caption2).foregroundStyle(inkW.opacity(0.7)).lineLimit(1) }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        }
    }
}

// MARK: Control Center

struct TimetableControl: ControlWidget {
    var body: some ControlWidgetConfiguration {
        StaticControlConfiguration(kind: "hu.kretaplus.timetable-control") {
            ControlWidgetButton(action: OpenTimetableIntent()) {
                Label("Mai órarend", systemImage: "calendar.day.timeline.left")
            }
        }
        .displayName("Mai órarend")
        .description("Megnyitja a Kréta+ mai nézetét.")
    }
}
