import SwiftUI

/// When true, slides render in their final state (for ImageRenderer exports and Reduce Motion).
private struct SlideStaticKey: EnvironmentKey { static let defaultValue = false }
extension EnvironmentValues {
    var slideStatic: Bool {
        get { self[SlideStaticKey.self] }
        set { self[SlideStaticKey.self] = newValue }
    }
}

/// Per-glyph kinetic type (TextRenderer): glyphs rise, un-blur and un-rotate in sequence.
struct KineticGlyphs: TextRenderer, Animatable {
    var progress: Double
    var animatableData: Double {
        get { progress }
        set { progress = newValue }
    }

    func draw(layout: Text.Layout, in ctx: inout GraphicsContext) {
        let slices = layout.flatMap { line in line.flatMap { run in Array(run) } }
        let count = max(1, slices.count)
        for (i, slice) in slices.enumerated() {
            let start = Double(i) / Double(count) * 0.65
            let t = min(1, max(0, (progress - start) / 0.35))
            let e = 1 - pow(1 - t, 3)
            var c = ctx
            c.opacity = e
            let r = slice.typographicBounds.rect
            c.translateBy(x: 0, y: (1 - e) * 40)
            c.translateBy(x: r.midX, y: r.midY)
            c.rotate(by: .degrees((1 - e) * (i.isMultiple(of: 2) ? 7 : -6)))
            c.translateBy(x: -r.midX, y: -r.midY)
            // Per-glyph blur is costly; only for short headlines.
            if e < 1 && count <= 28 { c.addFilter(.blur(radius: (1 - e) * 8)) }
            c.draw(slice)
        }
    }
}

/// Per-line kinetic type: lines slide up with a stagger.
struct KineticLines: TextRenderer, Animatable {
    var progress: Double
    var animatableData: Double {
        get { progress }
        set { progress = newValue }
    }

    func draw(layout: Text.Layout, in ctx: inout GraphicsContext) {
        let n = max(1, layout.count)
        for (i, line) in layout.enumerated() {
            let start = Double(i) / Double(n) * 0.45
            let t = min(1, max(0, (progress - start) / 0.55))
            let e = 1 - pow(1 - t, 4)
            var c = ctx
            c.opacity = e
            c.translateBy(x: (1 - e) * -10, y: (1 - e) * 26)
            c.draw(line)
        }
    }
}

/// Headline that animates in with a text renderer once visible.
struct KineticText: View {
    var text: String
    var font: Font
    var color: Color
    var perGlyph = false
    var duration: Double = 1.0
    var delay: Double = 0.15
    @State private var progress: Double = 0
    @Environment(\.slideStatic) private var isStatic
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        Group {
            if perGlyph {
                Text(text).font(font).foregroundStyle(color).textRenderer(KineticGlyphs(progress: isStatic ? 1 : progress))
            } else {
                Text(text).font(font).foregroundStyle(color).textRenderer(KineticLines(progress: isStatic ? 1 : progress))
            }
        }
        .onAppear {
            guard !isStatic else { return }
            if reduceMotion { withAnimation(.easeOut(duration: 0.2)) { progress = 1 }; return }
            withAnimation(.linear(duration: duration).delay(delay)) { progress = 1 }
            if perGlyph {
                let glyphs = text.filter { !$0.isWhitespace }.count
                for i in stride(from: 0, to: glyphs, by: 4) {
                    DispatchQueue.main.asyncAfter(deadline: .now() + delay + duration * Double(i) / Double(max(1, glyphs)) * 0.65) {
                        Haptics.shared.tick()
                    }
                }
            }
        }
    }
}

/// Big count-up number using numericText content transitions, with a drumroll → thud.
struct CountUp: View {
    var target: Int
    var font: Font
    var color: Color
    var duration: Double = 1.6
    var delay: Double = 0.4
    var format: (Int) -> String = { $0.huGroupedApp }
    @State private var value = 0
    @Environment(\.slideStatic) private var isStatic
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        Text(format(isStatic ? target : value))
            .font(font)
            .foregroundStyle(color)
            .monospacedDigit()
            .contentTransition(.numericText(value: Double(value)))
            .lineLimit(1)
            .minimumScaleFactor(0.4)
            .accessibilityLabel(format(target))
            .task {
                guard !isStatic else { return }
                if reduceMotion { value = target; Haptics.shared.thud(); return }
                try? await Task.sleep(nanoseconds: UInt64(delay * 1e9))
                Haptics.shared.drumroll()
                let steps = 16
                for i in 1...steps {
                    let t = Double(i) / Double(steps)
                    let e = t == 1 ? 1 : 1 - pow(2, -10 * t)
                    withAnimation(.snappy(duration: 0.1)) { value = Int((Double(target) * e).rounded()) }
                    try? await Task.sleep(nanoseconds: UInt64(duration / Double(steps) * 1e9))
                }
                value = target
            }
    }
}

extension Int {
    var huGroupedApp: String {
        let s = String(self)
        guard s.count > 3 else { return s }
        var out = ""
        for (i, ch) in s.reversed().enumerated() {
            if i > 0 && i % 3 == 0 { out.append("\u{202F}") }
            out.append(ch)
        }
        return String(out.reversed())
    }
}

