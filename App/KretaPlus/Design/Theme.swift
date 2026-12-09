import SwiftUI

/// Tokens from DESIGN.md. Dark mode first: the page is xerox-black, slips are paper.
enum Theme {
    static let ink = SubjectPalette.ink
    static let inkRaised = Color(red: 0x1C / 255, green: 0x1A / 255, blue: 0x18 / 255)
    static let paper = SubjectPalette.paper
    static let paperShade = Color(red: 0xE3 / 255, green: 0xDC / 255, blue: 0xCD / 255)
    static let pencil = Color(red: 0x8C / 255, green: 0x87 / 255, blue: 0x7D / 255)
    static let redPen = Color(red: 0xE5 / 255, green: 0x32 / 255, blue: 0x2D / 255)
    static let highlighter = Color(red: 0xF4 / 255, green: 0xE0 / 255, blue: 0x4D / 255)
    static let tape = Color(red: 0xFA / 255, green: 0xF8 / 255, blue: 0xF2 / 255)
    static let ballpoint = Color(red: 0x23 / 255, green: 0x46 / 255, blue: 0xD8 / 255)

    /// Page background that adapts: ink in dark mode, paper in light mode.
    static func page(_ scheme: ColorScheme) -> Color { scheme == .dark ? ink : paper }
    static func pageText(_ scheme: ColorScheme) -> Color { scheme == .dark ? paper : ink }
    static func slip(_ scheme: ColorScheme) -> Color { scheme == .dark ? inkRaised : Color.white.opacity(0.55) }

    static let marginX: CGFloat = 52
    static let contentX: CGFloat = 64
}

enum AccentChoice: String, CaseIterable, Identifiable {
    case redPen, highlighter, ballpoint, mint
    var id: String { rawValue }
    var color: Color {
        switch self {
        case .redPen: return Theme.redPen
        case .highlighter: return Theme.highlighter
        case .ballpoint: return Theme.ballpoint
        case .mint: return SubjectPalette.hex(0x3DDC97)
        }
    }
    var label: String {
        switch self {
        case .redPen: return "Piros toll"
        case .highlighter: return "Szövegkiemelő"
        case .ballpoint: return "Golyóstoll"
        case .mint: return "Menta"
        }
    }
}

/// Kreta Display = Bricolage Grotesque static instances (OFL), see DESIGN.md §3.
enum KFont {
    static func condensed(_ size: CGFloat) -> Font { .custom("KretaDisplay-CondensedExtraBold", size: size) }
    static func display(_ size: CGFloat) -> Font { .custom("KretaDisplay-ExtraBold", size: size) }
    static func semi(_ size: CGFloat, relativeTo style: Font.TextStyle = .headline) -> Font {
        .custom("KretaDisplay-SemiBold", size: size, relativeTo: style)
    }
    static func note(_ size: CGFloat = 12) -> Font { .custom("KretaDisplay-CondensedMedium", size: size, relativeTo: .caption) }
}

extension View {
    /// Margin note: small caps, wide tracking, pencil grey.
    func marginNote(_ color: Color = Theme.pencil, size: CGFloat = 12) -> some View {
        self.font(KFont.note(size)).tracking(1.1).textCase(.uppercase).foregroundStyle(color)
    }
}

/// Stable small rotation for "placed paper" from an id (−2°…+2°).
func slipAngle(_ id: String, range: Double = 2) -> Angle {
    var h: UInt64 = 0xcbf29ce484222325
    for b in id.utf8 { h ^= UInt64(b); h = h &* 0x100000001b3 }
    return .degrees(Double(h % 1000) / 1000 * range * 2 - range)
}
