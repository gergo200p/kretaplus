package hu.kretaplus.kit

import kotlinx.coroutines.delay
import java.io.IOException
import java.time.Instant

class TestClock(start: Instant) {
    @Volatile var now: Instant = start
        private set
    @Synchronized fun advance(seconds: Long) { now = now.plusSeconds(seconds) }
}

object Fixture {
    fun bytes(name: String): ByteArray =
        (Fixture::class.java.getResourceAsStream("/fixtures/$name") ?: error("missing fixture $name")).use { it.readBytes() }
    fun text(name: String): String = bytes(name).toString(Charsets.UTF_8)
}

/** An in-process fake of idp.e-kreta.hu + the ellenőrző API with rotating refresh tokens. */
class FakeKreta(private val clock: TestClock) : HttpTransport {
    private val lock = Any()
    var password = "helyes-jelszo"
    var username = "72345678901"
    var institute = "demo-iskola"
    var tokenLifetime = 1800L

    var loggedInSession = false
    val validRefreshTokens = mutableSetOf<String>()
    val validAccessTokens = mutableMapOf<String, Instant>()
    var issued = 0
    var refreshDelayMs = 0L
    var failRefreshWith: Int? = null
    var refreshNetworkError = false
    var apiReturns401Once = false
    var loginReturnsLoginPageRedirect = false

    var loginPosts = 0
    var refreshCalls = 0
    var tokenExchanges = 0
    val apiCalls = mutableListOf<String>()
    var lastLoginForm: Map<String, String> = emptyMap()

    override suspend fun resetCookies() { synchronized(lock) { loggedInSession = false } }

    private fun issueTokens(): ByteArray {
        issued += 1
        val at = "access-$issued"; val rt = "refresh-$issued"
        validAccessTokens[at] = clock.now.plusSeconds(tokenLifetime)
        validRefreshTokens.add(rt)
        return """{"access_token":"$at","refresh_token":"$rt","id_token":"id-$issued","expires_in":$tokenLifetime,"token_type":"Bearer","scope":"openid"}""".toByteArray()
    }

    override suspend fun send(request: HttpRequest): HttpResponse {
        if (request.path == "/connect/token" && refreshDelayMs > 0) delay(refreshDelayMs)
        return synchronized(lock) { handle(request) }
    }

    private fun json(status: Int, s: String) = HttpResponse(status, body = s.toByteArray())

    private fun handle(request: HttpRequest): HttpResponse {
        val host = request.host
        val path = request.path
        val form = request.body?.let { FormEncoding.decode(it.toString(Charsets.UTF_8)) } ?: emptyMap()

        if (host == "idp.e-kreta.hu") {
            when (request.method to path) {
                "GET" to "/Account/Login" -> return HttpResponse(200, body = Fixture.bytes("LoginPage.html"))
                "POST" to "/account/login" -> {
                    loginPosts += 1
                    lastLoginForm = form
                    if (loginReturnsLoginPageRedirect) return HttpResponse(302, mapOf("Location" to "/Account/Login?ReturnUrl=x"))
                    if (form["__RequestVerificationToken"] != "CfDJ8FAKE-anti-forgery_token123") return HttpResponse(400)
                    if (form["UserName"] == username && form["Password"] == password && form["InstituteCode"] == institute) {
                        loggedInSession = true
                        return HttpResponse(302, mapOf("Location" to (form["ReturnUrl"] ?: "/")))
                    }
                    return json(200, "<div class=\"validation-summary-errors\">Hibás felhasználónév vagy jelszó</div>")
                }
                "GET" to "/connect/authorize/callback" -> {
                    val q = FormEncoding.query(request.url)
                    if (!loggedInSession) return HttpResponse(302, mapOf("Location" to "/Account/Login?ReturnUrl=x"))
                    return HttpResponse(302, mapOf("Location" to "${IdpClient.REDIRECT_URI}?code=AUTHCODE&scope=openid&state=${q["state"] ?: ""}"))
                }
                "POST" to "/connect/token" -> {
                    if (form["grant_type"] == "authorization_code") {
                        tokenExchanges += 1
                        if (form["code"] != "AUTHCODE" || form["code_verifier"].isNullOrEmpty() || form["client_id"] != IdpClient.CLIENT_ID) {
                            return json(400, """{"error":"invalid_grant"}""")
                        }
                        return HttpResponse(200, body = issueTokens())
                    }
                    if (form["grant_type"] == "refresh_token") {
                        refreshCalls += 1
                        if (refreshNetworkError) throw IOException("timed out")
                        failRefreshWith?.let { return json(it, """{"error":"invalid_grant"}""") }
                        val rt = form["refresh_token"]
                        if (rt == null || rt !in validRefreshTokens) return json(400, """{"error":"invalid_grant"}""")
                        validRefreshTokens.remove(rt) // rotation: single use
                        return HttpResponse(200, body = issueTokens())
                    }
                    return HttpResponse(400)
                }
                else -> return HttpResponse(404)
            }
        }

        val token = (request.headers["Authorization"] ?: "").removePrefix("Bearer ")
        apiCalls.add(path)
        if (apiReturns401Once) { apiReturns401Once = false; return HttpResponse(401) }
        val exp = validAccessTokens[token]
        if (exp == null || exp <= clock.now) return HttpResponse(401)
        val name = when {
            path.endsWith("/TanuloAdatlap") -> "TanuloAdatlap.json"
            path.endsWith("/OsztalyAtlagok") -> "OsztalyAtlagok.json"
            path.endsWith("/Ertekelesek") -> "Ertekelesek.json"
            path.endsWith("/OrarendElemek") -> "OrarendElemek.json"
            path.endsWith("/BejelentettSzamonkeresek") -> "BejelentettSzamonkeresek.json"
            path.endsWith("/HaziFeladatok") -> "HaziFeladatok.json"
            path.endsWith("/Mulasztasok") -> "Mulasztasok.json"
            path.endsWith("/Feljegyzesek") -> "Feljegyzesek.json"
            path.endsWith("/OsztalyCsoportok") -> "OsztalyCsoportok.json"
            path.endsWith("/TanevRendjeElemek") -> "TanevRendjeElemek.json"
            path.endsWith("/postaladaelemek/sajat") -> "postaladaelemek.json"
            path.endsWith("/postaladaelemek/9001") -> "postaladaelem_9001.json"
            else -> return HttpResponse(404)
        }
        return HttpResponse(200, body = Fixture.bytes(name))
    }
}

class Harness(start: Instant = KretaDate.make(2026, 12, 9, 10, 0)) {
    val clock = TestClock(start)
    val server = FakeKreta(clock)
    val store = InMemoryCredentialStore()
    val idp = IdpClient(server, DebugLog(), { clock.now }, { Pkce("test-verifier-0123456789-abcdefghijklmnop") })
    val auth = AuthManager("acc", store, idp, DebugLog()) { clock.now }
    val api = KretaApi(auth, server, "demo-iskola", DebugLog())
    val creds = Credentials("demo-iskola", "72345678901", "helyes-jelszo")
    fun engine() = SyncEngine(api, auth, SyncStatus(), DebugLog()) { clock.now }
}
