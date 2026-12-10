import SwiftUI
import KretaKit

struct TodayView: View {
    @Environment(AppModel.self) private var model
    @State private var showDebug = false

    var body: some View {
        NavigationStack {
            NotebookPage(kind: .grid) {
                ScrollView {
                    if let s = model.snapshot {
                        TodayContent(snapshot: s, showDebug: $showDebug)
                    } else {
                        EmptyNote(text: model.syncing ? "Lapozom a naplót…" : "Még nincs adat. Húzd le a frissítéshez.")
                            .padding(.top, 120)
                    }
                }
                .refreshable { await model.sync(reason: "lehúzás") }
            }
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(isPresented: $showDebug) { DebugView() }
            .navigationDestination(for: String.self) { id in
                if let t = model.snapshot?.tests.first(where: { $0.id == id }) { TestDetailView(test: t) }
            }
        }
    }
}

private struct TodayContent: View {
    let snapshot: Snapshot
    @Binding var showDebug: Bool
    @Environment(AppModel.self) private var model

    var body: some View {
        let now = model.now
        VStack(alignment: .leading, spacing: 0) {
            // Masthead: date in the margin, sync sticker top right
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 0) {
                    Text(KretaDate.dayLabel(now)).marginNote(Theme.redPen)
                    Text("Ma").font(KFont.condensed(64)).foregroundStyle(Theme.paper)
                        .accessibilityAddTraits(.isHeader)
                }
                Spacer()
                SyncBadge(status: model.status, syncing: model.syncing, isDemo: model.isDemo) { showDebug = true }
                    .padding(.top, 10)
            }
            .padding(.leading, Theme.contentX).padding(.trailing, 18).padding(.top, 8)

            if model.status.health(now: now) == .failing, !model.isDemo, let err = model.status.lastError {
                FailureStrip(message: err) { showDebug = true }
            }

            NowCard(snapshot: snapshot)
                .padding(.top, 6)

            CountdownStrip(snapshot: snapshot)

            let fresh = TodayLogic.newGrades(since: model.newSince, in: snapshot.grades)
            if !fresh.isEmpty {
                SectionHeader(title: "Új jegyek", trailing: "\(fresh.count) db, mióta nem néztél be")
                NewGradesRow(grades: fresh)
            }

            if let t = TodayLogic.nextTest(after: now, in: snapshot.tests) {
                SectionHeader(title: "Következő számonkérés")
                NextTestSlip(test: t, now: now)
                    .padding(.leading, Theme.contentX).padding(.trailing, 28)
            }

            StudyTodaySection(tests: snapshot.tests, now: now)

            WrappedTeaser()

            let today = TodayLogic.lessons(on: now, in: snapshot.lessons)
            if today.isEmpty || today.allSatisfy({ $0.end < now }) {
                if case let (day, lessons)? = TodayLogic.nextSchoolDay(after: now, in: snapshot.lessons) {
                    SectionHeader(title: KretaDate.isSameDay(day, KretaDate.addDays(1, to: now)) ? "Holnap" : KretaDate.dayLabel(day).capitalized,
                                  trailing: "\(lessons.filter { !$0.isCancelled }.count) óra")
                    TimetableList(lessons: lessons, now: now)
                }
            }
            if !today.isEmpty {
                SectionHeader(title: "Mai órarend", trailing: "\(today.filter { !$0.isCancelled }.count) óra")
                TimetableList(lessons: today, now: now)
            }
            Color.clear.frame(height: 40)
        }
    }
}

private struct FailureStrip: View {
    var message: String
    var onTap: () -> Void
    var body: some View {
        Button(action: onTap) {
            HStack(alignment: .top, spacing: 10) {
                Image(systemName: "exclamationmark.triangle.fill")
                VStack(alignment: .leading, spacing: 2) {
                    Text("A szinkron akadozik").font(.subheadline.weight(.bold))
                    Text(message).font(.caption).lineLimit(3).multilineTextAlignment(.leading)
                    Text("Koppints a részletekért").font(.caption2.weight(.semibold)).underline()
                }
                Spacer(minLength: 0)
            }
            .foregroundStyle(Theme.paper)
            .padding(12)
            .background(Theme.redPen)
            .clipShape(RoundedRectangle(cornerRadius: 2))
        }
        .buttonStyle(.plain)
        .padding(.leading, Theme.contentX).padding(.trailing, 18).padding(.vertical, 8)
        .accessibilityIdentifier("syncFailure")
    }
}

