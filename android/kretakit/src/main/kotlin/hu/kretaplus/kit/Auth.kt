@file:UseSerializers(InstantSerializer::class)

package hu.kretaplus.kit

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64

class Pkce(val verifier: String) {
    val challenge: String = b64url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))

    companion object {
        private val rng = SecureRandom()
        fun random(): Pkce = Pkce(b64url(ByteArray(32).also(rng::nextBytes)))
        fun randomToken(length: Int = 16): String {
            val alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
            return (1..length).map { alphabet[rng.nextInt(alphabet.length)] }.joinToString("")
        }
        fun b64url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        fun sha256Hex(s: String): String = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

@Serializable
data class Credentials(val instituteCode: String, val username: String, val password: String)

@Serializable
data class TokenSet(
    val accessToken: String,
    val refreshToken: String,
    val idToken: String?,
    val expiresAt: Instant,
    val obtainedAt: Instant,
) {
    /** Refresh when less than `margin` seconds are left (Firka uses 60 s; we use 120 s). */
    fun needsRefresh(now: Instant, marginSeconds: Long = 120): Boolean = expiresAt.minusSeconds(marginSeconds) < now

    /** User name from the KRÉTA token claims, if present. */
    val kretaUserName: String?
        get() = JwtClaims.string(accessToken, listOf("kreta:user_name", "kreta:username", "preferred_username"))
            ?: JwtClaims.string(idToken, listOf("kreta:user_name", "preferred_username"))

    /** Institute code from the KRÉTA token claims, if present and well-formed. */
    val kretaInstituteCode: String?
        get() {
            val c = JwtClaims.string(accessToken, listOf("kreta:institute_code")) ?: JwtClaims.string(idToken, listOf("kreta:institute_code")) ?: return null
            return c.lowercase().takeIf(InstituteDirectory::isValidCode)
        }
}

sealed class AuthError(message: String) : Exception(message) {
    /** The IdP rejected the username/password. Only this one sends the user to the login screen. */
    data object InvalidCredentials : AuthError("A KRÉTA elutasította a felhasználónevet vagy a jelszót.")
    /** Refresh token rejected (invalid_grant). Recoverable by silent re-login. */
    data class RefreshRejected(val reason: String) : AuthError("A frissítő token lejárt vagy érvénytelen ($reason).")
    data object NoCredentials : AuthError("Nincs elmentett belépési adat.")
    data class Network(val detail: String) : AuthError("Hálózati hiba: $detail")
    data class Server(val code: Int, val detail: String) : AuthError("A KRÉTA szerver hibát adott ($code): $detail")
    data class ProtocolError(val detail: String) : AuthError("Váratlan válasz a KRÉTA-tól: $detail")
    /** The background login could not finish (not a rejected password): the user has to log in on KRÉTA's own page. */
    data class InteractiveLoginRequired(val detail: String) : AuthError("Újra be kell lépni a KRÉTA oldalán ($detail).")

    /** Errors that a silent re-login can fix. */
    val isRecoverableByRelogin: Boolean
        get() = when (this) {
            is RefreshRejected, is ProtocolError -> true
            is Server -> code == 400 || code == 401 || code == 403
            else -> false
        }

    override fun toString(): String = message ?: javaClass.simpleName
}

/** Where secrets live. Production: Android Keystore-encrypted files. Tests: in-memory. */
interface CredentialStore {
    fun loadCredentials(account: String): Credentials?
    fun saveCredentials(c: Credentials, account: String)
    fun loadTokens(account: String): TokenSet?
    fun saveTokens(t: TokenSet, account: String)
    fun deleteTokens(account: String)
    fun deleteAll(account: String)
}

class InMemoryCredentialStore : CredentialStore {
    private val creds = HashMap<String, Credentials>()
    private val tokens = HashMap<String, TokenSet>()
    /** Ordered record of writes, so tests can assert "persisted before used". */
    val tokenWrites = mutableListOf<TokenSet>()

    @Synchronized override fun loadCredentials(account: String) = creds[account]
    @Synchronized override fun saveCredentials(c: Credentials, account: String) { creds[account] = c }
    @Synchronized override fun loadTokens(account: String) = tokens[account]
    @Synchronized override fun saveTokens(t: TokenSet, account: String) { tokens[account] = t; tokenWrites.add(t) }
    @Synchronized override fun deleteTokens(account: String) { tokens.remove(account) }
    @Synchronized override fun deleteAll(account: String) { tokens.remove(account); creds.remove(account) }
}

/** Reads (never verifies) the payload of a JWT, only to label an account after a login on KRÉTA's own page. */
object JwtClaims {
    fun decode(token: String): JsonObject? {
        val parts = token.split(".")
        if (parts.size != 3) return null
        return runCatching {
            val json = String(Base64.getUrlDecoder().decode(parts[1].trimEnd('=')), Charsets.UTF_8)
            KretaJson.parseToJsonElement(json).jsonObject
        }.getOrNull()
    }

    fun string(token: String?, keys: List<String>): String? {
        val c = token?.let(::decode) ?: return null
        for (k in keys) {
            val p = c[k] as? JsonPrimitive ?: continue
            if (p.content.isNotEmpty()) return p.content
        }
        return null
    }
}

/** Talks to idp.e-kreta.hu: headless PKCE login, the hosted-page URL, code exchange and refresh. */
class IdpClient(
    private val transport: HttpTransport,
    private val log: DebugLog = DebugLog.shared,
    private val now: () -> Instant = Instant::now,
    private val pkceFactory: () -> Pkce = Pkce::random,
) {
    companion object {
        const val BASE = "https://idp.e-kreta.hu"
        /** The Android client id: the one maintained open-source clients (Firka, KRETEN) use with this redirect URI. */
        const val CLIENT_ID = "kreta-ellenorzo-student-mobile-android"
        const val REDIRECT_URI = "https://mobil.e-kreta.hu/ellenorzo-student/prod/oauthredirect"
        const val SCOPE = "openid email offline_access kreta-ellenorzo-webapi.public kreta-eugyintezes-webapi.public kreta-fileservice-webapi.public kreta-mobile-global-webapi.public kreta-dkt-webapi.public kreta-ier-webapi.public"
        const val APP_USER_AGENT = "eKretaStudent/264745 CFNetwork/1494.0.7 Darwin/23.4.0"
        const val BROWSER_USER_AGENT = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        /** Query of /connect/authorize/callback (decoded form; percent-encoded when sent). */
        fun authorizeQuery(pkce: Pkce, state: String, nonce: String): List<Pair<String, String>> = listOf(
            "prompt" to "login", "nonce" to nonce, "response_type" to "code", "code_challenge_method" to "S256",
            "scope" to SCOPE, "code_challenge" to pkce.challenge, "redirect_uri" to REDIRECT_URI,
            "client_id" to CLIENT_ID, "state" to state, "suppressed_prompt" to "login",
        )

        fun callbackPath(pkce: Pkce, state: String, nonce: String) = "/connect/authorize/callback?" + FormEncoding.encode(authorizeQuery(pkce, state, nonce))

        /**
         * KRÉTA's own hosted login page (what current clients show in a web view). After login the IdP
         * redirects to `REDIRECT_URI?code=…&state=…`, which the app intercepts and passes to [exchange].
         */
        fun webLoginUrl(pkce: Pkce, state: String, nonce: String, username: String?, instituteCode: String?): String {
            val q = authorizeQuery(pkce, state, nonce).toMutableList()
            username?.trim()?.takeIf { it.isNotEmpty() }?.let { q.add("login_hint" to it) }
            instituteCode?.trim()?.lowercase()?.takeIf(InstituteDirectory::isValidCode)?.let { q.add("institute_code" to it) }
            val ret = "/connect/authorize/callback?" + FormEncoding.encode(q)
            return "$BASE/Account/Login?ReturnUrl=" + FormEncoding.escape(ret)
        }

        /** True for any navigation to our redirect URI (success or error), so the web view can stop there. */
        fun isRedirect(url: String): Boolean {
            val u = runCatching { java.net.URI(url) }.getOrNull() ?: return false
            val e = java.net.URI(REDIRECT_URI)
            return u.host == e.host && u.path == e.path
        }

        /** The authorization code from the redirect, only if it is our redirect URI with the expected state. */
        fun codeFromRedirect(url: String, expectedState: String): String? {
            val u = runCatching { java.net.URI(url) }.getOrNull() ?: return null
            val e = java.net.URI(REDIRECT_URI)
            if (u.scheme != e.scheme || u.host != e.host || u.path != e.path) return null
            val q = FormEncoding.query(url)
            if (q["error"] != null || q["state"] != expectedState) return null
            return q["code"]?.takeIf { it.isNotEmpty() }
        }

        fun extractVerificationToken(html: String): String? {
            // <input name="__RequestVerificationToken" type="hidden" value="...">  (attribute order varies)
            val tag = Regex("<input[^>]*__RequestVerificationToken[^>]*>").find(html)?.value ?: return null
            return Regex("value=\"([^\"]*)\"").find(tag)?.groupValues?.get(1)
        }

        fun extractCode(location: String): String? {
            if (!location.contains("?")) return null
            return FormEncoding.query(location)["code"]?.takeIf { it.isNotEmpty() }
        }

        fun looksLikeRejectedLogin(html: String): Boolean {
            val h = html.folded
            return h.contains("validation-summary-errors") || h.contains("hibas felhasznalonev") || h.contains("hibas jelszo") ||
                h.contains("invalid username or password") || h.contains("helytelen")
        }
    }

    private suspend fun send(req: HttpRequest): HttpResponse {
        val t0 = System.currentTimeMillis()
        return try {
            transport.send(req).also { log.logExchange(req, it, null, System.currentTimeMillis() - t0) }
        } catch (e: Exception) {
            log.logExchange(req, null, e, System.currentTimeMillis() - t0)
            throw AuthError.Network(e.toString())
        }
    }

    /** Full username/password login. Throws [AuthError.InvalidCredentials] only when the IdP clearly rejected the password. */
    suspend fun login(c: Credentials): TokenSet {
        transport.resetCookies()
        val pkce = pkceFactory()
        val state = Pkce.randomToken(16)
        val callback = callbackPath(pkce, state, state)
        val headers = mapOf("User-Agent" to BROWSER_USER_AGENT, "Accept" to "text/html,application/xhtml+xml")

        // 1. Login page → anti-forgery token
        val loginUrl = "$BASE/Account/Login?ReturnUrl=" + FormEncoding.escape(callback)
        val page = send(HttpRequest(url = loginUrl, headers = headers))
        if (page.status != 200) throw AuthError.Server(page.status, "bejelentkező oldal")
        val rvt = extractVerificationToken(page.text) ?: throw AuthError.ProtocolError("nincs __RequestVerificationToken a bejelentkező oldalon")

        // 2. Post the form
        val form = listOf(
            "ReturnUrl" to callback, "IsTemporaryLogin" to "False", "UserName" to c.username, "Password" to c.password,
            "InstituteCode" to c.instituteCode, "loginType" to "InstituteLogin", "__RequestVerificationToken" to rvt,
        )
        val posted = send(HttpRequest.form("$BASE/account/login", form, headers + mapOf("Origin" to BASE, "Referer" to loginUrl), followRedirects = false))
        when (posted.status) {
            200, 302, 303 -> {
                if (posted.status == 200 && looksLikeRejectedLogin(posted.text)) throw AuthError.InvalidCredentials
                // Bounced back to the login page without an error message: the form flow itself failed
                // (cookies, anti-forgery, a changed page) — that is not proof of a wrong password.
                if (posted.header("Location")?.lowercase()?.contains("account/login") == true) {
                    throw AuthError.ProtocolError("a KRÉTA visszadobott a bejelentkező oldalra")
                }
            }
            400, 401, 403 -> throw AuthError.ProtocolError("a bejelentkező űrlapot elutasította (${posted.status})")
            429 -> throw AuthError.Server(429, "túl sok próbálkozás")
            else -> throw AuthError.Server(posted.status, "bejelentkezés")
        }

        // 3. Authorize callback → code
        val cb = send(HttpRequest(url = BASE + callback, headers = headers, followRedirects = false))
        val location = cb.header("Location") ?: cb.url?.takeIf { it.contains("code=") }
            ?: throw AuthError.ProtocolError("nincs átirányítás a kódhoz (${cb.status})")
        if (location.lowercase().contains("account/login")) throw AuthError.ProtocolError("nem jött létre KRÉTA munkamenet")
        val code = extractCode(location) ?: throw AuthError.ProtocolError("nincs code az átirányításban")

        // 4. Exchange
        return exchange(code, pkce.verifier)
    }

    /** Authorization-code exchange (shared by the headless login and the in-app KRÉTA page). */
    suspend fun exchange(code: String, verifier: String): TokenSet {
        val body = listOf("code" to code, "code_verifier" to verifier, "redirect_uri" to REDIRECT_URI, "client_id" to CLIENT_ID,
            "grant_type" to "authorization_code")
        val tok = send(HttpRequest.form("$BASE/connect/token", body, mapOf("User-Agent" to APP_USER_AGENT, "Accept" to "*/*")))
        return parseTokenResponse(tok, previousRefresh = null)
    }

    /** Refresh-token grant. Throws [AuthError.RefreshRejected] on invalid_grant / 400 / 401. */
    suspend fun refresh(tokens: TokenSet, instituteCode: String): TokenSet {
        val body = listOf("institute_code" to instituteCode, "refresh_token" to tokens.refreshToken, "grant_type" to "refresh_token",
            "client_id" to CLIENT_ID)
        val r = send(HttpRequest.form("$BASE/connect/token", body, mapOf("User-Agent" to APP_USER_AGENT, "Accept" to "*/*")))
        if (r.status == 400 || r.status == 401) {
            val dto = runCatching { KretaJson.decodeFromString(TokenResponseDTO.serializer(), r.text) }.getOrNull()
            throw AuthError.RefreshRejected(dto?.error ?: "HTTP ${r.status}")
        }
        return parseTokenResponse(r, previousRefresh = tokens.refreshToken)
    }

    private fun parseTokenResponse(r: HttpResponse, previousRefresh: String?): TokenSet {
        val dto = runCatching { KretaJson.decodeFromString(TokenResponseDTO.serializer(), r.text) }.getOrNull()
        if (r.status != 200) {
            if (dto?.error == "invalid_grant") throw AuthError.RefreshRejected("invalid_grant")
            throw AuthError.Server(r.status, dto?.error ?: "token")
        }
        val access = dto?.access_token?.takeIf { it.isNotEmpty() } ?: throw AuthError.ProtocolError("üres token válasz")
        val refresh = dto.refresh_token ?: previousRefresh ?: throw AuthError.ProtocolError("nincs refresh_token")
        val t = now()
        return TokenSet(access, refresh, dto.id_token, t.plusSeconds((dto.expires_in ?: 1800).toLong()), t)
    }
}

/**
 * Owns the token lifecycle for one account. Guarantees:
 * 1. Every token set we receive is written to the store *before* it is used.
 * 2. Only one refresh/login runs at a time (single flight) — a rotated refresh token is never used twice.
 * 3. A rejected refresh triggers a silent re-login with the stored credentials.
 * 4. [AuthError.InvalidCredentials] / [AuthError.InteractiveLoginRequired] are the only errors that show the login screen.
 */
class AuthManager(
    val accountId: String,
    private val store: CredentialStore,
    private val idp: IdpClient,
    private val log: DebugLog = DebugLog.shared,
    private val now: () -> Instant = Instant::now,
) {
    private val mutex = Mutex()
    @Volatile private var cached: TokenSet? = null
    @Volatile private var generation = 0
    var lastRecovery: String? = null
        private set

    val instituteCode: String? get() = store.loadCredentials(accountId)?.instituteCode

    /** First login from the login screen. Saves credentials only if the IdP accepted them. */
    suspend fun signIn(c: Credentials) {
        val tokens = idp.login(c)
        store.saveCredentials(c, accountId)
        persist(tokens)
        log.add(DebugEntry.Kind.Auth, "Bejelentkezés sikeres", "intézmény: ${c.instituteCode}")
    }

    /** Login finished on KRÉTA's own page: no password is kept (empty password = no silent re-login possible). */
    suspend fun signIn(tokens: TokenSet, instituteCode: String, username: String) {
        store.saveCredentials(Credentials(instituteCode, username, ""), accountId)
        persist(tokens)
        log.add(DebugEntry.Kind.Auth, "Bejelentkezés sikeres (KRÉTA oldal)", "intézmény: $instituteCode")
    }

    fun signOut() {
        runCatching { store.deleteAll(accountId) }
        cached = null
    }

    /** A valid access token, refreshing or re-logging in as needed. */
    suspend fun accessToken(forceRefresh: Boolean = false): String {
        if (!forceRefresh) currentTokens()?.let { if (!it.needsRefresh(now())) return it.accessToken }
        val seen = generation
        return mutex.withLock {
            // Another caller refreshed while we waited: share its result (single flight).
            val t = currentTokens()
            if (t != null && generation != seen && !t.needsRefresh(now())) return@withLock t.accessToken
            if (t != null && !forceRefresh && !t.needsRefresh(now())) return@withLock t.accessToken
            performRenew().accessToken
        }
    }

    private fun currentTokens(): TokenSet? {
        cached?.let { return it }
        cached = runCatching { store.loadTokens(accountId) }.getOrNull()
        return cached
    }

    private fun persist(t: TokenSet) {
        // Write first, then cache. If the write fails we must not use a token we could lose.
        store.saveTokens(t, accountId)
        cached = t
        generation++
    }

    private suspend fun performRenew(): TokenSet {
        val creds = store.loadCredentials(accountId) ?: throw AuthError.NoCredentials
        val t = currentTokens()
        if (t != null) {
            try {
                val fresh = idp.refresh(t, creds.instituteCode)
                persist(fresh)
                log.add(DebugEntry.Kind.Auth, "Token frissítve", "lejár: ${KretaDate.iso(fresh.expiresAt)}")
                return fresh
            } catch (e: AuthError) {
                if (!e.isRecoverableByRelogin) {
                    // Network/server trouble: a re-login would fail the same way. Keep the old tokens.
                    log.add(DebugEntry.Kind.Warning, "Token frissítés sikertelen", e.toString())
                    throw e
                }
                log.add(DebugEntry.Kind.Warning, "Token frissítés sikertelen — csendes újrabejelentkezés", e.toString())
                lastRecovery = "refresh → relogin ($e)"
            }
        } else {
            log.add(DebugEntry.Kind.Auth, "Nincs token — bejelentkezés a mentett adatokkal")
        }

        if (creds.password.isEmpty()) {
            log.add(DebugEntry.Kind.Warning, "Nincs mentett jelszó a csendes újrabejelentkezéshez", "Belépés a KRÉTA oldalán kell.")
            throw AuthError.InteractiveLoginRequired("lejárt a munkamenet")
        }
        try {
            val fresh = idp.login(creds)
            persist(fresh)
            log.add(DebugEntry.Kind.Auth, "Csendes újrabejelentkezés sikeres")
            return fresh
        } catch (e: AuthError.InvalidCredentials) {
            runCatching { store.deleteTokens(accountId) }
            cached = null
            log.add(DebugEntry.Kind.Warning, "A jelszót elutasította a KRÉTA", "Új bejelentkezés kell.")
            throw e
        } catch (e: AuthError) {
            if (!e.isRecoverableByRelogin) throw e
            // The background login flow itself broke (KRÉTA changed something): ask for the hosted page.
            log.add(DebugEntry.Kind.Warning, "Csendes újrabejelentkezés nem sikerült", e.toString())
            throw AuthError.InteractiveLoginRequired(e.toString())
        }
    }
}
