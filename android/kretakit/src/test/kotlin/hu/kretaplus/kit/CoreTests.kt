package hu.kretaplus.kit

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CryptoTests {
    @Test fun sha256Vectors() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Pkce.sha256Hex("abc"))
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", Pkce.sha256Hex(""))
    }

    @Test fun pkceChallengeMatchesKnownPair() {
        assertEquals("HByZRRnPGb-Ko_wTI7ibIba1HQ6lor0ws4bcgReuYSQ", Pkce("DSpuqj_HhDX4wzQIbtn8lr8NLE5wEi1iVLMtMK0jY6c").challenge)
        val r = Pkce.random()
        assertEquals(43, r.verifier.length)
        assertFalse(r.verifier.contains("="))
    }

    @Test fun formEncodingRoundTrips() {
        val fields = listOf("a b" to "ő+ű/=&", "ReturnUrl" to "/connect/authorize/callback?x=1&y=2")
        assertEquals(fields.toMap(), FormEncoding.decode(FormEncoding.encode(fields)))
        assertEquals("a%20b", FormEncoding.escape("a b"))
    }
}

class RedactionTests {
    @Test fun passwordsAndTokensAreRedacted() {
        val form = "ReturnUrl=%2Fconnect&UserName=72345678901&Password=titkos123&InstituteCode=demo&__RequestVerificationToken=CfDJ8xyz"
        val r = Redactor.redact(form)
        assertFalse(r.contains("titkos123"))
        assertFalse(r.contains("CfDJ8xyz"))
        assertTrue(r.contains("UserName=72345678901"))
        assertTrue(r.contains("InstituteCode=demo"))

        val json = """{"access_token":"eyJhbGciOi.eyJzdWIiOiIx.c2ln","refresh_token":"abc123","expires_in":1800}"""
        val rj = Redactor.redact(json)
        assertFalse(rj.contains("abc123"))
        assertFalse(rj.contains("eyJhbGciOi"))
        assertTrue(rj.contains("1800"))

        assertFalse(Redactor.redact("Authorization: Bearer abc.def-ghi").contains("abc.def-ghi"))
        val refreshForm = "institute_code=demo&refresh_token=RT-SECRET&grant_type=refresh_token"
        assertFalse(Redactor.redact(refreshForm).contains("RT-SECRET"))
        assertTrue(Redactor.redact(refreshForm).contains("institute_code=demo"))
        assertTrue(Redactor.redact("code_challenge=XYZ&code=SECRETCODE").contains("code_challenge=XYZ"))
        assertFalse(Redactor.redact("code_challenge=XYZ&code=SECRETCODE").contains("SECRETCODE"))
    }

    @Test fun debugLogNeverStoresPassword() {
        val log = DebugLog()
        val req = HttpRequest.form("https://idp.e-kreta.hu/account/login", listOf("UserName" to "u", "Password" to "jelszo!42"))
        log.logExchange(req, HttpResponse(302), null, 100)
        val text = log.exportText()
        assertFalse(text.contains("jelszo"))
        assertTrue(text.contains("[REDACTED]"))
    }

    @Test fun debugLogPersistsRedactedEntries() {
        val dir = Files.createTempDirectory("dbg").toFile()
        val f = File(dir, "log.json")
        DebugLog(f).add(DebugEntry.Kind.Info, "hello", "Password=titok")
        val again = DebugLog(); again.configure(f)
        assertEquals("hello", again.entries.value.single().title)
        assertFalse(f.readText().contains("titok"))
    }
}

class DecodingTests {
    private fun <T> decode(s: KSerializer<T>, name: String): T = KretaJson.decodeFromString(s, Fixture.text(name))

