package hu.kretaplus.kit

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.text.Collator
import java.time.Instant
import java.util.Locale

sealed class ApiError(message: String) : Exception(message) {
    data class Http(val code: Int, val path: String) : ApiError("HTTP $code — $path")
    data class Decoding(val path: String, val detail: String) : ApiError("Nem értelmezhető válasz ($path): $detail")
    data class EmptyBody(val path: String) : ApiError("Üres válasz ($path) — lehet, hogy lejárt a munkamenet")
    override fun toString(): String = message ?: javaClass.simpleName
}

/**
 * Authenticated KRÉTA API. Every call: get token → request → on 401/empty body force a refresh
 * (which may silently re-login) → retry once.
 */
class KretaApi(
    private val auth: AuthManager,
    private val transport: HttpTransport,
    val instituteCode: String,
    private val log: DebugLog = DebugLog.shared,
) {
    companion object {
        const val API_KEY = "21ff6c25-d1da-4a68-a811-c881a6057463"
        const val GLOBAL_API_KEY = "7856d350-1fda-45f5-822d-e1a2f3f1acf0"
        /** Public school directory used by current clients (no API key). The older mobile-API list is a fallback. */
        const val INSTITUTE_LIST_URL = "https://kretaglobalapi.e-kreta.hu/intezmenyek/kreta/publikus"
        const val LEGACY_INSTITUTE_LIST_URL = "https://kretaglobalmobileapi2.ekreta.hu/api/v3/Institute"
        const val MESSAGES_BASE = "https://eugyintezes.e-kreta.hu/api/v1/"
    }

    private val studentBase get() = "https://$instituteCode.e-kreta.hu/ellenorzo/v3/sajat/"

    private fun url(base: String, path: String, query: List<Pair<String, String>> = emptyList()) =
        base + path + if (query.isEmpty()) "" else "?" + FormEncoding.encode(query)

    private suspend fun exchange(url: String, token: String): HttpResponse {
        val req = HttpRequest(url = url, headers = mapOf("Authorization" to "Bearer $token", "apiKey" to API_KEY,
            "User-Agent" to IdpClient.APP_USER_AGENT, "Accept" to "*/*"))
        val t0 = System.currentTimeMillis()
        return try {
            transport.send(req).also { log.logExchange(req, it, null, System.currentTimeMillis() - t0) }
        } catch (e: Exception) {
            log.logExchange(req, null, e, System.currentTimeMillis() - t0)
            throw AuthError.Network(e.toString())
        }
    }

    suspend fun <T> get(strategy: DeserializationStrategy<T>, url: String): T {
        var token = auth.accessToken()
        var r = exchange(url, token)
        val path = HttpRequest(url = url).path
        if (r.status == 401 || (r.status == 200 && r.body.isEmpty())) {
            log.add(DebugEntry.Kind.Warning, "${r.status} a $path hívásra — token kényszerített frissítése és újrapróbálás")
            token = auth.accessToken(forceRefresh = true)
            r = exchange(url, token)
        }
        if (r.status != 200) throw ApiError.Http(r.status, path)
        if (r.body.isEmpty()) throw ApiError.EmptyBody(path)
        return try {
            KretaJson.decodeFromString(strategy, r.text)
        } catch (e: Exception) {
            throw ApiError.Decoding(path, e.toString().take(300))
        }
    }

    private suspend fun <D, M> list(dto: kotlinx.serialization.KSerializer<D>, url: String, map: (D) -> M?): List<M> =
        get(ListSerializer(dto), url).mapNotNull(map)

    // MARK: Endpoints

    suspend fun student(): TanuloAdatlapDTO = get(TanuloAdatlapDTO.serializer(), url(studentBase, "TanuloAdatlap"))

    suspend fun grades(): List<Grade> = list(ErtekelesDTO.serializer(), url(studentBase, "Ertekelesek")) { it.toModel() }

    /** Timetable in ≤14-day chunks (the API refuses ranges ≥ 30 days), max 4 chunks concurrently. */
    suspend fun timetable(from: Instant, to: Instant): List<Lesson> {
        val ranges = mutableListOf<Pair<Instant, Instant>>()
        var s = KretaDate.startOfDay(from)
        while (s <= to) {
            val e = minOf(KretaDate.addDays(13, s), to)
            ranges.add(s to e); s = KretaDate.addDays(1, e)
        }
        val out = mutableListOf<Lesson>()
        for (batch in ranges.chunked(4)) {
            out += coroutineScope {
                batch.map { (a, b) ->
                    async {
                        list(OrarendElemDTO.serializer(), url(studentBase, "OrarendElemek",
                            listOf("datumTol" to KretaDate.queryString(a), "datumIg" to KretaDate.queryString(b)))) { it.toModel() }
                    }
                }.awaitAll().flatten()
            }
        }
        return out.sortedBy { it.start }
    }

    suspend fun tests(from: Instant): List<AnnouncedTest> =
        list(SzamonkeresDTO.serializer(), url(studentBase, "BejelentettSzamonkeresek", listOf("datumTol" to KretaDate.queryString(from)))) { it.toModel() }

    suspend fun homework(from: Instant): List<Homework> =
        list(HaziFeladatDTO.serializer(), url(studentBase, "HaziFeladatok", listOf("datumTol" to KretaDate.queryString(from)))) { it.toModel() }

    suspend fun absences(): List<Absence> = list(MulasztasDTO.serializer(), url(studentBase, "Mulasztasok")) { it.toModel() }

    suspend fun notes(): List<Note> = list(FeljegyzesDTO.serializer(), url(studentBase, "Feljegyzesek")) { it.toModel() }

    suspend fun classGroups(): List<OsztalyCsoportDTO> = get(ListSerializer(OsztalyCsoportDTO.serializer()), url(studentBase, "OsztalyCsoportok"))

    suspend fun classAverages(educationTaskUid: String): List<ClassAverage> =
        list(OsztalyAtlagDTO.serializer(), url(studentBase, "Ertekelesek/Atlagok/OsztalyAtlagok", listOf("oktatasiNevelesiFeladatUid" to educationTaskUid))) { it.toModel() }

    suspend fun schoolCalendar(): List<SchoolCalendarDay> =
        list(TanevRendjeDTO.serializer(), url(studentBase, "Intezmenyek/TanevRendjeElemek")) { it.toModel() }

    suspend fun messages(): List<Message> =
        list(PostaladaElemDTO.serializer(), url(MESSAGES_BASE, "kommunikacio/postaladaelemek/sajat")) { it.toModel() }

    suspend fun message(id: String): Message? =
        get(PostaladaElemDTO.serializer(), url(MESSAGES_BASE, "kommunikacio/postaladaelemek/$id")).toModel()
}

