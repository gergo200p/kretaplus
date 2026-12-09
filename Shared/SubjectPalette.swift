import SwiftUI

/// Per-subject colours (DESIGN.md §4). Matched on the folded subject name, falling back to a stable hash.
enum SubjectPalette {
    struct Entry { let color: Color; let onColor: Color }

    static let ink = Color(red: 0x12 / 255, green: 0x11 / 255, blue: 0x10 / 255)
    static let paper = Color(red: 0xF2 / 255, green: 0xED / 255, blue: 0xE3 / 255)

    static func hex(_ v: UInt32) -> Color {
        Color(red: Double((v >> 16) & 0xff) / 255, green: Double((v >> 8) & 0xff) / 255, blue: Double(v & 0xff) / 255)
    }

    static let table: [(keys: [String], hex: UInt32, darkText: Bool)] = [
        (["matematika", "matek"], 0xFF6A13, true),
        (["magyar", "irodalom", "nyelvtan"], 0xFFC93C, true),
        (["tortenelem"], 0xC4552B, false),
        (["angol"], 0x3DDC97, true),
        (["nemet", "francia", "spanyol", "olasz", "orosz", "latin"], 0x00B5A5, true),
        (["fizika"], 0x4D7CFE, false),
        (["kemia"], 0xB6F23D, true),
        (["biologia", "termeszettudomany"], 0x2FA84F, false),
        (["foldrajz"], 0x2EC4E6, true),
        (["informatika", "digitalis"], 0xF15BB5, true),
        (["testneveles", "sport"], 0xFF8FA3, true),
        (["enek", "zene"], 0x9B5DE5, false),
        (["rajz", "vizualis", "mozgokep"], 0xFEE440, true),
    ]
    static let fallback: [UInt32] = [0xFF6A13, 0x3DDC97, 0x2EC4E6, 0xF15BB5, 0xFFC93C, 0xB6F23D, 0x00B5A5, 0xFF8FA3]

    static func entry(for key: String) -> Entry {
        let k = key.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: Locale(identifier: "hu_HU"))
        if k.contains("osztalyfonok") || k.contains("etika") || k.contains("hit") {
            return Entry(color: hex(0xD9CFBD), onColor: ink)
        }
        if let row = table.first(where: { row in row.keys.contains { k.contains($0) } }) {
            return Entry(color: hex(row.hex), onColor: row.darkText ? ink : paper)
        }
        var h: UInt64 = 0xcbf29ce484222325
        for b in k.utf8 { h ^= UInt64(b); h = h &* 0x100000001b3 }
        return Entry(color: hex(fallback[Int(h % UInt64(fallback.count))]), onColor: ink)
    }

    static func color(_ key: String) -> Color { entry(for: key).color }
    static func onColor(_ key: String) -> Color { entry(for: key).onColor }
}
