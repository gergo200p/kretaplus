package hu.kretaplus.kit

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class AuthTests {
    private inline fun <reified E : Throwable> expectThrows(block: () -> Unit): E {
        try { block() } catch (e: Throwable) { if (e is E) return e; fail("expected ${E::class.simpleName}, got $e") }
        fail("should throw")
    }

    @Test fun headlessLoginStoresCredentialsAndTokens(): Unit = runBlocking {
        val h = Harness()
        h.auth.signIn(h.creds)
        assertEquals(1, h.server.loginPosts)
        assertEquals(1, h.server.tokenExchanges)
        assertEquals("InstituteLogin", h.server.lastLoginForm["loginType"])
        assertEquals("False", h.server.lastLoginForm["IsTemporaryLogin"])
        assertEquals(h.creds, h.store.loadCredentials("acc"))
        assertEquals("access-1", h.store.loadTokens("acc")?.accessToken)
        assertEquals("access-1", h.auth.accessToken())
        assertEquals(0, h.server.refreshCalls, "a fresh token must not be refreshed")
    }

    @Test fun wrongPasswordOnFirstLoginIsRejectedAndNothingSaved(): Unit = runBlocking {
        val h = Harness()
        val e = expectThrows<AuthError> { runBlocking { h.auth.signIn(h.creds.copy(password = "rossz")) } }
        assertEquals(AuthError.InvalidCredentials, e)
        assertNull(h.store.loadCredentials("acc"))
        assertNull(h.store.loadTokens("acc"))
    }

    // Expired token path

    @Test fun expiredAccessTokenIsRefreshedAndRotatedTokenPersisted(): Unit = runBlocking {
        val h = Harness()
        h.auth.signIn(h.creds)
        h.clock.advance(1800 + 5)
        val token = h.auth.accessToken()
        assertEquals("access-2", token)
        assertEquals(1, h.server.refreshCalls)
        assertEquals(1, h.server.loginPosts, "refresh must not trigger a re-login")
        assertEquals("refresh-2", h.store.loadTokens("acc")?.refreshToken)
        assertFalse("refresh-1" in h.server.validRefreshTokens)
        assertEquals(token, h.store.tokenWrites.last().accessToken)
    }

    @Test fun tokenAboutToExpireIsRefreshedProactively(): Unit = runBlocking {
        val h = Harness()
        h.auth.signIn(h.creds)
        h.clock.advance(1800 - 60)
        h.auth.accessToken()
        assertEquals(1, h.server.refreshCalls)
    }

    @Test fun repeatedRotationNeverReusesARefreshToken(): Unit = runBlocking {
        val h = Harness()
        h.auth.signIn(h.creds)
        for (i in 2..6) {
            h.clock.advance(1900)
            assertEquals("access-$i", h.auth.accessToken())
        }
        assertEquals(5, h.server.refreshCalls)
        assertEquals(1, h.server.loginPosts, "rotation chain must survive without re-login")
    }

    @Test fun concurrentCallersShareOneRefresh(): Unit = runBlocking {
        val h = Harness()
        h.auth.signIn(h.creds)
        h.clock.advance(4000)
        h.server.refreshDelayMs = 50
        val tokens = (0 until 8).map { async(Dispatchers.Default) { h.auth.accessToken() } }.awaitAll()
        assertEquals(setOf("access-2"), tokens.toSet())
        assertEquals(1, h.server.refreshCalls, "single-flight: a rotating refresh token must be used once")
    }

    // Failed refresh path

    @Test fun failedRefreshSilentlyRelogsInWithStoredCredentials(): Unit = runBlocking {
        val h = Harness()
        h.auth.signIn(h.creds)
        h.clock.advance(4000)
        h.server.validRefreshTokens.clear()
        val token = h.auth.accessToken()
        assertEquals(1, h.server.refreshCalls)
        assertEquals(2, h.server.loginPosts, "silent re-login with stored credentials")
        assertEquals("access-2", token)
        assertEquals("access-2", h.store.loadTokens("acc")?.accessToken)
        assertNotNull(h.auth.lastRecovery)
    }

    @Test fun refreshRejectedWith401AlsoRelogs(): Unit = runBlocking {
        val h = Harness()
        h.auth.signIn(h.creds)
        h.clock.advance(4000)
        h.server.failRefreshWith = 401
        assertEquals("access-2", h.auth.accessToken())
        assertEquals(2, h.server.loginPosts)
    }

    @Test fun failedRefreshAndChangedPasswordRequiresLogin(): Unit = runBlocking {
        val h = Harness()
        h.auth.signIn(h.creds)
        h.clock.advance(4000)
        h.server.validRefreshTokens.clear()
        h.server.password = "uj-jelszo"
        val e = expectThrows<AuthError> { runBlocking { h.auth.accessToken() } }
        assertEquals(AuthError.InvalidCredentials, e, "only a rejected password may surface the login screen")
        assertNull(h.store.loadTokens("acc"))
        assertNotNull(h.store.loadCredentials("acc"), "credentials are kept so the login form can be prefilled")
    }

    @Test fun networkErrorDuringRefreshKeepsTokensAndDoesNotRelogin(): Unit = runBlocking {
        val h = Harness()
        h.auth.signIn(h.creds)
        h.clock.advance(4000)
        h.server.refreshNetworkError = true
        val e = expectThrows<AuthError> { runBlocking { h.auth.accessToken() } }
        assertIs<AuthError.Network>(e)
        assertEquals(1, h.server.loginPosts)
        assertEquals("refresh-1", h.store.loadTokens("acc")?.refreshToken, "refresh token must survive offline periods")
        h.server.refreshNetworkError = false
        assertEquals("access-2", h.auth.accessToken())
    }

    @Test fun missingTokensWithStoredCredentialsLogsInSilently(): Unit = runBlocking {
        val h = Harness()
        h.store.saveCredentials(h.creds, "acc")
        assertEquals("access-1", h.auth.accessToken())
        assertEquals(1, h.server.loginPosts)
    }

    @Test fun noCredentialsAtAll(): Unit = runBlocking {
        val h = Harness()
        assertEquals(AuthError.NoCredentials, expectThrows<AuthError> { runBlocking { h.auth.accessToken() } })
    }

    // API-level recovery

    @Test fun api401ForcesRefreshAndRetries(): Unit = runBlocking {
        val h = Harness()
        h.auth.signIn(h.creds)
        h.server.apiReturns401Once = true
        assertTrue(h.api.grades().isNotEmpty())
        assertEquals(1, h.server.refreshCalls)
        assertEquals(2, h.server.apiCalls.count { it.endsWith("Ertekelesek") })
    }

    @Test fun apiCallWithExpiredTokenAndDeadRefreshStillSucceeds(): Unit = runBlocking {
        val h = Harness()
        h.auth.signIn(h.creds)
        h.clock.advance(86400L * 30)
        h.server.validRefreshTokens.clear()
        val lessons = h.api.timetable(KretaDate.make(2026, 12, 7), KretaDate.make(2026, 12, 11))
        assertTrue(lessons.isNotEmpty())
        assertEquals(2, h.server.loginPosts)
    }

    // Helpers

    @Test fun verificationTokenAndCodeExtraction() {
        val html = Fixture.text("LoginPage.html")
        assertEquals("CfDJ8FAKE-anti-forgery_token123", IdpClient.extractVerificationToken(html))
        assertEquals("ABC+1", IdpClient.extractCode("https://mobil.e-kreta.hu/ellenorzo-student/prod/oauthredirect?code=ABC%2B1&scope=openid&state=x"))
        assertNull(IdpClient.extractCode("https://mobil.e-kreta.hu/x?error=access_denied"))
        assertTrue(IdpClient.looksLikeRejectedLogin("<div class=\"validation-summary-errors\">Hibás jelszó</div>"))
    }

    @Test fun authorizeQueryContainsPkceAndClient() {
        val p = Pkce("DSpuqj_HhDX4wzQIbtn8lr8NLE5wEi1iVLMtMK0jY6c")
        val path = IdpClient.callbackPath(p, "s", "n")
        assertTrue(path.startsWith("/connect/authorize/callback?"))
        val q = FormEncoding.decode(path.substringAfter("?"))
        assertEquals("kreta-ellenorzo-student-mobile-android", q["client_id"])
        assertEquals("HByZRRnPGb-Ko_wTI7ibIba1HQ6lor0ws4bcgReuYSQ", q["code_challenge"])
        assertEquals("S256", q["code_challenge_method"])
        assertEquals(IdpClient.REDIRECT_URI, q["redirect_uri"])
        assertTrue(q["scope"]!!.contains("offline_access"))
    }

    // Login on KRÉTA's own page (WebView)

    @Test fun webLoginUrlWrapsAuthorizeRequestInHostedLoginPage() {
        val p = Pkce("DSpuqj_HhDX4wzQIbtn8lr8NLE5wEi1iVLMtMK0jY6c")
        val url = IdpClient.webLoginUrl(p, "st", "no", " 7234 ", "Pelda-Iskola")
        val req = HttpRequest(url = url)
        assertEquals("idp.e-kreta.hu", req.host)
        assertEquals("/Account/Login", req.path)
        val ret = FormEncoding.query(url)["ReturnUrl"]!!
        assertTrue(ret.startsWith("/connect/authorize/callback?"))
        val q = FormEncoding.decode(ret.substringAfter("?"))
        assertEquals(IdpClient.CLIENT_ID, q["client_id"])
        assertEquals("st", q["state"])
        assertEquals(p.challenge, q["code_challenge"])
        assertEquals("7234", q["login_hint"])
        assertEquals("pelda-iskola", q["institute_code"])
        val bare = IdpClient.webLoginUrl(p, "st", "no", null, "not a code!")
        val bq = FormEncoding.decode(FormEncoding.query(bare)["ReturnUrl"]!!.substringAfter("?"))
        assertNull(bq["login_hint"])
        assertNull(bq["institute_code"])
    }

    @Test fun webLoginRedirectIsAcceptedOnlyWithMatchingState() {
        val ok = "${IdpClient.REDIRECT_URI}?code=ABC%2B1&scope=openid&state=st"
        assertTrue(IdpClient.isRedirect(ok))
        assertEquals("ABC+1", IdpClient.codeFromRedirect(ok, "st"))
        assertNull(IdpClient.codeFromRedirect(ok, "other"), "a foreign state must be ignored")
        val err = "${IdpClient.REDIRECT_URI}?error=access_denied&state=st"
        assertTrue(IdpClient.isRedirect(err))
        assertNull(IdpClient.codeFromRedirect(err, "st"))
        val evil = "https://evil.example/ellenorzo-student/prod/oauthredirect?code=X&state=st"
        assertFalse(IdpClient.isRedirect(evil))
        assertNull(IdpClient.codeFromRedirect(evil, "st"))
    }

    @Test fun webLoginCodeExchangeStoresTokensWithoutPassword(): Unit = runBlocking {
        val h = Harness()
        val tokens = h.idp.exchange("AUTHCODE", "test-verifier-0123456789-abcdefghijklmnop")
        h.auth.signIn(tokens, "demo-iskola", "72345678901")
        assertEquals(0, h.server.loginPosts, "no password form is posted")
        assertEquals("", h.store.loadCredentials("acc")?.password)
        assertEquals("access-1", h.auth.accessToken())
        h.clock.advance(4000)
        assertEquals("access-2", h.auth.accessToken())
    }

    @Test fun webLoginWithDeadRefreshAsksForInteractiveLogin(): Unit = runBlocking {
        val h = Harness()
        val tokens = h.idp.exchange("AUTHCODE", "v")
        h.auth.signIn(tokens, "demo-iskola", "72345678901")
        h.clock.advance(4000)
        h.server.validRefreshTokens.clear()
        val e = expectThrows<AuthError> { runBlocking { h.auth.accessToken() } }
        assertIs<AuthError.InteractiveLoginRequired>(e)
        assertEquals(0, h.server.loginPosts, "an empty password is never posted")
    }

    @Test fun brokenBackgroundLoginIsNotReportedAsWrongPassword(): Unit = runBlocking {
        val h = Harness()
        h.server.loginReturnsLoginPageRedirect = true
        val e = expectThrows<AuthError> { runBlocking { h.auth.signIn(h.creds) } }
        assertNotEquals<AuthError>(AuthError.InvalidCredentials, e, "only KRÉTA's own rejection may say wrong password")
        assertIs<AuthError.ProtocolError>(e)
        assertNull(h.store.loadCredentials("acc"))
    }

    @Test fun jwtClaimsLabelTheAccount() {
        fun b64(s: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(s.toByteArray())
        val jwt = b64("""{"alg":"none"}""") + "." + b64("""{"kreta:user_name":"72345678901","kreta:institute_code":"Pelda-Iskola"}""") + ".sig"
        val t = TokenSet(jwt, "r", null, Instant.now(), Instant.now())
        assertEquals("72345678901", t.kretaUserName)
        assertEquals("pelda-iskola", t.kretaInstituteCode)
        val opaque = TokenSet("access-1", "r", null, Instant.now(), Instant.now())
        assertNull(opaque.kretaUserName)
        assertNull(opaque.kretaInstituteCode)
    }
}
