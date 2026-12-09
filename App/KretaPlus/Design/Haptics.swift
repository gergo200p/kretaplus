import CoreHaptics
import UIKit

/// Core Haptics patterns named in MOTION.md.
final class Haptics: @unchecked Sendable {
    static let shared = Haptics()
    private var engine: CHHapticEngine?
    private var continuous: CHHapticAdvancedPatternPlayer?

    private init() {
        guard CHHapticEngine.capabilitiesForHardware().supportsHaptics else { return }
        engine = try? CHHapticEngine()
        engine?.isAutoShutdownEnabled = true
        engine?.resetHandler = { [weak self] in try? self?.engine?.start() }
        try? engine?.start()
    }

    private func play(_ events: [CHHapticEvent]) {
        guard let engine else { return }
        do {
            try engine.start()
            let player = try engine.makePlayer(with: CHHapticPattern(events: events, parameters: []))
            try player.start(atTime: CHHapticTimeImmediate)
        } catch {}
    }

    private func transient(_ intensity: Float, _ sharpness: Float, at t: TimeInterval = 0) -> CHHapticEvent {
        CHHapticEvent(eventType: .hapticTransient, parameters: [
            CHHapticEventParameter(parameterID: .hapticIntensity, value: intensity),
            CHHapticEventParameter(parameterID: .hapticSharpness, value: sharpness)], relativeTime: t)
    }

    func tick() { play([transient(0.4, 0.8)]) }
    func thud() { play([transient(1.0, 0.3)]) }

    func pen(duration: TimeInterval = 0.55) {
        play([CHHapticEvent(eventType: .hapticContinuous, parameters: [
            CHHapticEventParameter(parameterID: .hapticIntensity, value: 0.25),
            CHHapticEventParameter(parameterID: .hapticSharpness, value: 0.6)], relativeTime: 0, duration: duration)])
    }

    /// 8 accelerating ticks over 0.9 s, ending in a thud.
    func drumroll(reduced: Bool = false) {
        if reduced { thud(); return }
        var events: [CHHapticEvent] = []
        var t = 0.0
        for i in 0..<8 {
            events.append(transient(0.3 + Float(i) * 0.06, 0.7, at: t))
            t += 0.17 - Double(i) * 0.017
        }
        events.append(transient(1.0, 0.25, at: t + 0.05))
        play(events)
    }

    /// Scratch: continuous buzz whose intensity follows finger speed.
    func scratch(speed: CGFloat) {
        guard let engine else { return }
        let intensity = Float(min(1, max(0.1, speed / 1500)))
        do {
            if continuous == nil {
                let ev = CHHapticEvent(eventType: .hapticContinuous, parameters: [
                    CHHapticEventParameter(parameterID: .hapticIntensity, value: 0.4),
                    CHHapticEventParameter(parameterID: .hapticSharpness, value: 0.9)], relativeTime: 0, duration: 30)
                continuous = try engine.makeAdvancedPlayer(with: CHHapticPattern(events: [ev], parameters: []))
                try engine.start()
                try continuous?.start(atTime: CHHapticTimeImmediate)
            }
            try continuous?.sendParameters([CHHapticDynamicParameter(parameterID: .hapticIntensityControl, value: intensity, relativeTime: 0)],
                                           atTime: CHHapticTimeImmediate)
        } catch {}
    }

    func stopScratch() {
        try? continuous?.stop(atTime: CHHapticTimeImmediate)
        continuous = nil
    }
}
