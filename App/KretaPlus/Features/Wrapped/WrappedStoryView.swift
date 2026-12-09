import SwiftUI
import KretaKit

/// Full-screen story: tap right/left, hold to pause, segmented progress, swipe down to close.
struct WrappedStoryView: View {
    let report: WrappedReport
    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var index = 0
    @State private var progress: Double = 0
    @State private var paused = false
    @State private var dragY: CGFloat = 0
    @State private var pressStart: Date?
    @State private var shareItems: [URL] = []
    @State private var showShare = false
    @State private var exporting = false
    @State private var storyWidth: CGFloat = 390
    @State private var direction: CGFloat = 1
    @Namespace private var ns

    private let autoplay = !ProcessInfo.processInfo.arguments.contains("-uitest")
    private let slides: [WrappedSlide]

    init(report: WrappedReport) {
        self.report = report
        self.slides = WrappedCopy.slides(for: report)
    }

    var body: some View {
        let slide = slides[index]
        let palette = SlidePalette.forSlide(slide.kind, archetype: report.archetype)
        ZStack(alignment: .top) {
            palette.bg.ignoresSafeArea()
            SlideView(slide: slide, report: report, palette: palette, ns: ns)
                .id(slide.kind)
                .transition(reduceMotion ? .opacity : .asymmetric(
                    insertion: .modifier(active: SlipIn(t: 0, dir: direction), identity: SlipIn(t: 1, dir: direction)),
                    removal: .modifier(active: SlipOut(t: 0), identity: SlipOut(t: 1))))
                .accessibilityElement(children: .contain)
                .accessibilityIdentifier("wrappedSlide.\(slide.kind.rawValue)")
            GrainLayer(amount: 0.07)
            chrome(palette)
        }
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { storyWidth = $0 }
        .modifier(DragCard(active: dragY > 0))
        .scaleEffect(reduceMotion ? 1 : 1 - min(0.1, dragY / 2000))
        .offset(y: dragY)
        .gesture(storyGesture)
        .statusBarHidden()
        .accessibilityAction(named: "Következő") { go(+1) }
        .accessibilityAction(named: "Előző") { go(-1) }
        .task(id: index) { await runTimer() }
        .sheet(isPresented: $showShare) { ShareSheet(items: shareItems) }
    }

    // MARK: Chrome: progress segments, close, share, Kréta+ mark

    private func chrome(_ p: SlidePalette) -> some View {
        VStack(spacing: 10) {
            HStack(spacing: 4) {
                ForEach(slides.indices, id: \.self) { i in
                    GeometryReader { geo in
                        ZStack(alignment: .leading) {
                            Capsule().fill(p.fg.opacity(0.25))
                            Capsule().fill(p.fg).frame(width: geo.size.width * CGFloat(i < index ? 1 : i == index ? progress : 0))
                        }
                    }
                    .frame(height: 3)
                }
            }
            HStack {
                Text("Kréta+").font(KFont.condensed(18)).foregroundStyle(p.fg)
                    .matchedGeometryEffect(id: "mark", in: ns)
                Text(report.edition.shortTitle).font(KFont.note(12)).tracking(1).foregroundStyle(p.fg.opacity(0.7))
                if paused { Image(systemName: "pause.fill").font(.caption).foregroundStyle(p.fg) }
                Spacer()
                Button { Task { await share(all: slides[index].kind == .summary) } } label: {
                    Image(systemName: exporting ? "hourglass" : "square.and.arrow.up").font(.body.weight(.bold)).foregroundStyle(p.fg)
                        .frame(width: 40, height: 40)
                        .glassEffect(.clear.interactive(), in: .circle)
                }
                .accessibilityLabel("Megosztás")
                .accessibilityIdentifier("wrappedShare")
                Button { dismiss() } label: {
                    Image(systemName: "xmark").font(.body.weight(.bold)).foregroundStyle(p.fg).frame(width: 40, height: 40)
                        .glassEffect(.clear.interactive(), in: .circle)
                }
                .accessibilityLabel("Bezárás")
                .accessibilityIdentifier("wrappedClose")
            }
        }
        .padding(.horizontal, 14)
        .padding(.top, 8)
    }

    // MARK: Gestures

    private var storyGesture: some Gesture {
        DragGesture(minimumDistance: 0, coordinateSpace: .global)
            .onChanged { v in
                if pressStart == nil { pressStart = Date() }
                if let s = pressStart, Date().timeIntervalSince(s) > 0.18, abs(v.translation.height) < 10 { paused = true }
                if v.translation.height > 0 && abs(v.translation.height) > abs(v.translation.width) { dragY = v.translation.height; paused = true }
            }
            .onEnded { v in
                let held = pressStart.map { Date().timeIntervalSince($0) } ?? 0
                pressStart = nil
                if v.translation.height > 120 || v.predictedEndTranslation.height > 400 {
                    Haptics.shared.tick()
                    dismiss()
                    return
                }
                withAnimation(.spring(response: 0.6, dampingFraction: 0.86)) { dragY = 0 }
                paused = false
                if held < 0.25 && abs(v.translation.width) < 12 && abs(v.translation.height) < 12 {
                    go(v.location.x < storyWidth / 3 ? -1 : +1)
                }
            }
    }

