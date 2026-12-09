import SwiftUI

/// Hand-drawn ellipse (red-pen circle). Slightly overshoots its start like a real pen stroke.
struct PenCircle: Shape {
    var seed: Int = 1
    var turns: Double = 1.1
    func path(in rect: CGRect) -> Path {
        var p = Path()
        let cx = rect.midX, cy = rect.midY, rx = rect.width / 2, ry = rect.height / 2
        let phase = Double(seed % 7) * 0.7 + 2.2
        let n = 90
        for i in 0...n {
            let f = Double(i) / Double(n)
            let t = f * .pi * 2 * turns + phase
            let wob = 1 + 0.035 * sin(3 * t + Double(seed)) + 0.02 * sin(7 * t) + f * 0.07
            let pt = CGPoint(x: cx + rx * wob * cos(t), y: cy + ry * wob * sin(t))
            if i == 0 { p.move(to: pt) } else { p.addLine(to: pt) }
        }
        return p
    }
}

/// Slightly wavy horizontal stroke (strike-through / underline).
struct PenLine: Shape {
    var seed: Int = 3
    var amplitude: CGFloat = 1.6
    func path(in rect: CGRect) -> Path {
        var p = Path()
        let n = 24
        for i in 0...n {
            let f = CGFloat(i) / CGFloat(n)
            let x = rect.minX + rect.width * f
            let y = rect.midY + amplitude * sin(f * 9 + CGFloat(seed)) - f * 1.5
            if i == 0 { p.move(to: .init(x: x, y: y)) } else { p.addLine(to: .init(x: x, y: y)) }
        }
        return p
    }
}

/// Hand-drawn arrow (comeback slide).
struct PenArrow: Shape {
    func path(in rect: CGRect) -> Path {
        var p = Path()
        let a = CGPoint(x: rect.minX, y: rect.maxY - rect.height * 0.1)
        let c1 = CGPoint(x: rect.minX + rect.width * 0.35, y: rect.maxY + rect.height * 0.15)
        let c2 = CGPoint(x: rect.minX + rect.width * 0.55, y: rect.minY + rect.height * 0.15)
        let b = CGPoint(x: rect.maxX, y: rect.minY + rect.height * 0.08)
        p.move(to: a); p.addCurve(to: b, control1: c1, control2: c2)
        p.move(to: b); p.addLine(to: .init(x: b.x - rect.width * 0.16, y: b.y + rect.height * 0.02))
        p.move(to: b); p.addLine(to: .init(x: b.x - rect.width * 0.05, y: b.y + rect.height * 0.2))
        return p
    }
}

/// A grade written and circled in red pen. Animates the stroke on first appearance.
struct CircledGrade: View {
    var text: String
    var size: CGFloat = 34
    var color: Color = Theme.redPen
    var seed: Int = 1
    var animate: Bool = true
    @State private var drawn: CGFloat = 0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        Text(text)
            .font(KFont.condensed(size))
            .foregroundStyle(color)
            .frame(width: size * 1.25, height: size * 1.25)
            .overlay {
                PenCircle(seed: seed)
                    .trim(from: 0, to: drawn)
                    .stroke(color, style: StrokeStyle(lineWidth: max(1.6, size / 16), lineCap: .round, lineJoin: .round))
                    .padding(-size * 0.08)
            }
            .onAppear {
                if !animate || reduceMotion { drawn = 1; return }
                withAnimation(.timingCurve(0.65, 0, 0.35, 1, duration: 0.55).delay(0.1)) { drawn = 1 }
            }
            .accessibilityLabel("Jegy: \(text)")
    }
}

/// Highlighter swipe behind content ("now").
struct Highlighter: ViewModifier {
    var color: Color = Theme.highlighter
    var active: Bool
    @State private var progress: CGFloat = 0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func body(content: Content) -> some View {
        content.background(alignment: .leading) {
            if active {
                GeometryReader { geo in
                    Rectangle()
                        .fill(color.opacity(0.85))
                        .frame(width: geo.size.width * progress + 8, height: geo.size.height * 0.62)
                        .rotationEffect(.degrees(-0.8))
                        .offset(x: -4, y: geo.size.height * 0.22)
                }
                .onAppear {
                    if reduceMotion { progress = 1 } else {
                        withAnimation(.timingCurve(0.65, 0, 0.35, 1, duration: 0.5)) { progress = 1 }
                    }
                }
            }
        }
    }
}

extension View {
    func highlighted(_ active: Bool = true, color: Color = Theme.highlighter) -> some View { modifier(Highlighter(color: color, active: active)) }
}

