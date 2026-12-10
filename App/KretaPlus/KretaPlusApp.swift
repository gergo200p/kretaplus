import SwiftUI
import KretaKit
import BackgroundTasks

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

func scheduleNextRefresh() async {
    let req = BGAppRefreshTaskRequest(identifier: "hu.kretaplus.refresh")
    req.earliestBeginDate = Date().addingTimeInterval(45 * 60)
    try? BGTaskScheduler.shared.submit(req)
}

private struct WrappedZoomKey: EnvironmentKey { static let defaultValue: Namespace.ID? = nil }
extension EnvironmentValues {
    /// Namespace for the zoom transition from a Wrapped entry point into the story.
    var wrappedZoom: Namespace.ID? {
        get { self[WrappedZoomKey.self] }
        set { self[WrappedZoomKey.self] = newValue }
    }
}

/// Marks a view as the element the Wrapped story grows out of.
struct WrappedSourceModifier: ViewModifier {
    var id: String
    @Environment(\.wrappedZoom) private var ns
    func body(content: Content) -> some View {
        if let ns { content.matchedTransitionSource(id: id, in: ns) } else { content }
    }
}
extension View {
    func wrappedSource(_ id: String) -> some View { modifier(WrappedSourceModifier(id: id)) }
}

struct RootView: View {
    @Environment(AppModel.self) private var model
    @Namespace private var wrappedNS

    var body: some View {
        @Bindable var model = model
        Group {
            switch model.phase {
            case .loading: Theme.ink.ignoresSafeArea()
            case .login: LoginView(prefill: model.loginPrefill)
            case .ready: MainTabs()
            }
        }
        .environment(\.wrappedZoom, wrappedNS)
        .sheet(isPresented: $model.showLoginSheet) {
            LoginView(prefill: model.loginPrefill, isReauth: true)
        }
        .fullScreenCover(isPresented: $model.showWrapped) {
            if let report = model.wrappedReport {
                WrappedStoryView(report: report)
                    .navigationTransition(.zoom(sourceID: model.wrappedSource, in: wrappedNS))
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
        // UI tests need every tab reachable at all times; users get the minimising bar.
        .tabBarMinimizeBehavior(model.isUITest ? .never : .onScrollDown)
        .overlay(alignment: .top) { StatusBarScrim() }
    }
}

/// Paper never scrolls "under" the clock: a short ink fade behind the status bar.
struct StatusBarScrim: View {
    var body: some View {
        GeometryReader { g in
            LinearGradient(stops: [.init(color: Theme.ink, location: 0),
                                   .init(color: Theme.ink.opacity(0.92), location: 0.7),
                                   .init(color: Theme.ink.opacity(0), location: 1)],
                           startPoint: .top, endPoint: .bottom)
                .frame(height: g.safeAreaInsets.top + 12)
                .offset(y: -g.safeAreaInsets.top)
        }
        .frame(height: 0)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}
