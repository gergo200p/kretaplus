@file:UseSerializers(InstantSerializer::class)

package hu.kretaplus.kit

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.Duration
import java.time.Instant

@Serializable
data class SyncStatus(
    val lastSuccess: Instant? = null,
    val lastAttempt: Instant? = null,
    val lastError: String? = null,
    /** Endpoints that failed in the last otherwise-successful sync */
    val partialFailures: List<String> = emptyList(),
    val consecutiveFailures: Int = 0,
    val lastBackfill: Instant? = null,
) {
    enum class Health { Fresh, Stale, Failing, Never }

    fun health(now: Instant): Health {
        val s = lastSuccess ?: return if (lastError == null) Health.Never else Health.Failing
        if (consecutiveFailures > 0 && lastError != null) return Health.Failing
        return if (Duration.between(s, now).seconds > STALE_AFTER_SECONDS) Health.Stale else Health.Fresh
    }

    /** „Szinkron: 12 perce” */
    fun label(now: Instant): String = lastSuccess?.let { "Szinkron: ${KretaDate.relativePast(it, now)}" } ?: "Még nem volt szinkron"

    companion object { const val STALE_AFTER_SECONDS = 6 * 3600L }
}

sealed class SyncOutcome {
    data class Success(val partial: List<String>) : SyncOutcome()
    data class Failed(val message: String) : SyncOutcome()
    data object NeedsLogin : SyncOutcome()
}

private class Fetched<T>(val value: T?, val failure: String?, val error: String?)

private suspend fun <T> fetch(name: String, op: suspend () -> T): Fetched<T> =
    try { Fetched(op(), null, null) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Fetched(null, name, e.toString()) }

