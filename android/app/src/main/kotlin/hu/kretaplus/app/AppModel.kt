package hu.kretaplus.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hu.kretaplus.kit.AccountInfo
import hu.kretaplus.kit.AuthManager
import hu.kretaplus.kit.CredentialStore
import hu.kretaplus.kit.Credentials
import hu.kretaplus.kit.DebugEntry
import hu.kretaplus.kit.DebugLog
import hu.kretaplus.kit.DemoData
import hu.kretaplus.kit.FileStore
import hu.kretaplus.kit.Grade
import hu.kretaplus.kit.IdpClient
import hu.kretaplus.kit.InMemoryCredentialStore
import hu.kretaplus.kit.Institute
import hu.kretaplus.kit.KretaApi
import hu.kretaplus.kit.KretaDate
import hu.kretaplus.kit.Message
import hu.kretaplus.kit.OkHttpTransport
import hu.kretaplus.kit.Pkce
import hu.kretaplus.kit.Snapshot
import hu.kretaplus.kit.StudyAgenda
import hu.kretaplus.kit.SyncEngine
import hu.kretaplus.kit.SyncOutcome
import hu.kretaplus.kit.SyncStatus
import hu.kretaplus.kit.WrappedEdition
import hu.kretaplus.kit.WrappedEngine
import hu.kretaplus.kit.WrappedReport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.time.Instant

enum class AppTab(val label: String) { Today("Ma"), Grades("Jegyek"), Tests("Számonkérés"), Inbox("Füzet"), More("Több") }

/** Screens pushed on top of a tab. */
sealed class Route {
    data class SubjectDetail(val key: String) : Route()
    data class TestDetail(val id: String) : Route()
    data class MessageDetail(val id: String) : Route()
    data object Debug : Route()
}

@Serializable
data class TestAttachment(val note: String = "", val photoFiles: List<String> = emptyList())

/** Per-account local state (never sent anywhere). */
@Serializable
data class LocalState(
    val lastOpenedMillis: Long? = null,
    val revealedGrades: Set<String> = emptySet(),
    val testAttachments: Map<String, TestAttachment> = emptyMap(),
    val notifiedGradeIds: Set<String> = emptySet(),
    val notifiedTestIds: Set<String> = emptySet(),
    val notifiedCancelIds: Set<String> = emptySet(),
)

/**
 * App-wide state. One instance per process (see [KretaPlusApp]); the UI observes the Compose state,
 * the background worker calls [backgroundRefresh]. With `context == null` nothing is persisted.
 */
class AppModel(private val context: Context?) {
    enum class Phase { Loading, Login, Ready }

    var phase by mutableStateOf(Phase.Loading)
    var accounts by mutableStateOf<List<AccountInfo>>(emptyList())
    var currentAccountId by mutableStateOf<String?>(null)
    var snapshot by mutableStateOf<Snapshot?>(null)
    var status by mutableStateOf(SyncStatus())
    var syncing by mutableStateOf(false)
    var lastOutcome by mutableStateOf<SyncOutcome?>(null)
    var local by mutableStateOf(LocalState())
    var tab by mutableStateOf(AppTab.Today)
    var stack by mutableStateOf<List<Route>>(emptyList())
    var wrappedReport by mutableStateOf<WrappedReport?>(null)
    var wrappedStartIndex by mutableStateOf(0)
    var showLoginSheet by mutableStateOf(false)
    var loginPrefill by mutableStateOf<Credentials?>(null)
    /** Grades newer than the previous app open, frozen for this session. */
    var newSince by mutableStateOf<Instant?>(null)
    /** Pinned clock for demo screenshots (`--es demoNow 2026-12-09T10:12`). */
    var fixedNow by mutableStateOf<Instant?>(null)
    var isUiTest = false
    /** Biometric lock screen is showing. */
    var locked by mutableStateOf(false)
    private var stoppedAt = 0L
    /** Inbox section to open first (screenshot launch option), e.g. "Absences". */
    var inboxSection: String? = null

    val settings = Settings(context)
    private val files: FileStore? = context?.let { FileStore(File(it.filesDir, "data")) }
    private val store: CredentialStore = context?.let { KeystoreCredentialStore(it) } ?: InMemoryCredentialStore()
    private val transport by lazy { OkHttpTransport() }
    private val engines = HashMap<String, Pair<AuthManager, SyncEngine>>()
    private val syncMutex = Mutex()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val now: Instant get() = fixedNow ?: Instant.now()
    val currentAccount: AccountInfo? get() = accounts.firstOrNull { it.id == currentAccountId }
    val isDemo: Boolean get() = currentAccount?.isDemo ?: false

