package hu.kretaplus.kit

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

data class HttpRequest(
    val method: String = "GET",
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
    val followRedirects: Boolean = true,
) {
    val host: String get() = runCatching { URI(url).host }.getOrNull() ?: ""
    val path: String get() = runCatching { URI(url).rawPath }.getOrNull() ?: ""

    companion object {
        fun form(url: String, fields: List<Pair<String, String>>, headers: Map<String, String> = emptyMap(), followRedirects: Boolean = true) =
            HttpRequest(
                method = "POST", url = url,
                headers = headers + ("Content-Type" to "application/x-www-form-urlencoded; charset=UTF-8"),
                body = FormEncoding.encode(fields).toByteArray(), followRedirects = followRedirects,
            )
    }
}

class HttpResponse(val status: Int, val headers: Map<String, String> = emptyMap(), val body: ByteArray = ByteArray(0), val url: String? = null) {
    fun header(name: String): String? = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
    val text: String get() = body.toString(Charsets.UTF_8)
}

/** Abstracts the network so every auth path can be unit-tested with a fake server. */
interface HttpTransport {
    suspend fun send(request: HttpRequest): HttpResponse
    /** Drop cookies (IdP login uses a cookie jar). */
    suspend fun resetCookies() {}
}

object FormEncoding {
    private const val UNRESERVED = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

    fun escape(s: String): String {
        val out = StringBuilder()
        for (b in s.toByteArray(Charsets.UTF_8)) {
            val c = (b.toInt() and 0xff).toChar()
            if (b >= 0 && UNRESERVED.indexOf(c) >= 0) out.append(c) else out.append('%').append("%02X".format(b.toInt() and 0xff))
        }
        return out.toString()
    }

    fun encode(fields: List<Pair<String, String>>): String = fields.joinToString("&") { "${escape(it.first)}=${escape(it.second)}" }

    fun decode(s: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (pair in s.split("&")) {
            if (pair.isEmpty()) continue
            val kv = pair.split("=", limit = 2)
            fun d(x: String) = runCatching { URLDecoder.decode(x, "UTF-8") }.getOrDefault(x)
            out[d(kv[0])] = if (kv.size > 1) d(kv[1]) else ""
        }
        return out
    }

    /** Query part of a URL (after '?', before '#'), decoded. */
    fun query(url: String): Map<String, String> {
        val q = url.substringAfter('?', "").substringBefore('#')
        return if (q.isEmpty()) emptyMap() else decode(q)
    }
}

/** Production transport on OkHttp with an isolated in-memory cookie jar and optional redirect blocking. */
class OkHttpTransport : HttpTransport {
    private val jar = MemoryCookieJar()
    private val client = OkHttpClient.Builder()
        .cookieJar(jar)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
    private val noRedirect = client.newBuilder().followRedirects(false).followSslRedirects(false).build()

    override suspend fun resetCookies() = jar.clear()

    override suspend fun send(request: HttpRequest): HttpResponse = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(request.url)
        request.headers.forEach { (k, v) -> if (!k.equals("Content-Type", true)) b.header(k, v) }
        val ct = request.headers.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value
        val body = request.body?.toRequestBody(ct?.toMediaType())
        b.method(request.method, if (request.method == "GET") null else (body ?: ByteArray(0).toRequestBody(null)))
        (if (request.followRedirects) client else noRedirect).newCall(b.build()).execute().use { r ->
            val h = LinkedHashMap<String, String>()
            for (name in r.headers.names()) h[name] = r.headers[name] ?: ""
            HttpResponse(r.code, h, r.body?.bytes() ?: ByteArray(0), r.request.url.toString())
        }
    }
}

class MemoryCookieJar : CookieJar {
    private val cookies = mutableListOf<Cookie>()

    @Synchronized fun clear() = cookies.clear()

    @Synchronized override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        for (c in cookies) {
            this.cookies.removeAll { it.name == c.name && it.domain == c.domain && it.path == c.path }
            if (c.expiresAt > System.currentTimeMillis()) this.cookies.add(c)
        }
    }

    @Synchronized override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        cookies.removeAll { it.expiresAt <= now }
        return cookies.filter { it.matches(url) }
    }
}
