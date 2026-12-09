import SwiftUI

/// Notebook grid (négyzetrácsos füzet).
struct GridPaper: View {
    var spacing: CGFloat = 20
    var color: Color = Theme.pencil.opacity(0.14)
    var margin: Bool = true
    var body: some View {
        Canvas { ctx, size in
            var p = Path()
            var x: CGFloat = 0
            while x <= size.width { p.move(to: .init(x: x, y: 0)); p.addLine(to: .init(x: x, y: size.height)); x += spacing }
            var y: CGFloat = 0
            while y <= size.height { p.move(to: .init(x: 0, y: y)); p.addLine(to: .init(x: size.width, y: y)); y += spacing }
            ctx.stroke(p, with: .color(color), lineWidth: 0.5)
            if margin {
                var m = Path(); m.move(to: .init(x: Theme.marginX, y: 0)); m.addLine(to: .init(x: Theme.marginX, y: size.height))
                ctx.stroke(m, with: .color(Theme.redPen.opacity(0.55)), lineWidth: 1)
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// Lined paper (vonalas füzet), 28 pt pitch.
struct LinedPaper: View {
    var pitch: CGFloat = 28
    var color: Color = Theme.pencil.opacity(0.18)
    var top: CGFloat = 0
    var body: some View {
        Canvas { ctx, size in
            var p = Path()
            var y = top + pitch
            while y <= size.height { p.move(to: .init(x: 0, y: y)); p.addLine(to: .init(x: size.width, y: y)); y += pitch }
            ctx.stroke(p, with: .color(color), lineWidth: 0.6)
            var m = Path(); m.move(to: .init(x: Theme.marginX, y: 0)); m.addLine(to: .init(x: Theme.marginX, y: size.height))
            ctx.stroke(m, with: .color(Theme.redPen.opacity(0.55)), lineWidth: 1)
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// Full-screen page: background colour + paper + grain.
struct NotebookPage<Content: View>: View {
    enum Kind { case grid, lined, plain }
    var kind: Kind = .grid
    @ViewBuilder var content: Content
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        ZStack(alignment: .topLeading) {
            Theme.page(scheme).ignoresSafeArea()
            Group {
                switch kind {
                case .grid: GridPaper()
                case .lined: LinedPaper()
                case .plain: Color.clear
                }
            }
            .ignoresSafeArea()
            content
        }
        .grain(amount: scheme == .dark ? 0.06 : 0.045)
    }
}