    private func go(_ delta: Int) {
        let next = index + delta
        if next >= slides.count { dismiss(); return }
        guard next >= 0 else { progress = 0; return }
        Haptics.shared.tick()
        direction = delta >= 0 ? 1 : -1
        withAnimation(reduceMotion ? .easeInOut(duration: 0.2) : .spring(response: 0.55, dampingFraction: 0.82)) {
            index = next
            progress = 0
        }
    }

    private func duration(_ k: WrappedSlideKind) -> Double {
        switch k {
        case .intro, .personality: return 9
        case .summary: return 30
        case .hellWeek, .streak, .grades: return 8
        default: return 7
        }
    }

    private func runTimer() async {
        progress = 0
        guard autoplay else { return }
        let total = duration(slides[index].kind)
        let tick = 1.0 / 30
        while !Task.isCancelled {
            try? await Task.sleep(nanoseconds: UInt64(tick * 1e9))
            if paused || showShare { continue }
            progress += tick / total
            if progress >= 1 {
                if index < slides.count - 1 { go(+1) } else { progress = 1 }
                return
            }
        }
    }

    // MARK: Export (9:16, 1080×1920, with a small Kréta+ mark)

    @MainActor
    private func share(all: Bool) async {
        exporting = true
        defer { exporting = false }
        let targets = all ? slides : [slides[index]]
        var urls: [URL] = []
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("wrapped", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        for (i, s) in targets.enumerated() {
            if let img = renderStory(s) , let data = img.pngData() {
                let url = dir.appendingPathComponent(String(format: "kretaplus-wrapped-%02d-%@.png", i + 1, s.kind.rawValue))
                try? data.write(to: url)
                urls.append(url)
            }
        }
        shareItems = urls
        showShare = !urls.isEmpty
    }

    @MainActor
    func renderStory(_ s: WrappedSlide) -> UIImage? {
        let renderer = ImageRenderer(content: StoryExportView(slide: s, report: report))
        renderer.scale = 3
        renderer.proposedSize = ProposedViewSize(width: 360, height: 640)
        return renderer.uiImage
    }
}

/// A new slide is laid down like a paper slip: slides in from the side, tilted, and settles.
struct SlipIn: ViewModifier {
    var t: CGFloat
    var dir: CGFloat
    func body(content: Content) -> some View {
        content
            .rotationEffect(.degrees(Double((1 - t) * 7 * dir)), anchor: .bottomLeading)
            .offset(x: (1 - t) * 420 * dir, y: (1 - t) * 30)
            .shadow(color: .black.opacity(Double(0.45 * (1 - t))), radius: 0, x: -6 * dir, y: 0)
    }
}

/// The old slide sinks back under the new one.
struct SlipOut: ViewModifier {
    var t: CGFloat
    func body(content: Content) -> some View {
        content
            .scaleEffect(0.9 + 0.1 * t)
            .brightness(Double(-0.25 * (1 - t)))
    }
}

/// Only clips while the story is being dragged down (clipping to the safe area otherwise leaves black bars).
struct DragCard: ViewModifier {
    var active: Bool
    func body(content: Content) -> some View {
        if active { content.clipShape(RoundedRectangle(cornerRadius: 24)) } else { content }
    }
}

/// Static, final-state version of a slide for ImageRenderer.
struct StoryExportView: View {
    let slide: WrappedSlide
    let report: WrappedReport
    var body: some View {
        let p = SlidePalette.forSlide(slide.kind, archetype: report.archetype)
        ZStack(alignment: .bottomTrailing) {
            SlideView(slide: slide, report: report, palette: p)
            HStack(spacing: 4) {
                Text("Kréta+").font(KFont.condensed(16))
                Text(report.edition.shortTitle).font(KFont.note(10)).tracking(1)
            }
            .foregroundStyle(p.bg)
            .padding(.horizontal, 8).padding(.vertical, 3)
            .background(p.fg)
            .rotationEffect(.degrees(-3))
            .padding(16)
        }
        .frame(width: 360, height: 640)
        .clipped()
        .environment(\.slideStatic, true)
        .environment(\.colorScheme, .dark)
    }
}

struct ShareSheet: UIViewControllerRepresentable {
    let items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController { UIActivityViewController(activityItems: items, applicationActivities: nil) }
    func updateUIViewController(_ vc: UIActivityViewController, context: Context) {}
}