/** Unauthenticated school search. */
class InstituteDirectory(private val transport: HttpTransport, private val log: DebugLog = DebugLog.shared) {
    suspend fun fetchAll(): List<Institute> {
        var lastError: Exception = ApiError.Http(0, "Institute")
        val sources = listOf(
            KretaApi.INSTITUTE_LIST_URL to mapOf("Accept" to "application/json"),
            KretaApi.LEGACY_INSTITUTE_LIST_URL to mapOf("apiKey" to KretaApi.GLOBAL_API_KEY, "User-Agent" to IdpClient.APP_USER_AGENT),
        )
        for ((url, headers) in sources) {
            val req = HttpRequest(url = url, headers = headers)
            val t0 = System.currentTimeMillis()
            try {
                val r = transport.send(req)
                log.logExchange(req, HttpResponse(r.status, r.headers, r.body.take(1500).toByteArray(), r.url), null, System.currentTimeMillis() - t0)
                if (r.status != 200) { lastError = ApiError.Http(r.status, "Institute"); continue }
                val list = parse(r.text)
                if (list.isNotEmpty()) return list
                lastError = ApiError.Http(r.status, "Institute (üres lista)")
            } catch (e: Exception) {
                log.logExchange(req, null, e, System.currentTimeMillis() - t0)
                lastError = AuthError.Network(e.toString())
            }
        }
        throw lastError
    }

    companion object {
        /**
         * Tolerant decoding: a bare array or one wrapped in `institutes`/`items`, camelCase or PascalCase keys.
         * Codes must be a single DNS label, because they become `{code}.e-kreta.hu`.
         */
        fun parse(text: String): List<Institute> {
            val json = runCatching { KretaJson.parseToJsonElement(text) }.getOrNull() ?: return emptyList()
            val rows: List<Any> = when (json) {
                is JsonArray -> json
                is JsonObject -> listOf("institutes", "Institutes", "items", "Items", "data").firstNotNullOfOrNull { json[it] as? JsonArray } ?: emptyList()
                else -> emptyList()
            }
            fun str(row: JsonObject, keys: List<String>): String? {
                for (k in keys) { val v = (row[k] as? JsonPrimitive)?.takeIf { it.isString }?.content; if (!v.isNullOrEmpty()) return v }
                return null
            }
            val seen = HashSet<String>()
            val out = mutableListOf<Institute>()
            for (row in rows.filterIsInstance<JsonObject>()) {
                val raw = str(row, listOf("instituteCode", "InstituteCode", "code", "Code", "azonosito", "Azonosito")) ?: continue
                val code = raw.trim().lowercase()
                if (!isValidCode(code) || !seen.add(code)) continue
                out.add(Institute(code, str(row, listOf("name", "Name", "nev", "Nev")) ?: code, str(row, listOf("city", "City", "varos", "Varos")) ?: ""))
            }
            val collator = Collator.getInstance(Locale.forLanguageTag("hu"))
            return out.sortedWith { a, b -> collator.compare(a.name, b.name) }
        }

        fun isValidCode(code: String): Boolean =
            code.isNotEmpty() && code.length <= 63 && code.all { it in 'a'..'z' || it in '0'..'9' || it == '-' } &&
                code.first() != '-' && code.last() != '-'

        /** Diacritic- and case-insensitive search over name, city and code; every word must match. */
        fun search(query: String, list: List<Institute>, limit: Int = 50): List<Institute> {
            val words = query.folded.split(" ").filter { it.isNotEmpty() }
            if (words.isEmpty()) return list.take(limit)
            return list.asSequence().filter { inst ->
                val hay = "${inst.name} ${inst.city} ${inst.code}".folded
                words.all { hay.contains(it) }
            }.take(limit).toList()
        }
    }
}
