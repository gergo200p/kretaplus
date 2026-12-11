package hu.kretaplus.kit

import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.fail

/**
 * Live check against the real KRÉTA servers, with no real account: it downloads the public
 * school list and runs the whole headless login (login page → anti-forgery token → form post →
 * answer parsing) with a made-up username that cannot exist. The only passing outcome is
 * [AuthError.InvalidCredentials]: KRÉTA understood our request and said "wrong password".
 * Runs only when KRETA_LIVE_PROBE=1 (CI); writes build/live-probe.txt.
 */
class LiveProbeTests {
    @Test
    fun liveKretaLoginProtocol() = runBlocking {
        if (System.getenv("KRETA_LIVE_PROBE") != "1") return@runBlocking
        val report = StringBuilder()
        val out = File("build/live-probe.txt")
        fun line(s: String) { println("live-probe: $s"); report.appendLine(s) }
        try {
            val transport = OkHttpTransport()
            // The school list may be unavailable from abroad; the login itself is still probed.
            val schools = runCatching { InstituteDirectory(transport).fetchAll() }
                .onFailure { line("intézménylista: nem érhető el innen ($it)") }.getOrDefault(emptyList())
            if (schools.isNotEmpty()) line("intézménylista: ${schools.size} iskola")
            val code = schools.firstOrNull()?.code ?: "klik000000001"
            val fake = Credentials(code, "kretaplus-probe-${Pkce.randomToken(6)}", Pkce.randomToken(12))
            try {
                IdpClient(transport).login(fake)
                fail("a KRÉTA beengedett egy nem létező felhasználót?!")
            } catch (e: AuthError) {
                line("belépés kitalált adatokkal: ${e::class.simpleName} — ${e.message}")
                if (e !is AuthError.InvalidCredentials) fail("várt: InvalidCredentials, kapott: $e")
                line("OK: a teljes belépési folyamat lefutott, a KRÉTA a jelszót utasította el")
            }
        } catch (t: Throwable) {
            line("HIBA: $t")
            throw t
        } finally {
            out.parentFile?.mkdirs(); out.writeText(report.toString())
        }
    }
}