/// Washi tape strip.
struct WashiTape: View {
    var color: Color
    var width: CGFloat = 54
    var angle: Angle = .degrees(-4)
    @State private var shown: CGFloat = 0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ZStack {
            Rectangle().fill(color.opacity(0.82))
            // stripes
            Canvas { ctx, size in
                var x: CGFloat = -size.height
                while x < size.width {
                    var p = Path()
                    p.move(to: .init(x: x, y: size.height)); p.addLine(to: .init(x: x + size.height, y: 0))
                    ctx.stroke(p, with: .color(.white.opacity(0.18)), lineWidth: 3)
                    x += 9
                }
            }
        }
        .mask(TornEdges())
        .frame(width: width, height: 16)
        .scaleEffect(x: shown, y: 1, anchor: .leading)
        .rotationEffect(angle)
        .onAppear {
            if reduceMotion { shown = 1 } else { withAnimation(.snappy(duration: 0.22).delay(0.12)) { shown = 1 } }
        }
        .accessibilityHidden(true)
    }
}

/// Tape with zig-zag torn ends.
struct TornEdges: Shape {
    func path(in rect: CGRect) -> Path {
        var p = Path()
        let teeth = 5
        let h = rect.height / CGFloat(teeth)
        p.move(to: .init(x: rect.minX + 2, y: rect.minY))
        p.addLine(to: .init(x: rect.maxX - 2, y: rect.minY))
        for i in 0..<teeth {
            p.addLine(to: .init(x: rect.maxX - (i % 2 == 0 ? 0 : 3), y: rect.minY + h * CGFloat(i) + h / 2))
        }
        p.addLine(to: .init(x: rect.maxX - 2, y: rect.maxY))
        p.addLine(to: .init(x: rect.minX + 2, y: rect.maxY))
        for i in (0..<teeth).reversed() {
            p.addLine(to: .init(x: rect.minX + (i % 2 == 0 ? 0 : 3), y: rect.minY + h * CGFloat(i) + h / 2))
        }
        p.closeSubpath()
        return p
    }
}

/// Correction tape over old text with the new text written on top (substitution).
struct CorrectionTape: View {
    var old: String
    var new: String
    @State private var progress: CGFloat = 0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ZStack(alignment: .leading) {
            Text(old).font(.subheadline).foregroundStyle(Theme.pencil)
            // Tape is as wide as the wider of the two names, so the correction always covers.
            ZStack(alignment: .leading) {
                Text(old).font(.subheadline)
                Text(new).font(.subheadline.weight(.semibold)).padding(.leading, 4)
            }
            .hidden()
            .padding(.horizontal, 3)
            .background(Theme.tape.shadow(.drop(color: .black.opacity(0.25), radius: 0, x: 0, y: 1)))
            .scaleEffect(x: progress, y: 1, anchor: .leading)
            Text(new).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.ballpoint)
                .padding(.leading, 4)
                .opacity(progress)
        }
        .onAppear { if reduceMotion { progress = 1 } else { withAnimation(.snappy(duration: 0.3).delay(0.15)) { progress = 1 } } }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Helyettesítés: \(new), \(old) helyett")
    }
}

/// Paper slip: straight edges, print shadow, stable tilt, optional washi tape.
struct PaperSlip: ViewModifier {
    var id: String
    var tape: Color?
    var tilt: Double = 1.6
    var fill: Color?
    @Environment(\.colorScheme) private var scheme
    @State private var placed = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func body(content: Content) -> some View {
        content
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(fill ?? (scheme == .dark ? Theme.paper : Color.white))
            .clipShape(RoundedRectangle(cornerRadius: 2))
            .shadow(color: .black.opacity(0.35), radius: 0, x: 0, y: 3)
            .overlay(alignment: .top) {
                if let tape { WashiTape(color: tape).offset(y: -8) }
            }
            .environment(\.colorScheme, .light)
            .rotationEffect(placed ? slipAngle(id, range: tilt) : slipAngle(id, range: tilt * 2.5))
            .offset(y: placed ? 0 : -14)
            .opacity(placed ? 1 : 0)
            .onAppear {
                if reduceMotion { placed = true } else { withAnimation(.spring(response: 0.42, dampingFraction: 0.72)) { placed = true } }
            }
    }
}

extension View {
    func paperSlip(id: String, tape: Color? = nil, tilt: Double = 1.6, fill: Color? = nil) -> some View {
        modifier(PaperSlip(id: id, tape: tape, tilt: tilt, fill: fill))
    }
}

/// Die-cut sticker: white outline + hard shadow.
struct Sticker<Content: View>: View {
    var color: Color
    var angle: Angle = .degrees(-6)
    @ViewBuilder var content: Content
    var body: some View {
        content
            .padding(.horizontal, 12).padding(.vertical, 7)
            .background(color, in: Capsule())
            .overlay(Capsule().stroke(.white, lineWidth: 3))
            .shadow(color: .black.opacity(0.4), radius: 0, x: 1, y: 3)
            .rotationEffect(angle)
    }
}