/// Slow, low-amplitude MeshGradient made only from the slide's own colours.
struct SlideMesh: View {
    var palette: SlidePalette
    @Environment(\.slideStatic) private var isStatic
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        if isStatic || reduceMotion || ProcessInfo.processInfo.arguments.contains("-uitest") {
            mesh(t: 1.3)
        } else {
            TimelineView(.animation) { tl in
                mesh(t: tl.date.timeIntervalSinceReferenceDate)
            }
        }
    }

    private func mesh(t: Double) -> some View {
        let a: Float = 0.06
        func w(_ phase: Double) -> Float { Float(sin(t * 2 * .pi / 9 + phase)) * a }
        let bg = palette.bg
        let lighter = bg.mix(with: .white, by: 0.06)
        let darker = bg.mix(with: .black, by: 0.08)
        let acc = bg.mix(with: palette.accent, by: 0.18)
        let mid: Float = 0.5
        var pts: [SIMD2<Float>] = []
        pts.append(SIMD2<Float>(0, 0)); pts.append(SIMD2<Float>(mid + w(0), 0)); pts.append(SIMD2<Float>(1, 0))
        pts.append(SIMD2<Float>(0, mid + w(1))); pts.append(SIMD2<Float>(mid + w(2), mid + w(3))); pts.append(SIMD2<Float>(1, mid + w(4)))
        pts.append(SIMD2<Float>(0, 1)); pts.append(SIMD2<Float>(mid + w(5), 1)); pts.append(SIMD2<Float>(1, 1))
        let cols: [Color] = [darker, bg, lighter, bg, acc, bg, lighter, bg, darker]
        return MeshGradient(width: 3, height: 3, points: pts, colors: cols)
        .ignoresSafeArea()
    }
}

/// Paper-confetti burst (Canvas + TimelineView) for the big reveal.
struct ConfettiBurst: View {
    var colors: [Color]
    var count = 140
    @State private var start = Date()
    @Environment(\.slideStatic) private var isStatic
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    struct Bit { var x: Double; var y: Double; var vx: Double; var vy: Double; var rot: Double; var vr: Double; var w: Double; var h: Double; var c: Int; var tape: Bool }

    private var bits: [Bit] {
        var rng = SystemRandomNumberGenerator()
        return (0..<count).map { i in
            let angle = Double.random(in: -Double.pi * 0.95 ... -Double.pi * 0.05, using: &rng)
            let speed = Double.random(in: 420...1100, using: &rng)
            return Bit(x: 0.5, y: 0.62, vx: cos(angle) * speed, vy: sin(angle) * speed, rot: Double.random(in: 0...6.28, using: &rng),
                       vr: Double.random(in: -9...9, using: &rng), w: Double.random(in: 6...14, using: &rng), h: Double.random(in: 3...8, using: &rng),
                       c: i % max(1, colors.count), tape: i % 9 == 0)
        }
    }

    var body: some View {
        if isStatic || reduceMotion {
            EmptyView()
        } else {
            let seeded = bits
            TimelineView(.animation) { tl in
                let t = tl.date.timeIntervalSince(start)
                Canvas { ctx, size in
                    guard t < 3.2 else { return }
                    for b in seeded {
                        let drag = exp(-1.3 * t)
                        let x = b.x * size.width + b.vx * (1 - drag) / 1.3
                        let y = b.y * size.height + b.vy * (1 - drag) / 1.3 + 0.5 * 900 * t * t * 0.55
                        var c = ctx
                        c.opacity = max(0, 1 - max(0, t - 2.2))
                        c.translateBy(x: x, y: y)
                        c.rotate(by: .radians(b.rot + b.vr * t))
                        let rect = CGRect(x: -b.w / 2, y: -b.h / 2, width: b.tape ? b.w * 2.2 : b.w, height: b.h)
                        c.fill(Path(rect), with: .color(b.tape ? Theme.tape.opacity(0.9) : colors[b.c]))
                    }
                }
            }
            .allowsHitTesting(false)
            .onAppear { start = Date() }
        }
    }
}

/// Animated hand-drawn stroke.
struct DrawOn<S: Shape>: View {
    var shape: S
    var color: Color
    var lineWidth: CGFloat
    var duration: Double = 0.8
    var delay: Double = 0.3
    var haptic = true
    @State private var p: CGFloat = 0
    @Environment(\.slideStatic) private var isStatic
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        shape.trim(from: 0, to: isStatic ? 1 : p)
            .stroke(color, style: StrokeStyle(lineWidth: lineWidth, lineCap: .round, lineJoin: .round))
            .onAppear {
                guard !isStatic else { return }
                if reduceMotion { p = 1; return }
                withAnimation(.timingCurve(0.65, 0, 0.35, 1, duration: duration).delay(delay)) { p = 1 }
                if haptic { DispatchQueue.main.asyncAfter(deadline: .now() + delay) { Haptics.shared.pen(duration: duration) } }
            }
    }
}

/// Generic "appear" driver: returns true after `delay` (or immediately when static).
struct Appear<Content: View>: View {
    var delay: Double = 0.3
    var animation: Animation = .spring(response: 0.42, dampingFraction: 0.72)
    var haptic: (() -> Void)? = nil
    @ViewBuilder var content: (Bool) -> Content
    @State private var on = false
    @Environment(\.slideStatic) private var isStatic
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        content(isStatic || on)
            .onAppear {
                guard !isStatic else { return }
                if reduceMotion { withAnimation(.easeOut(duration: 0.2)) { on = true }; return }
                DispatchQueue.main.asyncAfter(deadline: .now() + delay) {
                    withAnimation(animation) { on = true }
                    haptic?()
                }
            }
    }
}
