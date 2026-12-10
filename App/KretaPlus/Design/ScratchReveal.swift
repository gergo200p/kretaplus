import SwiftUI

/// Scratch-to-reveal: a paper/foil cover you scratch away with a finger. Tap also reveals
/// (and is the only way with Reduce Motion). Calls `onReveal` once ≥ 55 % is cleared.
struct ScratchReveal<Content: View, Cover: View>: View {
    var lineWidth: CGFloat = 44
    var threshold: Double = 0.55
    /// How far the cover bleeds past the content (hand-drawn circles overshoot their frame).
    var bleed: CGFloat = 0
    var onReveal: () -> Void = {}
    @ViewBuilder var content: Content
    @ViewBuilder var cover: Cover

    @State private var strokes: [[CGPoint]] = []
    @State private var revealed = false
    @State private var touched: Set<Int> = []
    @State private var lastPoint: (CGPoint, Date)?
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        GeometryReader { geo in
            ZStack {
                // While covered, keep overshooting ink (hand-drawn circles) inside the foil.
                content
                    .mask { Rectangle().padding(revealed ? -200 : -bleed) }
                if !revealed {
                    cover
                        .padding(-bleed)
                        .mask {
                            Canvas { ctx, size in
                                ctx.fill(Path(CGRect(origin: .zero, size: size)), with: .color(.black))
                                ctx.blendMode = .destinationOut
                                for s in strokes {
                                    var p = Path()
                                    p.addLines(s)
                                    if s.count == 1, let pt = s.first { p.addEllipse(in: CGRect(x: pt.x - lineWidth / 2, y: pt.y - lineWidth / 2, width: lineWidth, height: lineWidth)) }
                                    ctx.stroke(p, with: .color(.black), style: StrokeStyle(lineWidth: lineWidth, lineCap: .round, lineJoin: .round))
                                }
                            }
                        }
                        .transition(.opacity)
                        .gesture(
                            DragGesture(minimumDistance: 0)
                                .onChanged { v in
                                    if reduceMotion { return }
                                    if v.translation == .zero { strokes.append([v.location]) } else if strokes.isEmpty { strokes.append([v.location]) } else { strokes[strokes.count - 1].append(v.location) }
                                    mark(v.location, in: geo.size)
                                    let now = Date()
                                    if case let (lp, lt)? = lastPoint {
                                        let speed = hypot(v.location.x - lp.x, v.location.y - lp.y) / max(0.001, now.timeIntervalSince(lt))
                                        Haptics.shared.scratch(speed: speed)
                                    }
                                    lastPoint = (v.location, now)
                                }
                                .onEnded { v in
                                    Haptics.shared.stopScratch()
                                    lastPoint = nil
                                    if abs(v.translation.width) < 4 && abs(v.translation.height) < 4 { reveal() }
                                    else { strokes.append([]) }
                                }
                        )
                }
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityAction(named: "Felfedés") { reveal() }
    }

    private func mark(_ p: CGPoint, in size: CGSize) {
        let cols = 8, rows = 8
        let r = lineWidth / 2
        for dx in stride(from: -r, through: r, by: r) {
            for dy in stride(from: -r, through: r, by: r) {
                let c = Int(((p.x + dx) / max(1, size.width)) * CGFloat(cols)), rr = Int(((p.y + dy) / max(1, size.height)) * CGFloat(rows))
                if c >= 0 && c < cols && rr >= 0 && rr < rows { touched.insert(rr * cols + c) }
            }
        }
        if Double(touched.count) / Double(cols * rows) >= threshold { reveal() }
    }

    private func reveal() {
        guard !revealed else { return }
        Haptics.shared.stopScratch()
        Haptics.shared.thud()
        withAnimation(.spring(response: 0.42, dampingFraction: 0.72)) { revealed = true }
        onReveal()
    }
}

/// Grey foil cover with a scribbled hint.
struct FoilCover: View {
    var hint: String = "kaparj"
    var color: Color = Theme.pencil
    var body: some View {
        ZStack {
            Rectangle().fill(color)
            Canvas { ctx, size in
                var x: CGFloat = -size.height
                while x < size.width {
                    var p = Path(); p.move(to: .init(x: x, y: size.height)); p.addLine(to: .init(x: x + size.height, y: 0))
                    ctx.stroke(p, with: .color(.white.opacity(0.12)), lineWidth: 1)
                    x += 5
                }
            }
            Text(hint).marginNote(Theme.ink.opacity(0.7), size: 11)
        }
    }
}