    // Bootstrap

    fun bootstrap() {
        context?.let { DebugLog.shared.configure(File(it.filesDir, "debug-log.json")) }
        accounts = files?.load(ListSerializer(AccountInfo.serializer()), "accounts.json") ?: emptyList()
        currentAccountId = settings.string("currentAccount") ?: accounts.firstOrNull()?.id
        val id = currentAccountId
        if (id == null || accounts.none { it.id == id }) { phase = Phase.Login; return }
        loadCached(id)
        phase = Phase.Ready
    }

    private fun loadCached(id: String) {
        snapshot = files?.load(Snapshot.serializer(), "snapshot-$id.json")
        status = files?.load(SyncStatus.serializer(), "status-$id.json") ?: SyncStatus()
        local = files?.load(LocalState.serializer(), "local-$id.json") ?: LocalState()
        newSince = local.lastOpenedMillis?.let(Instant::ofEpochMilli)
        if (accounts.firstOrNull { it.id == id }?.isDemo == true) snapshot = DemoData.snapshot(now)
    }

    fun persist() {
        val id = currentAccountId ?: return
        val f = files ?: return
        snapshot?.let { if (!isDemo) f.save(Snapshot.serializer(), it, "snapshot-$id.json") }
        f.save(SyncStatus.serializer(), status, "status-$id.json")
        f.save(LocalState.serializer(), local, "local-$id.json")
        f.save(ListSerializer(AccountInfo.serializer()), accounts, "accounts.json")
        settings.putString("currentAccount", id)
    }

    // Demo

    fun startDemo() {
        val demo = AccountInfo(DemoData.ACCOUNT_ID, "Fazekas Lili (demó)", DemoData.INSTITUTE_CODE, "Gesztenyés Gimnázium", true)
        if (accounts.none { it.id == demo.id }) accounts = accounts + demo
        currentAccountId = demo.id
        local = if (isUiTest) LocalState() else files?.load(LocalState.serializer(), "local-${demo.id}.json") ?: LocalState()
        // In demo the "previous open" was yesterday, so the three fresh grades show up as new.
        newSince = now.minusSeconds(20 * 3600)
        snapshot = DemoData.snapshot(now)
        status = SyncStatus(lastSuccess = now.minusSeconds(4 * 60), lastAttempt = now.minusSeconds(4 * 60))
        phase = Phase.Ready
        showLoginSheet = false
        persist()
        afterDataChange()
    }

    // Login

    suspend fun signIn(institute: Institute, username: String, password: String) {
        val creds = Credentials(institute.code, username.trim(), password)
        val id = AccountInfo.id(creds.instituteCode, creds.username)
        val auth = AuthManager(id, store, IdpClient(transport))
        auth.signIn(creds)
        finishSignIn(id, creds.username, institute)
    }

    /** Login finished on KRÉTA's own page: exchange the code and keep only the tokens (no password). */
    suspend fun completeWebLogin(institute: Institute, typedUsername: String, code: String, pkce: Pkce) {
        val idp = IdpClient(transport)
        val tokens = idp.exchange(code, pkce.verifier)
        val typed = typedUsername.trim()
        val username = tokens.kretaUserName ?: typed.ifEmpty { "fiók" }
        var inst = institute
        val fromToken = tokens.kretaInstituteCode
        if (fromToken != null && fromToken != inst.code) {
            DebugLog.shared.add(DebugEntry.Kind.Auth, "Intézmény a tokenből", "${inst.code} → $fromToken")
            inst = Institute(fromToken, if (inst.name == inst.code) fromToken else inst.name, inst.city)
        }
        val id = AccountInfo.id(inst.code, username)
        AuthManager(id, store, idp).signIn(tokens, inst.code, username)
        finishSignIn(id, username, inst)
    }

    private suspend fun finishSignIn(id: String, username: String, institute: Institute) {
        val info = AccountInfo(id, username, institute.code, institute.name, false)
        accounts = accounts.filter { it.id != id } + info
        currentAccountId = id
        engines.remove(id)
        loadCached(id)
        phase = Phase.Ready
        showLoginSheet = false
        persist()
        sync("bejelentkezés")
    }

