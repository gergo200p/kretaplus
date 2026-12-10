import XCTest
@testable import KretaKit

final class CryptoTests: XCTestCase {
    func testSHA256Vectors() {
        XCTAssertEqual(SHA256Digest.hex(SHA256Digest.hash("abc")), "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
        XCTAssertEqual(SHA256Digest.hex(SHA256Digest.hash("")), "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
        let long = String(repeating: "a", count: 1000)
        XCTAssertEqual(SHA256Digest.hex(SHA256Digest.hash(long)), "41edece42d63e8d9bf515a9ba6932e1c20cbc9f5a5d134645adb5db1b9737ea3")
    }

    func testPKCEChallengeMatchesKnownPair() {
        XCTAssertEqual(PKCE(verifier: "DSpuqj_HhDX4wzQIbtn8lr8NLE5wEi1iVLMtMK0jY6c").challenge, "HByZRRnPGb-Ko_wTI7ibIba1HQ6lor0ws4bcgReuYSQ")
        let r = PKCE.random()
        XCTAssertEqual(r.verifier.count, 43)
        XCTAssertFalse(r.verifier.contains("="))
    }

    func testHMAC() {
        let mac = SHA256Digest.hmac(key: Array("key".utf8), message: Array("The quick brown fox jumps over the lazy dog".utf8))
        XCTAssertEqual(SHA256Digest.hex(mac), "f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8")
    }
}

final class RedactionTests: XCTestCase {
    func testPasswordsAndTokensAreRedacted() {
        let form = "ReturnUrl=%2Fconnect&UserName=72345678901&Password=titkos123&InstituteCode=demo&__RequestVerificationToken=CfDJ8xyz"
        let r = Redactor.redact(form)
        XCTAssertFalse(r.contains("titkos123"))
        XCTAssertFalse(r.contains("CfDJ8xyz"))
        XCTAssertTrue(r.contains("UserName=72345678901"))
        XCTAssertTrue(r.contains("InstituteCode=demo"))

        let json = #"{"access_token":"eyJhbGciOi.eyJzdWIiOiIx.c2ln","refresh_token":"abc123","expires_in":1800}"#
        let rj = Redactor.redact(json)
        XCTAssertFalse(rj.contains("abc123"))
        XCTAssertFalse(rj.contains("eyJhbGciOi"))
        XCTAssertTrue(rj.contains("1800"))

        let header = "Authorization: Bearer abc.def-ghi"
        XCTAssertFalse(Redactor.redact(header).contains("abc.def-ghi"))
        let refreshForm = "institute_code=demo&refresh_token=RT-SECRET&grant_type=refresh_token"
        XCTAssertFalse(Redactor.redact(refreshForm).contains("RT-SECRET"))
        XCTAssertTrue(Redactor.redact(refreshForm).contains("institute_code=demo"))
        XCTAssertTrue(Redactor.redact("code_challenge=XYZ&code=SECRETCODE").contains("code_challenge=XYZ"))
        XCTAssertFalse(Redactor.redact("code_challenge=XYZ&code=SECRETCODE").contains("SECRETCODE"))
    }

    func testDebugLogNeverStoresPassword() async {
        let log = DebugLog()
        let req = HTTPRequest.form(URL(string: "https://idp.e-kreta.hu/account/login")!, fields: [("UserName", "u"), ("Password", "jelszo!42")])
        await log.logExchange(req, HTTPResponse(status: 302), error: nil, duration: 0.1)
        let text = await log.exportText()
        XCTAssertFalse(text.contains("jelszo"))
        XCTAssertTrue(text.contains("[REDACTED]"))
    }
}

final class DecodingTests: XCTestCase {
    func decode<T: Decodable>(_ t: T.Type, _ name: String) throws -> T { try JSONDecoder().decode(t, from: Fixture.data(name)) }

    func testGrades() throws {
        let g = try decode([ErtekelesDTO].self, "Ertekelesek.json").compactMap { $0.toModel() }
        XCTAssertEqual(g.count, 5)
        XCTAssertEqual(g[0].value, 4); XCTAssertEqual(g[0].weightPercent, 200); XCTAssertEqual(g[0].subject.name, "Matematika")
        XCTAssertEqual(g[0].mode, "Írásbeli témazáró dolgozat")
        XCTAssertNotNil(g[1].seenAt)
        XCTAssertEqual(g[3].type, .halfYear)
        XCTAssertNil(g[4].value, "text evaluations have no numeric value")
        XCTAssertEqual(g[4].textValue, "Kiválóan megfelelt")
    }

    func testTimetableFlagsCancellationsAndSubstitutions() throws {
        let l = try decode([OrarendElemDTO].self, "OrarendElemek.json").compactMap { $0.toModel() }
        XCTAssertEqual(l.count, 3, "TanevRendjeEsemeny is not a lesson")
        XCTAssertFalse(l[0].isCancelled); XCTAssertFalse(l[0].isSubstituted)
        XCTAssertTrue(l[1].isSubstituted); XCTAssertEqual(l[1].substituteTeacher, "Helyettes Hanna")
        XCTAssertTrue(l[2].isCancelled)
        XCTAssertEqual(KretaDate.time(l[0].start), "8:00", "UTC → Budapest")
        XCTAssertEqual(l[0].homeworkId, "77")
    }

    func testOtherEndpoints() throws {
        let t = try decode([SzamonkeresDTO].self, "BejelentettSzamonkeresek.json").compactMap { $0.toModel() }
        XCTAssertEqual(t.first?.mode, "Írásbeli témazáró dolgozat")
        XCTAssertEqual(t.first?.subject.name, "Fizika")
        let h = try decode([HaziFeladatDTO].self, "HaziFeladatok.json").compactMap { $0.toModel() }
        XCTAssertEqual(h.first?.text, "Tankönyv 112/4–9.\nLevezetéssel & ellenőrzéssel!\n• a) feladat\n• b) feladat")
        let a = try decode([MulasztasDTO].self, "Mulasztasok.json").compactMap { $0.toModel() }
        XCTAssertEqual(a.map(\.kind), [.absence, .late]); XCTAssertEqual(a[1].minutesLate, 7); XCTAssertEqual(a[0].justification, .justified)
        XCTAssertEqual(a[1].justification, .pending)
        let m = try decode([PostaladaElemDTO].self, "postaladaelemek.json").compactMap { $0.toModel() }
        XCTAssertEqual(m.count, 1, "sent messages are filtered out")
        XCTAssertEqual(m[0].attachmentNames, ["meghivo.pdf"])
        let one = try decode(PostaladaElemDTO.self, "postaladaelem_9001.json").toModel()
        XCTAssertEqual(one?.body, "Kedves Szülők!\nA szülői értekezlet csütörtökön 17:00-kor lesz.")
        let cal = try decode([TanevRendjeDTO].self, "TanevRendjeElemek.json").compactMap { $0.toModel() }
        XCTAssertEqual(cal.map(\.kind), [.schoolBreak, .lastDay])
        let inst = try decode([InstituteDTO].self, "Institute.json").compactMap { $0.toModel() }
        XCTAssertEqual(InstituteDirectory.search("kepzelt gimi", in: inst).count, 0)
        XCTAssertEqual(InstituteDirectory.search("képzelt", in: inst).first?.code, "demo-iskola")
        XCTAssertEqual(InstituteDirectory.search("GYOR", in: inst).first?.code, "pelda-szakgimi")
        // The public directory's shape varies between clients' observations: accept both.
        let pascal = Data(#"{"institutes":[{"InstituteCode":"Pelda-Iskola","Name":"Példa Iskola","City":"Győr"},{"InstituteCode":"x.evil.com/","Name":"Rossz"}]}"#.utf8)
        let parsed = InstituteDirectory.parse(pascal)
        XCTAssertEqual(parsed.map(\.code), ["pelda-iskola"])
        XCTAssertEqual(parsed.first?.city, "Győr")
        let plain = Data(#"[{"instituteCode":"demo-iskola","name":"Demó","city":"Budapest"},{"instituteCode":"demo-iskola","name":"Dupla"}]"#.utf8)
        XCTAssertEqual(InstituteDirectory.parse(plain).count, 1)
        XCTAssertTrue(InstituteDirectory.parse(Data("<html>".utf8)).isEmpty)
    }

    func testDateParsing() {
        XCTAssertNotNil(KretaDate.parse("2026-10-13T08:00:00.1234567Z"))
        XCTAssertNotNil(KretaDate.parse("2026-12-08T14:30:00"))
        XCTAssertNotNil(KretaDate.parse("2026-12-08"))
        XCTAssertNil(KretaDate.parse(""))
        XCTAssertEqual(KretaDate.dayLabel(KretaDate.make(2026, 12, 9)), "dec. 9., szerda")
    }
}

final class SyncTests: XCTestCase {
    func testFullSyncProducesSnapshotAndStatus() async throws {
        let h = Harness()
        try await h.auth.signIn(h.creds)
        let c = h.clock
        let engine = SyncEngine(api: h.api, auth: h.auth, log: DebugLog(), now: { c.now })
        let (snap, outcome) = await engine.sync(cached: nil)
        XCTAssertEqual(outcome, .success(partial: []))
        XCTAssertEqual(snap?.student.name, "Teszt Elek")
        XCTAssertEqual(snap?.student.className, "10.B")
        XCTAssertEqual(snap?.classAverages.first?.classAverage, 3.61)
        XCTAssertFalse(snap?.lessons.isEmpty ?? true)
        let status = await engine.status
        XCTAssertEqual(status.health(now: c.now), .fresh)
    }

    func testSyncAfterLongPauseRecoversViaRelogin() async throws {
        let h = Harness()
        try await h.auth.signIn(h.creds)
        h.clock.advance(86400 * 10)
        h.server.validRefreshTokens.removeAll()
        let c = h.clock
        let engine = SyncEngine(api: h.api, auth: h.auth, log: DebugLog(), now: { c.now })
        let (_, outcome) = await engine.sync(cached: nil)
        XCTAssertEqual(outcome, .success(partial: []))
        XCTAssertEqual(h.server.loginPosts, 2)
    }

    func testSyncWithRejectedPasswordAsksForLogin() async throws {
        let h = Harness()
        try await h.auth.signIn(h.creds)
        h.clock.advance(86400)
        h.server.validRefreshTokens.removeAll()
        h.server.password = "megvaltozott"
        let c = h.clock
        let engine = SyncEngine(api: h.api, auth: h.auth, log: DebugLog(), now: { c.now })
        let (_, outcome) = await engine.sync(cached: nil)
        XCTAssertEqual(outcome, .needsLogin)
        let status = await engine.status
        XCTAssertEqual(status.health(now: c.now), .failing)
        XCTAssertNotNil(status.lastError)
    }

    func testStatusLabelsAndStaleness() {
        let now = KretaDate.make(2026, 12, 9, 12, 0)
        var s = SyncStatus(lastSuccess: now.addingTimeInterval(-12 * 60))
        XCTAssertEqual(s.label(now: now), "Szinkron: 12 perce")
        XCTAssertEqual(s.health(now: now), .fresh)
        s.lastSuccess = now.addingTimeInterval(-7 * 3600)
        XCTAssertEqual(s.health(now: now), .stale)
        XCTAssertEqual(SyncStatus().health(now: now), .never)
    }

    func testMergeKeepsHistoryOutsideFetchedRange() {
        let demo = DemoData.snapshot(now: KretaDate.make(2026, 12, 9, 10, 0))
        var fresh = demo
        let from = KretaDate.make(2026, 12, 7), to = KretaDate.make(2026, 12, 13)
        fresh.lessons = demo.lessons.filter { $0.start >= from && $0.start <= to }.map { var l = $0; l.room = "Új terem"; return l }
        let merged = demo.merging(fresh, lessonRange: from...to)
        XCTAssertEqual(merged.lessons.count, demo.lessons.count)
        XCTAssertTrue(merged.lessons.filter { $0.start >= from && $0.start <= to }.allSatisfy { $0.room == "Új terem" })
    }
}
