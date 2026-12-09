import SwiftUI
import KretaKit

struct MoreView: View {
    @Environment(AppModel.self) private var model
    @AppStorage("accent") private var accent = AccentChoice.redPen.rawValue
    @AppStorage("faceIDLock") private var faceID = false
    @AppStorage("gradeReveal") private var gradeReveal = true
    @AppStorage("morningBrief") private var morningBrief = true
    @AppStorage("morningBriefMinutes") private var morningMinutes = 390
    @AppStorage("notifyGrades") private var notifyGrades = true
    @AppStorage("notifyTests") private var notifyTests = true
    @AppStorage("notifyCancel") private var notifyCancel = true
    @AppStorage("liveActivity") private var liveActivity = true
    @State private var alarmMessage: String?
    @State private var exportMessage: String?
    @State private var includeTimetable = true
    @State private var leadMinutes = AlarmService.leadMinutes
    @State private var iconName: String? = UIApplication.shared.alternateIconName

    var body: some View {
        NavigationStack {
            NotebookPage(kind: .plain) {
                List {
                    Section {
                        VStack(alignment: .leading, spacing: 0) {
                            Text("beállítások, extrák").marginNote(Theme.redPen)
                            Text("Több").font(KFont.condensed(56)).foregroundStyle(Theme.paper)
                        }
                        .listRowBackground(Color.clear)
                    }
                    wrappedSection
                    accountsSection
                    alarmSection
                    notificationsSection
                    exportSection
                    lookSection
                    Section("Hibakeresés") {
                        NavigationLink { DebugView() } label: { Label("Hibakereső napló", systemImage: "ladybug") }
                            .accessibilityIdentifier("debugLink")
                        LabeledContent("Szinkron", value: model.status.label(now: model.now))
                        if let e = model.status.lastError { Text(e).font(.caption).foregroundStyle(Theme.redPen) }
                    }
                    Section {
                        Text("A Kréta+ nem hivatalos KRÉTA-kliens, nincs kapcsolatban az eKRÉTA Zrt.-vel. Betűtípus: Bricolage Grotesque (SIL OFL 1.1).")
                            .font(.caption).foregroundStyle(Theme.pencil)
                    }
                }
                .scrollContentBackground(.hidden)
            }
            .toolbar(.hidden, for: .navigationBar)
        }
    }

    private var wrappedSection: some View {
        Section("Wrapped") {
            let now = model.now
            if case .available(let ed) = WrappedEngine.yearEdition(now: now) {
                Button { model.openWrapped(ed, source: "moreYear") } label: { wrappedRow(ed.title, sub: "naptári év", color: Theme.highlighter).wrappedSource("moreYear") }
                    .accessibilityIdentifier("openYearWrapped")
            }
            if let next = WrappedEngine.nextYearUnlock(now: now) {
                Text("Az idei Év Wrapped \(KretaDate.dayLabel(next, weekday: false)) nyílik.").font(.caption).foregroundStyle(Theme.pencil)
            }
            if case .available(let ed) = WrappedEngine.semesterEdition(now: now, calendar: model.snapshot?.calendar ?? []) {
                Button { model.openWrapped(ed, source: "moreSemester") } label: { wrappedRow(ed.title, sub: "lezárt félév", color: SubjectPalette.hex(0xF15BB5)).wrappedSource("moreSemester") }
                    .accessibilityIdentifier("openSemesterWrapped")
            }
        }
    }

    private func wrappedRow(_ title: String, sub: String, color: Color) -> some View {
        HStack {
            VStack(alignment: .leading) {
                Text(title).font(KFont.condensed(24)).foregroundStyle(Theme.ink)
                Text(sub).marginNote(Theme.ink.opacity(0.6), size: 10)
            }
            Spacer()
            Image(systemName: "play.fill").foregroundStyle(Theme.ink)
        }
        .padding(10).background(color).clipShape(RoundedRectangle(cornerRadius: 2))
    }

    private var accountsSection: some View {
        Section("Fiókok") {
            ForEach(model.accounts) { a in
                Button { model.switchAccount(a.id) } label: {
                    HStack {
                        VStack(alignment: .leading) {
                            Text(a.displayName).foregroundStyle(Theme.paper)
                            Text(a.schoolName).font(.caption).foregroundStyle(Theme.pencil)
                        }
                        Spacer()
                        if a.id == model.currentAccountId { Image(systemName: "checkmark").foregroundStyle(Theme.highlighter) }
                    }
                }
                .swipeActions { Button("Kilépés", role: .destructive) { model.removeAccount(a.id) } }
            }
            Button { model.loginPrefill = nil; model.showLoginSheet = true } label: { Label("Új fiók hozzáadása", systemImage: "person.badge.plus") }
            if !model.accounts.contains(where: \.isDemo) {
                Button { model.startDemo() } label: { Label("Demó fiók", systemImage: "theatermasks") }
            }
        }
    }