    fun savedCredentials(id: String): Credentials? = runCatching { store.loadCredentials(id) }.getOrNull()

    private fun engine(id: String): Pair<AuthManager, SyncEngine>? {
        engines[id]?.let { return it }
        val creds = savedCredentials(id) ?: return null
        val auth = AuthManager(id, store, IdpClient(transport))
        val api = KretaApi(auth, transport, creds.instituteCode)
        val e = auth to SyncEngine(api, auth, status)
        engines[id] = e
        return e
    }

    // Sync

    private var lastSyncStartMillis = 0L

    /** On launch, on every foreground, on pull-to-refresh and from the background worker. */
    suspend fun sync(reason: String, force: Boolean = true) {
        val id = currentAccountId ?: return
        if (syncing) return
        // Launch and the first resume arrive together; one sync is enough.
        if (!force && System.currentTimeMillis() - lastSyncStartMillis < 10_000) return
        syncMutex.withLock {
            lastSyncStartMillis = System.currentTimeMillis()
            syncing = true
            try {
                DebugLog.shared.add(DebugEntry.Kind.Sync, "Szinkron kérés: $reason")
                if (isDemo) {
                    if (!isUiTest) delay(600)
                    snapshot = DemoData.snapshot(now)
                    status = status.copy(lastSuccess = now, lastAttempt = now, lastError = null, consecutiveFailures = 0)
                    lastOutcome = SyncOutcome.Success(emptyList())
                    persist(); afterDataChange()
                    return
                }
                val e = engine(id)
                if (e == null) { loginPrefill = null; phase = Phase.Login; return }
                val before = snapshot
                val (snap, outcome) = withContext(Dispatchers.Default) { e.second.sync(before) }
                status = e.second.status
                lastOutcome = outcome
                if (snap != null) snapshot = snap
                when (outcome) {
                    is SyncOutcome.NeedsLogin -> { loginPrefill = savedCredentials(id); showLoginSheet = true }
                    is SyncOutcome.Success -> context?.let { ctx ->
                        local = if (before != null && snap != null) Notifier.notifyChanges(ctx, before, snap, local, settings, now)
                        else if (snap != null) Notifier.markAllSeen(snap, local) else local
                    }
                    is SyncOutcome.Failed -> {}
                }
                persist(); afterDataChange()
            } finally {
                syncing = false
            }
        }
    }

    suspend fun backgroundRefresh() {
        if (phase == Phase.Loading) bootstrap()
        if (phase != Phase.Ready) return
        sync("háttérfrissítés")
        context?.let { ctx -> snapshot?.let { Notifier.morningBrief(ctx, it, settings, now) } }
    }

    fun afterDataChange() {
        val ctx = context ?: return
        val s = snapshot ?: return
        if (isUiTest) return
        Notifier.updateLiveLesson(ctx, s, settings, now)
        Scheduler.replan(ctx, this)
        Shortcuts.update(ctx, s, now, doneHomework)
        scope.launch { hu.kretaplus.app.widget.Widgets.refresh(ctx) }
    }

    /** After a setting that changes alarms or widgets. */
    fun settingsChanged() = afterDataChange()

    // Lifecycle

    /** Lock on launch, and again after 30 s in the background (not for the photo picker or share sheet). */
    fun lockOnStart(coldStart: Boolean) {
        if (!settings.biometricLock || isUiTest) return
        if (coldStart || (stoppedAt > 0 && System.currentTimeMillis() - stoppedAt > 30_000)) locked = true
    }

    fun didBecomeActive() {
        if (phase != Phase.Ready) return
        scope.launch { sync("megnyitás", force = false) }
    }

    fun didEnterBackground() {
        stoppedAt = System.currentTimeMillis()
        if (phase != Phase.Ready) return
        if (!isDemo) local = local.copy(lastOpenedMillis = now.toEpochMilli())
        persist()
    }

    // Accounts

    fun switchAccount(id: String) {
        if (id == currentAccountId) return
        persist()
        currentAccountId = id
        stack = emptyList()
        if (accounts.firstOrNull { it.id == id }?.isDemo == true) { startDemo(); return }
        engines.remove(id)
        loadCached(id)
        persist()
        scope.launch { sync("fiókváltás") }
    }

