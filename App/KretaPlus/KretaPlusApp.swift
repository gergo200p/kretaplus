import SwiftUI
import KretaKit

@main
struct KretaPlusApp: App {
    @State private var model = AppModel()
    @State private var lock = BiometricLock()
    @Environment(\.scenePhase) private var scenePhase
    @AppStorage("accent") private var accent = AccentChoice.redPen.rawValue

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(model)
                .tint((AccentChoice(rawValue: accent) ?? .redPen).color)
                .preferredColorScheme(.dark)
                .overlay { if lock.locked { LockScreen(lock: lock).transition(.opacity) } }
                .onAppear {
                    model.bootstrap()
                    lock.lockIfNeeded()
                    if !model.isUITest { Task { await Notifier.requestAuthorization() } }
                }
                .onChange(of: scenePhase) { _, phase in
                    switch phase {
                    case .active: if model.phase == .ready { model.didBecomeActive() }
                    case .background: model.didEnterBackground(); lock.lockIfNeeded()
                    default: break
                    }
                }
                .onOpenURL { url in
                    if url.host == "today" { model.selectedTab = .today }
                    if url.host == "wrapped" { model.openWrapped(.year(KretaDate.components(model.now).year ?? 2026)) }
                }
        }
        .backgroundTask(.appRefresh("hu.kretaplus.refresh")) {
            await model.backgroundRefresh()
            await scheduleNextRefresh()
        }
    }
}

import BackgroundTasks
func scheduleNextRefresh() async {
    let req = BGAppRefreshTaskRequest(identifier: "hu.kretaplus.refresh")
    req.earliestBeginDate = Date().addingTimeInterval(45 * 60)
    try? BGTaskScheduler.shared.submit(req)
}

struct RootView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        @Bindable var model = model
        Group {
            switch model.phase {
            case .loading: Theme.ink.ignoresSafeArea()
            case .login: LoginView(prefill: model.loginPrefill)
            case .ready: MainTabs()
            }
        }
        .sheet(isPresented: $model.showLoginSheet) {
            LoginView(prefill: model.loginPrefill, isReauth: true)
        }
        .fullScreenCover(isPresented: $model.showWrapped) {
            if let snap = model.snapshot, let ed = model.wrappedEdition {
                WrappedStoryView(report: WrappedEngine.build(snap, edition: ed, now: model.now))
            }
        }
        .task { await scheduleNextRefresh() }
    }
}

struct MainTabs: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        @Bindable var model = model
        TabView(selection: $model.selectedTab) {
            Tab("Ma", systemImage: "sun.horizon", value: AppTab.today) { TodayView() }
            Tab("Jegyek", systemImage: "pencil.and.outline", value: AppTab.grades) { GradesView() }
            Tab("Számonkérés", systemImage: "scope", value: AppTab.tests) { TestRadarView() }
            Tab("Füzet", systemImage: "tray.full", value: AppTab.inbox) { InboxView() }
            Tab("Több", systemImage: "ellipsis", value: AppTab.more) { MoreView() }
        }
        .tabViewStyle(.sidebarAdaptable)
    }
}