/// The hero: live countdown for the current lesson / break / first lesson.
private struct NowCard: View {
    let snapshot: Snapshot
    @Environment(AppModel.self) private var model

    var body: some View {
        TimelineView(.periodic(from: .now, by: 1)) { tl in
            let now = model.clock.fixed ?? tl.date
            let phase = TodayLogic.phase(now: now, lessons: snapshot.lessons)
            content(phase, now: now)
        }
    }

    @ViewBuilder
    private func content(_ phase: LessonPhase, now: Date) -> some View {
        switch phase {
        case .inLesson(let l, let remaining):
            hero(kicker: "most: \(l.number.map { "\($0). óra" } ?? "óra") · \(l.room)", countdown: remaining, caption: "van hátra ebből:",
                 title: l.displayName, color: SubjectPalette.color(l.subject?.key ?? l.name),
                 next: TodayLogic.lessons(on: now, in: snapshot.lessons).first { $0.start >= l.end && !$0.isCancelled }, lesson: l)
        case .breakBefore(let l, let s):
            hero(kicker: "szünet", countdown: s, caption: "múlva kezdődik:", title: l.displayName,
                 color: SubjectPalette.color(l.subject?.key ?? l.name), next: nil, lesson: l)
        case .beforeSchool(let l, let s):
            hero(kicker: "első óra \(KretaDate.time(l.start))", countdown: s, caption: "múlva kezdődik:", title: l.displayName,
                 color: SubjectPalette.color(l.subject?.key ?? l.name), next: nil, lesson: l)
        case .dayOver(let next), .noLessons(let next):
            VStack(alignment: .leading, spacing: 6) {
                Text(isDayOver(phase) ? "Mára ennyi volt." : "Ma nincs óra. Ezt a napot neked írták.")
                    .font(KFont.display(30)).foregroundStyle(Theme.paper)
                    .fixedSize(horizontal: false, vertical: true)
                if let next {
                    Text("Következő: \(next.displayName), \(KretaDate.dayLabel(next.start)) \(KretaDate.time(next.start))")
                        .font(.subheadline).foregroundStyle(Theme.paper.opacity(0.75))
                }
            }
            .padding(.leading, Theme.contentX).padding(.trailing, 24).padding(.vertical, 18)
        }
    }

    private func isDayOver(_ p: LessonPhase) -> Bool { if case .dayOver = p { return true }; return false }

    private func hero(kicker: String, countdown: TimeInterval, caption: String, title: String, color: Color, next: Lesson?, lesson: Lesson) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(kicker).marginNote(Theme.highlighter)
            Text(TodayLogic.countdown(countdown))
                .font(KFont.condensed(112))
                .monospacedDigit()
                .foregroundStyle(Theme.paper)
                .contentTransition(.numericText(countsDown: true))
                .animation(.snappy, value: Int(countdown))
                .lineLimit(1)
                .minimumScaleFactor(0.5)
                .padding(.top, -6)
                .accessibilityLabel("\(Int(countdown / 60)) perc")
                .accessibilityIdentifier("countdown")
            Text(caption).font(.subheadline).foregroundStyle(Theme.paper.opacity(0.7))
            HStack(alignment: .center, spacing: 10) {
                Text(title)
                    .font(KFont.display(34))
                    .foregroundStyle(Theme.ink)
                    .padding(.horizontal, 8).padding(.vertical, 2)
                    .background(color)
                    .rotationEffect(.degrees(-1.5))
                    .lineLimit(2).minimumScaleFactor(0.6)
                if lesson.isSubstituted, let sub = lesson.substituteTeacher {
                    Sticker(color: Theme.tape, angle: .degrees(5)) {
                        Text("helyettes: \(sub)").font(.caption.weight(.bold)).foregroundStyle(Theme.ballpoint)
                    }
                }
            }
            .padding(.top, 6)
            if let next {
                HStack(spacing: 6) {
                    Text("utána").marginNote()
                    Text("\(next.displayName) · \(next.room) · \(KretaDate.time(next.start))")
                        .font(.subheadline.weight(.semibold)).foregroundStyle(Theme.paper.opacity(0.85))
                }
                .padding(.top, 12)
            }
        }
        .padding(.leading, Theme.contentX).padding(.trailing, 18).padding(.vertical, 12)
    }
}

