import Foundation

/// Reads (never verifies) the payload of a JWT. Used only to label an account after a login on
/// KRÉTA's own page, where the app never sees what the user typed.
public enum JWTClaims {
    public static func decode(_ token: String) -> [String: Any]? {
        let parts = token.split(separator: ".", omittingEmptySubsequences: false)
        guard parts.count == 3 else { return nil }
        var b64 = parts[1].replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
        while b64.count % 4 != 0 { b64 += "=" }
        guard let data = Data(base64Encoded: b64),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return nil }
        return obj
    }

    /// First non-empty string claim among `keys`.
    public static func string(_ token: String?, _ keys: [String]) -> String? {
        guard let token, let c = decode(token) else { return nil }
        for k in keys {
            if let s = c[k] as? String, !s.isEmpty { return s }
            if let n = c[k] as? NSNumber { return n.stringValue }
        }
        return nil
    }
}

extension TokenSet {
    /// User name from the KRÉTA token claims, if present.
    public var kretaUserName: String? {
        JWTClaims.string(accessToken, ["kreta:user_name", "kreta:username", "preferred_username"])
            ?? JWTClaims.string(idToken, ["kreta:user_name", "preferred_username"])
    }
    /// Institute code from the KRÉTA token claims, if present and well-formed.
    public var kretaInstituteCode: String? {
        guard let c = JWTClaims.string(accessToken, ["kreta:institute_code"]) ?? JWTClaims.string(idToken, ["kreta:institute_code"]) else { return nil }
        let code = c.lowercased()
        return InstituteDirectory.isValidCode(code) ? code : nil
    }
}