    @Test fun grades() {
        val g = decode(ListSerializer(ErtekelesDTO.serializer()), "Ertekelesek.json").mapNotNull { it.toModel() }
        assertEquals(5, g.size)
        assertEquals(4, g[0].value); assertEquals(200, g[0].weightPercent); assertEquals("Matematika", g[0].subject.name)
        assertEquals("Írásbeli témazáró dolgozat", g[0].mode)
        assertNotNull(g[1].seenAt)
        assertEquals(GradeType.HalfYear, g[3].type)
        assertNull(g[4].value, "text evaluations have no numeric value")
        assertEquals("Kiválóan megfelelt", g[4].textValue)
    }

    @Test fun timetableFlagsCancellationsAndSubstitutions() {
        val l = decode(ListSerializer(OrarendElemDTO.serializer()), "OrarendElemek.json").mapNotNull { it.toModel() }
        assertEquals(3, l.size, "TanevRendjeEsemeny is not a lesson")
        assertFalse(l[0].isCancelled); assertFalse(l[0].isSubstituted)
        assertTrue(l[1].isSubstituted); assertEquals("Helyettes Hanna", l[1].substituteTeacher)
        assertTrue(l[2].isCancelled)
        assertEquals("8:00", KretaDate.time(l[0].start), "UTC → Budapest")
        assertEquals("77", l[0].homeworkId)
    }

    @Test fun otherEndpoints() {
        val t = decode(ListSerializer(SzamonkeresDTO.serializer()), "BejelentettSzamonkeresek.json").mapNotNull { it.toModel() }
        assertEquals("Írásbeli témazáró dolgozat", t.first().mode)
        assertEquals("Fizika", t.first().subject.name)
        val h = decode(ListSerializer(HaziFeladatDTO.serializer()), "HaziFeladatok.json").mapNotNull { it.toModel() }
        assertEquals("Tankönyv 112/4–9.\nLevezetéssel & ellenőrzéssel!\n• a) feladat\n• b) feladat", h.first().text)
        val a = decode(ListSerializer(MulasztasDTO.serializer()), "Mulasztasok.json").mapNotNull { it.toModel() }
        assertEquals(listOf(AbsenceKind.Absence, AbsenceKind.Late), a.map { it.kind })
        assertEquals(7, a[1].minutesLate); assertEquals(Justification.Justified, a[0].justification)
        assertEquals(Justification.Pending, a[1].justification)
        val m = decode(ListSerializer(PostaladaElemDTO.serializer()), "postaladaelemek.json").mapNotNull { it.toModel() }
        assertEquals(1, m.size, "sent messages are filtered out")
        assertEquals(listOf("meghivo.pdf"), m[0].attachmentNames)
        val one = decode(PostaladaElemDTO.serializer(), "postaladaelem_9001.json").toModel()
        assertEquals("Kedves Szülők!\nA szülői értekezlet csütörtökön 17:00-kor lesz.", one?.body)
        val cal = decode(ListSerializer(TanevRendjeDTO.serializer()), "TanevRendjeElemek.json").mapNotNull { it.toModel() }
        assertEquals(listOf(CalendarDayKind.SchoolBreak, CalendarDayKind.LastDay), cal.map { it.kind })
        val inst = InstituteDirectory.parse(Fixture.text("Institute.json"))
        assertEquals(0, InstituteDirectory.search("kepzelt gimi", inst).size)
        assertEquals("demo-iskola", InstituteDirectory.search("képzelt", inst).first().code)
        assertEquals("pelda-szakgimi", InstituteDirectory.search("GYOR", inst).first().code)
        val pascal = """{"institutes":[{"InstituteCode":"Pelda-Iskola","Name":"Példa Iskola","City":"Győr"},{"InstituteCode":"x.evil.com/","Name":"Rossz"}]}"""
        val parsed = InstituteDirectory.parse(pascal)
        assertEquals(listOf("pelda-iskola"), parsed.map { it.code })
        assertEquals("Győr", parsed.first().city)
        val plain = """[{"instituteCode":"demo-iskola","name":"Demó","city":"Budapest"},{"instituteCode":"demo-iskola","name":"Dupla"}]"""
        assertEquals(1, InstituteDirectory.parse(plain).size)
        assertTrue(InstituteDirectory.parse("<html>").isEmpty())
    }