    private var alarmSection: some View {
        Section {
            Stepper("Ébresztés az első óra előtt: \(leadMinutes) perccel", value: $leadMinutes, in: 20...180, step: 5)
                .onChange(of: leadMinutes) { _, v in AlarmService.leadMinutes = v }
            if let s = model.snapshot, case let (wake, lesson)? = AlarmService.wakeTime(snapshot: s, now: model.now) {
                Button {
                    Task {
                        do { try await AlarmService.schedule(at: wake, lesson: lesson); alarmMessage = "Beállítva: \(KretaDate.dayLabel(wake)) \(KretaDate.time(wake))" }
                        catch { alarmMessage = error.localizedDescription }
                    }
                } label: {
                    Label("Ébresztő: \(KretaDate.dayLabel(wake, weekday: false)) \(KretaDate.time(wake)) (első óra \(KretaDate.time(lesson.start)))", systemImage: "alarm")
                }
            }
            if let d = AlarmService.scheduledDate {
                HStack {
                    Text("Aktív: \(KretaDate.dayLabel(d)) \(KretaDate.time(d))").font(.caption)
                    Spacer()
                    Button("Törlés") { AlarmService.cancel(); alarmMessage = "Ébresztő törölve." }.font(.caption)
                }
            }
            if let alarmMessage { Text(alarmMessage).font(.caption).foregroundStyle(Theme.highlighter) }
        } header: { Text("Okos ébresztő") }
    }

    private var notificationsSection: some View {
        Section("Értesítések") {
            Toggle("Reggeli összefoglaló", isOn: $morningBrief)
            if morningBrief {
                DatePicker("Időpont", selection: Binding(
                    get: { KretaDate.calendar.date(bySettingHour: morningMinutes / 60, minute: morningMinutes % 60, second: 0, of: Date())! },
                    set: { let c = KretaDate.calendar.dateComponents([.hour, .minute], from: $0); morningMinutes = (c.hour ?? 6) * 60 + (c.minute ?? 30) }),
                           displayedComponents: .hourAndMinute)
            }
            Toggle("Új jegy", isOn: $notifyGrades)
            Toggle("Új számonkérés", isOn: $notifyTests)
            Toggle("Elmaradó óra", isOn: $notifyCancel)
            Toggle("Élő tevékenység (óra + visszaszámláló)", isOn: $liveActivity)
                .onChange(of: liveActivity) { _, on in
                    if on, let s = model.snapshot { LiveActivityManager.shared.update(snapshot: s, now: model.now, studentName: s.student.firstName) }
                    else { LiveActivityManager.shared.endAll() }
                }
        }
    }

    private var exportSection: some View {
        Section("Naptár") {
            Toggle("Órarend is (2 hét)", isOn: $includeTimetable)
            Button {
                guard let s = model.snapshot else { return }
                Task {
                    do { let n = try await EventExport.exportToCalendar(s, now: model.now, includeTimetable: includeTimetable); exportMessage = "\(n) esemény a naptárban." }
                    catch { exportMessage = error.localizedDescription }
                }
            } label: { Label("Exportálás a Naptárba", systemImage: "calendar.badge.plus") }
            if let exportMessage { Text(exportMessage).font(.caption).foregroundStyle(Theme.highlighter) }
        }
    }

    private var lookSection: some View {
        Section("Kinézet és adatvédelem") {
            Picker("Kiemelőszín", selection: $accent) {
                ForEach(AccentChoice.allCases) { c in Text(c.label).tag(c.rawValue) }
            }
            HStack(spacing: 14) {
                ForEach([("AppIcon", nil as String?), ("AppIconPaper", "AppIconPaper" as String?), ("AppIconHighlighter", "AppIconHighlighter" as String?)], id: \.0) { item in
                    Button {
                        UIApplication.shared.setAlternateIconName(item.1) { _ in iconName = UIApplication.shared.alternateIconName }
                    } label: {
                        Image("\(item.0)Preview").resizable().frame(width: 56, height: 56).clipShape(RoundedRectangle(cornerRadius: 13))
                            .overlay(RoundedRectangle(cornerRadius: 13).stroke(iconName == item.1 ? Theme.highlighter : .clear, lineWidth: 3))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Ikon: \(item.0)")
                }
            }
            Toggle("Face ID zár", isOn: $faceID)
            Toggle("Új jegyek elrejtése, amíg meg nem nézed", isOn: $gradeReveal)
        }
    }
}
