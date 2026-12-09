import Foundation

/// KRÉTA sends homework and messages as HTML fragments. We only need readable text.
public enum HTMLText {
    public static func plain(_ html: String?) -> String {
        guard let html, !html.isEmpty else { return "" }
        var s = html
        for (pattern, rep) in [("<br\\s*/?>", "\n"), ("</p>", "\n"), ("</li>", "\n"), ("<li>", "• "), ("</div>", "\n")] {
            s = s.replacingOccurrences(of: pattern, with: rep, options: [.regularExpression, .caseInsensitive])
        }
        s = s.replacingOccurrences(of: "<[^>]+>", with: "", options: .regularExpression)
        let entities: [String: String] = ["&nbsp;": " ", "&amp;": "&", "&lt;": "<", "&gt;": ">", "&quot;": "\"", "&#39;": "'", "&apos;": "'", "&ndash;": "–", "&mdash;": "—", "&hellip;": "…",
                                          "&aacute;": "á", "&eacute;": "é", "&iacute;": "í", "&oacute;": "ó", "&ouml;": "ö", "&odblac;": "ő",
                                          "&uacute;": "ú", "&uuml;": "ü", "&udblac;": "ű", "&Aacute;": "Á", "&Eacute;": "É", "&Iacute;": "Í",
                                          "&Oacute;": "Ó", "&Ouml;": "Ö", "&Odblac;": "Ő", "&Uacute;": "Ú", "&Uuml;": "Ü", "&Udblac;": "Ű"]
        for (k, v) in entities { s = s.replacingOccurrences(of: k, with: v) }
        // Numeric entities
        while let r = s.range(of: "&#[0-9]+;", options: .regularExpression) {
            let num = s[r].dropFirst(2).dropLast()
            let rep = UInt32(num).flatMap(Unicode.Scalar.init).map { String(Character($0)) } ?? ""
            s.replaceSubrange(r, with: rep)
        }
        let lines = s.components(separatedBy: "\n").map { $0.trimmingCharacters(in: .whitespaces) }
        var out: [String] = []
        for l in lines { if !(l.isEmpty && (out.last?.isEmpty ?? true)) { out.append(l) } }
        return out.joined(separator: "\n").trimmingCharacters(in: .whitespacesAndNewlines)
    }
}