    @Test fun dateParsing() {
        assertNotNull(KretaDate.parse("2026-10-13T08:00:00.1234567Z"))
        assertNotNull(KretaDate.parse("2026-12-08T14:30:00"))
        assertNotNull(KretaDate.parse("2026-12-08"))
        assertNull(KretaDate.parse(""))
        assertEquals("dec. 9., szerda", KretaDate.dayLabel(KretaDate.make(2026, 12, 9)))
    }

    @Test fun snapshotSurvivesFileStoreRoundTrip() {
        val s = DemoData.snapshot(KretaDate.make(2026, 12, 9, 10, 0))
        val store = FileStore(Files.createTempDirectory("fs").toFile())
        store.save(Snapshot.serializer(), s, "snap.json")
        assertEquals(s, store.load(Snapshot.serializer(), "snap.json"))
        assertNull(store.load(Snapshot.serializer(), "missing.json"))
    }
}

class SyncTests {
    @Test fun fullSyncProducesSnapshotAndStatus(): Unit = runBlocking {
        val h = Harness()
        h.auth.signIn(h.creds)
        val engine = h.engine()
        val (snap, outcome) = engine.sync(null)
        assertEquals(SyncOutcome.Success(emptyList()), outcome)
        assertEquals("Teszt Elek", snap?.student?.name)
        assertEquals("10.B", snap?.student?.className)
        assertEquals(3.61, snap?.classAverages?.first()?.classAverage)
        assertTrue(snap!!.lessons.isNotEmpty())
        assertEquals(SyncStatus.Health.Fresh, engine.status.health(h.clock.now))
    }

    @Test fun syncAfterLongPauseRecoversViaRelogin(): Unit = runBlocking {
        val h = Harness()
        h.auth.signIn(h.creds)
        h.clock.advance(86400L * 10)
        h.server.validRefreshTokens.clear()
        val (_, outcome) = h.engine().sync(null)
        assertEquals(SyncOutcome.Success(emptyList()), outcome)
        assertEquals(2, h.server.loginPosts)
    }

    @Test fun syncWithRejectedPasswordAsksForLogin(): Unit = runBlocking {
        val h = Harness()
        h.auth.signIn(h.creds)
        h.clock.advance(86400)
        h.server.validRefreshTokens.clear()
        h.server.password = "megvaltozott"
        val engine = h.engine()
        val (_, outcome) = engine.sync(null)
        assertEquals(SyncOutcome.NeedsLogin, outcome)
        assertEquals(SyncStatus.Health.Failing, engine.status.health(h.clock.now))
        assertNotNull(engine.status.lastError)
    }

    @Test fun statusLabelsAndStaleness() {
        val now = KretaDate.make(2026, 12, 9, 12, 0)
        var s = SyncStatus(lastSuccess = now.minusSeconds(12 * 60))
        assertEquals("Szinkron: 12 perce", s.label(now))
        assertEquals(SyncStatus.Health.Fresh, s.health(now))
        s = s.copy(lastSuccess = now.minusSeconds(7 * 3600))
        assertEquals(SyncStatus.Health.Stale, s.health(now))
        assertEquals(SyncStatus.Health.Never, SyncStatus().health(now))
    }

    @Test fun mergeKeepsHistoryOutsideFetchedRange() {
        val demo = DemoData.snapshot(KretaDate.make(2026, 12, 9, 10, 0))
        val from = KretaDate.make(2026, 12, 7); val to = KretaDate.make(2026, 12, 13)
        val fresh = demo.copy(lessons = demo.lessons.filter { it.start >= from && it.start <= to }.map { it.copy(room = "Új terem") })
        val merged = demo.merging(fresh, from, to)
        assertEquals(demo.lessons.size, merged.lessons.size)
        assertTrue(merged.lessons.filter { it.start >= from && it.start <= to }.all { it.room == "Új terem" })
    }
}