/** Pulls everything for one account, merges into the cached snapshot and records status. */
class SyncEngine(
    private val api: KretaApi,
    private val auth: AuthManager,
    status: SyncStatus = SyncStatus(),
    private val log: DebugLog = DebugLog.shared,
    private val now: () -> Instant = Instant::now,
) {
    var status: SyncStatus = status
        private set
    private val mutex = Mutex()

    /** Concurrent calls (foreground + pull-to-refresh at the same time) run one after the other, never in parallel. */
    suspend fun sync(cached: Snapshot?): Pair<Snapshot?, SyncOutcome> = mutex.withLock { perform(cached) }

    private suspend fun perform(cached: Snapshot?): Pair<Snapshot?, SyncOutcome> {
        val t = now()
        status = status.copy(lastAttempt = t)
        log.add(DebugEntry.Kind.Sync, "Szinkron indul")
        // Make sure auth is OK first: this is where refresh / silent re-login happens.
        try { auth.accessToken() } catch (e: Exception) { return fail(cached, e) }

        val (yearStart, _) = BreakCountdown.schoolYear(t)
        val needsBackfill = cached == null || status.lastBackfill?.let { Duration.between(it, t).toDays() > 7 } ?: true
        val lessonFrom = if (needsBackfill) yearStart else KretaDate.addDays(-14, KretaDate.startOfWeek(t))
        val lessonTo = KretaDate.addDays(20, KretaDate.startOfWeek(t))
        val failures = mutableListOf<String>()

        val studentF = fetch("Tanuló") { api.student() }
        val studentDTO = studentF.value ?: return fail(cached, AuthError.ProtocolError("a tanulói adatlap nem érhető el (${studentF.error ?: "?"})"))
        val groupsF = fetch("Osztályok") { api.classGroups() }
        val groups = groupsF.value ?: emptyList()
        val mainGroup = groups.firstOrNull { (it.Tipus ?: "").folded.contains("osztaly") && it.IsAktiv != false } ?: groups.firstOrNull()
        val taskUid = mainGroup?.OktatasNevelesiFeladat?.Uid
        val student = Student(studentDTO.Nev ?: "Diák", studentDTO.IntezmenyNev ?: "", studentDTO.IntezmenyAzonosito ?: api.instituteCode,
            mainGroup?.Nev, taskUid)

        return coroutineScope {
            val gradesD = async { fetch("Jegyek") { api.grades() } }
            val lessonsD = async { fetch("Órarend") { api.timetable(lessonFrom, lessonTo) } }
            val testsD = async { fetch("Számonkérések") { api.tests(yearStart) } }
            val homeworkD = async { fetch("Házi feladatok") { api.homework(KretaDate.addDays(-30, t)) } }
            val absencesD = async { fetch("Mulasztások") { api.absences() } }
            val notesD = async { fetch("Feljegyzések") { api.notes() } }
            val calendarD = async { fetch("Tanév rendje") { api.schoolCalendar() } }
            val messagesD = async { fetch("Üzenetek") { api.messages() } }
            val averagesF = if (taskUid == null) Fetched(emptyList(), null, null) else fetch("Osztályátlag") { api.classAverages(taskUid) }
            val grades = gradesD.await(); val lessons = lessonsD.await(); val tests = testsD.await(); val homework = homeworkD.await()
            val absences = absencesD.await(); val notes = notesD.await(); val calendar = calendarD.await(); val messages = messagesD.await()
            listOf(groupsF.failure, grades.failure, lessons.failure, tests.failure, homework.failure, absences.failure, notes.failure,
                calendar.failure, messages.failure, averagesF.failure).filterNotNull().forEach(failures::add)
            for ((name, err) in listOf("Jegyek" to grades.error, "Órarend" to lessons.error, "Üzenetek" to messages.error, "Számonkérések" to tests.error)) {
                if (err != null) log.add(DebugEntry.Kind.Warning, "$name lekérése sikertelen", err)
            }

            val fresh = Snapshot(
                student = student, grades = grades.value ?: cached?.grades ?: emptyList(), lessons = lessons.value ?: emptyList(),
                tests = tests.value ?: cached?.tests ?: emptyList(), homework = homework.value ?: emptyList(),
                absences = absences.value ?: cached?.absences ?: emptyList(), notes = notes.value ?: cached?.notes ?: emptyList(),
                messages = messages.value ?: emptyList(), calendar = calendar.value ?: emptyList(), classAverages = averagesF.value ?: emptyList(),
                fetchedAt = t,
            )
            val lessonsOK = "Órarend" !in failures
            val merged = cached?.merging(fresh, if (lessonsOK) lessonFrom else null, if (lessonsOK) lessonTo else null) ?: fresh
            if (lessonsOK && needsBackfill) status = status.copy(lastBackfill = t)

            // Core data missing entirely → count as failed sync, but still keep what we got.
            if (failures.contains("Jegyek") && failures.contains("Órarend")) {
                return@coroutineScope fail(merged, AuthError.ProtocolError("jegyek és órarend sem jött le"))
            }
            status = status.copy(
                lastSuccess = t, lastError = if (failures.isEmpty()) null else "Részleges: ${failures.joinToString(", ")}",
                partialFailures = failures.toList(), consecutiveFailures = 0,
            )
            log.add(DebugEntry.Kind.Sync, if (failures.isEmpty()) "Szinkron kész" else "Szinkron kész, hiányzik: ${failures.joinToString(", ")}",
                "${merged.grades.size} jegy, ${merged.lessons.size} óra, ${merged.tests.size} számonkérés")
            merged to SyncOutcome.Success(failures.toList())
        }
    }

    private fun fail(snapshot: Snapshot?, error: Throwable): Pair<Snapshot?, SyncOutcome> {
        val auth = error as? AuthError
        val message = error.toString()
        status = status.copy(consecutiveFailures = status.consecutiveFailures + 1, lastError = message)
        log.add(DebugEntry.Kind.Warning, "Szinkron sikertelen", message)
        return when (auth) {
            AuthError.InvalidCredentials, AuthError.NoCredentials, is AuthError.InteractiveLoginRequired -> snapshot to SyncOutcome.NeedsLogin
            else -> snapshot to SyncOutcome.Failed(message)
        }
    }

    /** Loads the body of a single message on demand. */
    suspend fun loadMessage(id: String): Message? = runCatching { api.message(id) }.getOrNull()
}