/// Countdowns to the next break and to the end of the school year.
private struct CountdownStrip: View {
    let snapshot: Snapshot
    @Environment(AppModel.self) private var model
    var body: some View {
        let now = model.now
        HStack(spacing: 14) {
            if let b = BreakCountdown.nextBreak(now: now, calendar: snapshot.calendar) {
                countdown(days: b.days, label: b.label.lowercased(), color: SubjectPalette.hex(0x2EC4E6), angle: -3)
            }
            if let e = BreakCountdown.endOfYear(now: now, calendar: snapshot.calendar) {
                countdown(days: e.days, label: "tanév vége", color: Theme.highlighter, angle: 2)
            }
            Spacer()
        }
        .padding(.leading, Theme.contentX).padding(.vertical, 10)
    }

    private func countdown(days: Int, label: String, color: Color, angle: Double) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: 4) {
            Text("\(days)").font(KFont.condensed(26)).monospacedDigit()
            Text(days == 0 ? "ma: \(label)" : "nap — \(label)").font(.caption.weight(.semibold))
        }
        .lineLimit(1)
        .fixedSize()
        .foregroundStyle(Theme.ink)
        .padding(.horizontal, 10).padding(.vertical, 4)
        .background(color)
        .clipShape(RoundedRectangle(cornerRadius: 2))
        .shadow(color: .black.opacity(0.4), radius: 0, x: 0, y: 2)
        .rotationEffect(.degrees(angle))
        .accessibilityElement(children: .combine)
    }
}

/// New grades as paper slips; blurred until tapped / scratched (grade reveal).
struct NewGradesRow: View {
    let grades: [Grade]
    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(alignment: .top, spacing: 16) {
                ForEach(grades) { g in RevealableGradeSlip(grade: g) }
            }
            .padding(.leading, Theme.contentX).padding(.trailing, 24).padding(.vertical, 12)
        }
    }
}

struct RevealableGradeSlip: View {
    let grade: Grade
    @Environment(AppModel.self) private var model

    var body: some View {
        let color = SubjectPalette.color(grade.subject.key)
        VStack(alignment: .leading, spacing: 6) {
            Text(grade.subject.name).font(.subheadline.weight(.bold)).foregroundStyle(Theme.ink).lineLimit(1)
            ZStack {
                if model.isHidden(grade) {
                    ScratchReveal(lineWidth: 30, bleed: 8, onReveal: { model.reveal(grade.id) }) {
                        CircledGrade(text: gradeText(grade), size: 44, seed: grade.id.count, animate: true)
                    } cover: {
                        FoilCover(hint: "kaparj", color: color)
                    }
                    .frame(width: 72, height: 66)
                    .accessibilityIdentifier("scratchGrade")
                } else {
                    CircledGrade(text: gradeText(grade), size: 44, seed: grade.id.count)
                        .frame(width: 72, height: 66)
                }
            }
            Text(grade.mode ?? "").font(.caption2).foregroundStyle(Theme.ink.opacity(0.7)).lineLimit(2)
            if grade.weightPercent != 100 { Text("\(grade.weightPercent)%").marginNote(Theme.redPen, size: 10) }
        }
        .frame(width: 112, alignment: .leading)
        .paperSlip(id: grade.id, tape: color)
    }
}

/// "Mai tanulás": today's steps of every revision plan, missed ones carried over, tomorrow previewed.
/// Ticking a step here ticks it on the test's own page too (same storage).
struct StudyTodaySection: View {
    let tests: [AnnouncedTest]
    let now: Date
    @AppStorage("revisionDone") private var doneRaw = ""

    var body: some View {
        let done = StudyAgenda.doneSet(doneRaw)
        let agenda = StudyAgenda.make(tests: tests, now: now, done: done)
        if !agenda.today.isEmpty || !agenda.tomorrow.isEmpty {
            let left = agenda.today.filter { !done.contains($0.id) }.reduce(0) { $0 + $1.session.minutes }
            SectionHeader(title: "Mai tanulás",
                          trailing: agenda.today.isEmpty ? "ma szabad" : left == 0 ? "mára kész" : "még \(left) perc")
            VStack(alignment: .leading, spacing: 0) {
                if agenda.today.isEmpty {
                    Text("Mára nincs ismétlés. Holnap indul:").font(.subheadline).foregroundStyle(Theme.paper.opacity(0.7))
                        .padding(.leading, Theme.contentX).padding(.vertical, 6)
                }
                ForEach(agenda.today) { item in
                    StudyRow(item: item, done: done.contains(item.id), now: now) {
                        doneRaw = StudyAgenda.toggled(item.id, in: doneRaw)
                        if !done.contains(item.id) { Haptics.shared.tick() }
                    }
                }
                ForEach(Array(agenda.tomorrow.prefix(3).enumerated()), id: \.element.id) { i, item in
                    HStack(alignment: .firstTextBaseline, spacing: 12) {
                        Text(i == 0 ? "holnap" : "").marginNote(Theme.pencil, size: 10)
                            .frame(width: Theme.marginX - 4, alignment: .trailing)
                        Text("\(item.test.subject.name): \(item.session.task)")
                            .font(.footnote).foregroundStyle(Theme.paper.opacity(0.6)).lineLimit(2)
                        Spacer(minLength: 0)
                    }
                    .padding(.trailing, 18).padding(.vertical, 3)
                    .padding(.top, i == 0 ? 6 : 0)
                }
            }
            .accessibilityIdentifier("studyToday")
        }
    }
}

