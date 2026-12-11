@file:UseSerializers(InstantSerializer::class)

package hu.kretaplus.kit

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.time.Instant
import java.util.UUID

@Serializable
data class DebugEntry(
    val id: String = UUID.randomUUID().toString(),
    val date: Instant = Instant.now(),
    val kind: Kind,
    val title: String,
    val detail: String = "",
) {
    @Serializable enum class Kind { Request, Sync, Auth, Warning, Info }
}

/**
 * Request/response log shown on the Debug screen. Passwords, tokens, PKCE secrets and auth codes
 * are redacted **before** anything is stored.
 */
class DebugLog(private var file: File? = null) {
    private val limit = 400
    private val _entries = MutableStateFlow<List<DebugEntry>>(emptyList())
    val entries: StateFlow<List<DebugEntry>> = _entries

    @Synchronized fun configure(file: File) {
        this.file = file
        val saved = runCatching { KretaJson.decodeFromString(ListSerializer(DebugEntry.serializer()), file.readText()) }.getOrNull()
        if (saved != null) _entries.value = saved + _entries.value
    }

    @Synchronized fun add(entry: DebugEntry) {
        _entries.value = (_entries.value + entry).takeLast(limit)
        persist()
    }

    fun add(kind: DebugEntry.Kind, title: String, detail: String = "") =
        add(DebugEntry(kind = kind, title = Redactor.redact(title), detail = Redactor.redact(detail)))

    fun logExchange(req: HttpRequest, resp: HttpResponse?, error: Throwable?, durationMs: Long) {
        val d = StringBuilder("→ ${req.method} ${req.url}\n")
        for ((k, v) in req.headers.toSortedMap()) d.append("  $k: $v\n")
        req.body?.takeIf { it.isNotEmpty() }?.let { d.append("  body: ${it.take(4000).toByteArray().toString(Charsets.UTF_8)}\n") }
        if (resp != null) {
            d.append("← ${resp.status} ($durationMs ms)\n")
            for (k in listOf("Location", "Content-Type", "Date")) resp.header(k)?.let { d.append("  $k: $it\n") }
            val text = resp.body.take(6000).toByteArray().toString(Charsets.UTF_8)
            d.append("  $text${if (resp.body.size > 6000) "\n  … (${resp.body.size} bytes)" else ""}\n")
        }
        if (error != null) d.append("✕ $error\n")
        val title = "${req.method} ${req.host}${req.path} → ${resp?.status?.toString() ?: "hiba"}"
        add(DebugEntry(kind = DebugEntry.Kind.Request, title = Redactor.redact(title), detail = Redactor.redact(d.toString())))
    }

    @Synchronized fun clear() { _entries.value = emptyList(); persist() }

    fun exportText(): String = _entries.value.joinToString("\n\n") { "[${KretaDate.iso(it.date)}] ${it.kind.name.uppercase()} ${it.title}\n${it.detail}" }

    private fun persist() {
        val f = file ?: return
        runCatching {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(KretaJson.encodeToString(ListSerializer(DebugEntry.serializer()), _entries.value.takeLast(200)))
            tmp.renameTo(f)
        }
    }

    companion object { val shared = DebugLog() }
}

object Redactor {
    /** Keys whose values never appear in logs. */
    private val secretKeys = listOf("Password", "password", "refresh_token", "access_token", "id_token", "code_verifier", "code",
        "__RequestVerificationToken", "token", "client_secret")

    fun redact(s: String): String {
        var out = s
        for (k in secretKeys) {
            val e = Regex.escape(k)
            // form / query fields: key=value
            out = Regex("(?<![A-Za-z_])$e=[^&\\s\"]*").replace(out, "$k=[REDACTED]")
            // JSON: "key":"value"
            out = Regex("\"$e\"\\s*:\\s*\"[^\"]*\"").replace(out, "\"$k\":\"[REDACTED]\"")
        }
        // Authorization headers
        out = Regex("(?i)(authorization:\\s*bearer\\s+)[A-Za-z0-9._\\-]+").replace(out, "$1[REDACTED]")
        // Bare JWTs anywhere
        out = Regex("eyJ[A-Za-z0-9_\\-]+\\.[A-Za-z0-9_\\-]+\\.[A-Za-z0-9_\\-]+").replace(out, "[JWT REDACTED]")
        // Hidden password inputs echoed back in HTML
        out = Regex("(name=\"Password\"[^>]*value=\")[^\"]*").replace(out, "$1[REDACTED]")
        return out
    }
}
