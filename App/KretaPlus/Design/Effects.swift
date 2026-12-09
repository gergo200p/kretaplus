import SwiftUI

/// Animated film grain: a separate noise layer (Metal colorEffect on a grey rectangle) blended
/// over the content, so it also works over scroll views and text fields. Frozen with Reduce Motion.
struct GrainLayer: View {
    var amount: Double
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        Group {
            if reduceMotion || ProcessInfo.processInfo.arguments.contains("-uitest") {
                noise(seed: 1)
            } else {
                TimelineView(.periodic(from: .now, by: 1.0 / 12.0)) { tl in
                    noise(seed: Float(Int(tl.date.timeIntervalSinceReferenceDate * 12) % 97))
                }
            }
        }
        .blendMode(.overlay)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
        .ignoresSafeArea()
    }

    private func noise(seed: Float) -> some View {
        Rectangle().fill(Color(white: 0.5))
            .colorEffect(ShaderLibrary.kpGrain(.float(seed), .float(Float(amount * 4))))
    }
}

struct Grain: ViewModifier {
    var amount: Double
    func body(content: Content) -> some View {
        content.overlay { GrainLayer(amount: amount) }
    }
}

extension View {
    func grain(amount: Double = 0.06) -> some View { modifier(Grain(amount: amount)) }

    func halftone(_ dot: CGFloat) -> some View {
        layerEffect(ShaderLibrary.kpHalftone(.float(dot)), maxSampleOffset: CGSize(width: dot, height: dot))
    }

    func misregistered(_ tint: Color, offset: CGSize = CGSize(width: 2, height: 1.5)) -> some View {
        layerEffect(ShaderLibrary.kpMisregister(.float2(offset), .color(tint)), maxSampleOffset: offset)
    }
}