private struct StudyRow: View {
    let item: StudyItem
    let done: Bool
    let now: Date
    var toggle: () -> Void

    var body: some View {
        let color = SubjectPalette.color(item.test.subject.key)
        let days = KretaDate.daysBetween(now, item.test.date)
        HStack(alignment: .top, spacing: 12) {
            VStack(alignment: .trailing, spacing: 1) {
                Text("\(days) nap").marginNote(color, size: 11).monospacedDigit()
                if item.isOverdue { Text("elmaradt").marginNote(Theme.redPen, size: 9) }
            }
            .frame(width: Theme.marginX - 4, alignment: .trailing)
            Button(action: toggle) {
                Image(systemName: done ? "checkmark.square.fill" : "square")
                    .font(.title3).foregroundStyle(done ? Theme.redPen : Theme.paper.opacity(0.6))
            }
            .buttonStyle(.plain)
            .accessibilityLabel(done ? "Kész" : "Nincs kész")
            NavigationLink(value: item.test.id) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(item.session.task).font(.subheadline).foregroundStyle(Theme.paper.opacity(done ? 0.4 : 0.95))
                        .strikethrough(done, color: Theme.redPen)
                        .multilineTextAlignment(.leading)
                    Text("\(item.test.subject.name) · \(item.test.mode.lowercased()) · \(item.session.minutes) perc")
                        .marginNote(size: 10)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
        }
        .padding(.vertical, 7).padding(.trailing, 18)
    }
}

struct NextTestSlip: View {
    let test: AnnouncedTest
    let now: Date
    var body: some View {
        let days = KretaDate.daysBetween(now, test.date)
        HStack(alignment: .center, spacing: 14) {
            VStack(alignment: .leading, spacing: 0) {
                Text(days == 0 ? "MA" : "\(days)").font(KFont.condensed(days == 0 ? 40 : 56)).foregroundStyle(Theme.redPen).monospacedDigit()
                Text(days == 0 ? "" : days == 1 ? "nap (holnap)" : "nap múlva").marginNote(Theme.ink.opacity(0.6), size: 10)
            }
            VStack(alignment: .leading, spacing: 3) {
                Text(test.subject.name).font(KFont.semi(20)).foregroundStyle(Theme.ink)
                Text(test.mode).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.ink.opacity(0.8))
                if !test.topic.isEmpty { Text(test.topic).font(.subheadline).foregroundStyle(Theme.ink.opacity(0.7)) }
                Text("\(KretaDate.dayLabel(test.date))\(test.lessonNumber.map { ", \($0). óra" } ?? "")").marginNote(size: 10)
            }
            Spacer(minLength: 0)
        }
        .paperSlip(id: test.id, tape: SubjectPalette.color(test.subject.key))
        .accessibilityElement(children: .combine)
    }
}

/// Today's timetable on lined paper: time in the margin, red strike for cancelled,
/// correction tape for substitutions, highlighter for "now".
struct TimetableList: View {
    let lessons: [Lesson]
    let now: Date
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(lessons) { l in TimetableRow(lesson: l, now: now) }
        }
    }
}