    fun removeAccount(id: String) {
        engines.remove(id)?.first?.signOut() ?: runCatching { store.deleteAll(id) }
        accounts = accounts.filter { it.id != id }
        for (f in listOf("snapshot", "status", "local")) files?.remove("$f-$id.json")
        if (currentAccountId == id) {
            currentAccountId = accounts.firstOrNull()?.id
            val next = currentAccountId
            if (next != null) loadCached(next) else { snapshot = null; phase = Phase.Login }
        }
        files?.save(ListSerializer(AccountInfo.serializer()), accounts, "accounts.json")
        settings.putString("currentAccount", currentAccountId)
    }

    // Local actions

    val doneHomework: Set<String> get() = StudyAgenda.doneSet(settings.doneHomework)
    fun toggleHomework(id: String) {
        settings.updateDoneHomework(StudyAgenda.toggled(id, settings.doneHomework))
        context?.let { ctx -> scope.launch { hu.kretaplus.app.widget.Widgets.refresh(ctx) } }
    }

    val revisionDone: Set<String> get() = StudyAgenda.doneSet(settings.revisionDone)
    fun toggleRevision(id: String) = settings.updateRevisionDone(StudyAgenda.toggled(id, settings.revisionDone))

    fun reveal(gradeId: String) { local = local.copy(revealedGrades = local.revealedGrades + gradeId); persist() }
    fun isNew(g: Grade): Boolean = newSince?.let { g.recordedAt > it } ?: false
    fun isHidden(g: Grade): Boolean = isNew(g) && g.id !in local.revealedGrades && settings.gradeReveal

    fun attachment(testId: String): TestAttachment = local.testAttachments[testId] ?: TestAttachment()
    fun setAttachment(a: TestAttachment, testId: String) { local = local.copy(testAttachments = local.testAttachments + (testId to a)); persist() }

    /** Message bodies are not in the list endpoint: fetched when opened. */
    suspend fun loadMessage(m: Message): Message {
        if (m.body != null || isDemo) return m
        val id = currentAccountId ?: return m
        val full = engine(id)?.second?.loadMessage(m.id) ?: return m
        snapshot = snapshot?.let { s -> s.copy(messages = s.messages.map { if (it.id == m.id) it.copy(body = full.body, isRead = true) else it }) }
        persist()
        return full
    }

    fun openWrapped(edition: WrappedEdition, startIndex: Int = 0) {
        val s = snapshot ?: return
        wrappedStartIndex = startIndex
        wrappedReport = WrappedEngine.build(s, edition, now)
    }

    fun push(r: Route) { stack = stack + r }
    fun pop(): Boolean { if (stack.isEmpty()) return false; stack = stack.dropLast(1); return true }
    fun select(t: AppTab) { tab = t; stack = emptyList() }

    /** Debug/screenshot launch options, the Android twin of the iOS UI-test launch arguments. */
    fun applyLaunchOptions(demo: Boolean, demoNow: String?, startTab: String?, uiTest: Boolean, loginScreen: Boolean,
                           wrapped: String?, wrappedSlide: Int, route: String?, inbox: String? = null) {
        isUiTest = uiTest
        inboxSection = inbox
        demoNow?.let { KretaDate.parse(it) }?.let { fixedNow = it }
        if (loginScreen) { phase = Phase.Login; return }
        if (demo) startDemo()
        startTab?.let { t -> AppTab.entries.firstOrNull { it.name.equals(t, ignoreCase = true) }?.let { select(it) } }
        when {
            route == "debug" -> push(Route.Debug)
            route?.startsWith("subject:") == true -> push(Route.SubjectDetail(route.removePrefix("subject:")))
            route == "firstTest" -> snapshot?.tests?.filter { it.date >= KretaDate.startOfDay(now) }?.minByOrNull { it.date }?.let { push(Route.TestDetail(it.id)) }
            route == "firstMessage" -> snapshot?.messages?.firstOrNull()?.let { push(Route.MessageDetail(it.id)) }
        }
        when (wrapped) {
            "year" -> openWrapped(WrappedEngine.yearEdition(now), wrappedSlide)
            "semester" -> openWrapped(WrappedEngine.semesterEdition(now, snapshot?.calendar ?: emptyList()), wrappedSlide)
        }
    }
}