struct TimetableRow: View {
    let lesson: Lesson
    let now: Date
    var body: some View {
        let isNow = lesson.start <= now && now < lesson.end && !lesson.isCancelled
        let past = lesson.end < now
        HStack(alignment: .top, spacing: 0) {
            VStack(alignment: .trailing, spacing: 0) {
                Text(KretaDate.time(lesson.start)).font(.caption.monospacedDigit().weight(.semibold))
                    .foregroundStyle(isNow ? Theme.highlighter : Theme.pencil)
                if let n = lesson.number { Text("\(n).").font(KFont.note(11)).foregroundStyle(Theme.pencil.opacity(0.8)) }
            }
            .frame(width: Theme.marginX - 8, alignment: .trailing)
            .padding(.trailing, 12)

            RoundedRectangle(cornerRadius: 1).fill(SubjectPalette.color(lesson.subject?.key ?? lesson.name))
                .frame(width: 4).frame(maxHeight: .infinity)
                .opacity(lesson.isCancelled ? 0.35 : 1)
                .padding(.trailing, 10)

            VStack(alignment: .leading, spacing: 3) {
                Text(lesson.displayName)
                    .font(KFont.semi(19))
                    .foregroundStyle(isNow ? Theme.ink : Theme.paper.opacity(past ? 0.55 : 1))
                    .highlighted(isNow)
                    .overlay {
                        if lesson.isCancelled {
                            PenLine(seed: lesson.id.count).stroke(Theme.redPen, style: StrokeStyle(lineWidth: 2.5, lineCap: .round))
                        }
                    }
                HStack(spacing: 8) {
                    if lesson.isCancelled {
                        Text("ELMARAD").font(KFont.note(12)).foregroundStyle(Theme.redPen)
                    } else if let sub = lesson.substituteTeacher {
                        CorrectionTape(old: lesson.teacher, new: sub)
                    } else {
                        Text(lesson.teacher).font(.subheadline).foregroundStyle(Theme.paper.opacity(past ? 0.4 : 0.6))
                    }
                    if !lesson.room.isEmpty { Text(lesson.room).marginNote(size: 11) }
                }
                if let topic = lesson.topic, !topic.isEmpty, !lesson.isCancelled {
                    Text(topic).font(.caption).foregroundStyle(Theme.paper.opacity(0.45)).lineLimit(1)
                }
            }
            Spacer(minLength: 0)
        }
        .padding(.vertical, 9)
        .padding(.trailing, 18)
        .overlay(alignment: .bottom) { Rectangle().fill(Theme.pencil.opacity(0.18)).frame(height: 0.6) }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(KretaDate.time(lesson.start)), \(lesson.displayName)\(lesson.isCancelled ? ", elmarad" : "")\(lesson.substituteTeacher.map { ", helyettes: \($0)" } ?? ""), \(lesson.room)")
    }
}

/// December: Év Wrapped is ready. After a semester: Félév Wrapped.
private struct WrappedTeaser: View {
    @Environment(AppModel.self) private var model
    var body: some View {
        let now = model.now
        let month = KretaDate.components(now).month ?? 1
        if month == 12 || month == 1 || month == 2 || month == 6 || month == 7 || model.isDemo {
            let edition = teaserEdition(now: now, month: month)
            Button { model.openWrapped(edition, source: "teaser") } label: {
                HStack(alignment: .center, spacing: 12) {
                    VStack(alignment: .leading, spacing: 0) {
                        Text("kész a").marginNote(Theme.ink.opacity(0.7), size: 11)
                        Text(edition.title).font(KFont.condensed(30)).foregroundStyle(Theme.ink).lineLimit(1).minimumScaleFactor(0.6)
                        Text("Az éved, ahogy a napló látta. Kb. 2 perc.").font(.caption).foregroundStyle(Theme.ink.opacity(0.8))
                    }
                    Spacer(minLength: 0)
                    Image(systemName: "arrow.right").font(.title2.weight(.black)).foregroundStyle(Theme.ink)
                }
                .padding(16)
                .background(Theme.highlighter)
                .clipShape(RoundedRectangle(cornerRadius: 2))
                .shadow(color: .black.opacity(0.45), radius: 0, x: 0, y: 4)
                .rotationEffect(.degrees(-1.2))
                .wrappedSource("teaser")
            }
            .buttonStyle(.plain)
            .padding(.leading, Theme.contentX - 8).padding(.trailing, 24).padding(.top, 26)
            .accessibilityIdentifier("wrappedTeaser")
        }
    }

    private func teaserEdition(now: Date, month: Int) -> WrappedEdition {
        let year = KretaDate.components(now).year ?? 2026
        if month == 12 { return .year(year) }
        if month == 1 { return .year(year - 1) }
        if case .available(let e) = WrappedEngine.semesterEdition(now: now, calendar: model.snapshot?.calendar ?? []) { return e }
        return .year(year - 1)
    }
}
