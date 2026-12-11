package hu.kretaplus.app.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import hu.kretaplus.app.AppModel
import hu.kretaplus.app.design.Glyph
import hu.kretaplus.app.design.K
import hu.kretaplus.app.design.KFont
import hu.kretaplus.app.design.MarginNote
import hu.kretaplus.app.design.NotebookPage
import hu.kretaplus.app.design.OutlineButton
import hu.kretaplus.app.design.PageKind
import hu.kretaplus.app.design.PaperSlip
import hu.kretaplus.app.design.PenGlyph
import hu.kretaplus.app.design.SlabButton
import hu.kretaplus.kit.AuthError
import hu.kretaplus.kit.Credentials
import hu.kretaplus.kit.DebugEntry
import hu.kretaplus.kit.DebugLog
import hu.kretaplus.kit.IdpClient
import hu.kretaplus.kit.Institute
import hu.kretaplus.kit.InstituteDirectory
import hu.kretaplus.kit.OkHttpTransport
import hu.kretaplus.kit.Pkce
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(model: AppModel, prefill: Credentials?, isReauth: Boolean, onClose: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var institutes by remember { mutableStateOf<List<Institute>>(emptyList()) }
    var loadingSchools by remember { mutableStateOf(false) }
    var schoolError by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(prefill?.let { Institute(it.instituteCode, it.instituteCode, "") }) }
    var manualCode by remember { mutableStateOf("") }
    var username by remember { mutableStateOf(prefill?.username ?: "") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showWeb by remember { mutableStateOf(false) }
    var showDebug by remember { mutableStateOf(false) }
    val webAccount = prefill?.password?.isEmpty() ?: false

    LaunchedEffect(Unit) {
        if (institutes.isNotEmpty()) return@LaunchedEffect
        loadingSchools = true
        val cache = java.io.File(ctx.filesDir, "institutes.json")
        runCatching { InstituteDirectory.parse(cache.readText()) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { institutes = it }
        try {
            val list = InstituteDirectory(OkHttpTransport()).fetchAll()
            institutes = list
            runCatching { cache.writeText(hu.kretaplus.kit.KretaJson.encodeToString(kotlinx.serialization.builtins.ListSerializer(Institute.serializer()), list)) }
        } catch (e: Exception) {
            if (institutes.isEmpty()) {
                schoolError = "Az iskolalista most nem érhető el."
                DebugLog.shared.add(DebugEntry.Kind.Warning, "Iskolalista: $e")
            }
        }
        loadingSchools = false
    }

    fun submit() {
        val inst = selected ?: return
        if (busy || username.isBlank() || password.isEmpty()) return
        busy = true; error = null
        scope.launch {
            try {
                model.signIn(inst, username, password)
                password = ""
                onClose?.invoke()
            } catch (e: AuthError.InvalidCredentials) {
                error = "A KRÉTA szerint hibás a felhasználónév vagy a jelszó. Ha biztosan jó, próbáld a „Belépés a KRÉTA saját oldalán” gombot."
            } catch (e: Exception) {
                DebugLog.shared.add(DebugEntry.Kind.Warning, "Háttér-bejelentkezés sikertelen", e.toString())
                error = "A háttérben nem sikerült belépni ($e). Lépj be a KRÉTA saját oldalán — lent a gomb."
            } finally { busy = false }
        }
    }

    fun webSubmit(code: String, pkce: Pkce) {
        val inst = selected ?: return
        busy = true; error = null
        scope.launch {
            try {
                model.completeWebLogin(inst, username, code, pkce)
                password = ""
                onClose?.invoke()
            } catch (e: Exception) {
                DebugLog.shared.add(DebugEntry.Kind.Warning, "KRÉTA oldali belépés: tokencsere sikertelen", e.toString())
                error = "A KRÉTA oldalán sikerült, de a belépés befejezése nem ($e). A részletek a Hibakereső naplóban."
            } finally { busy = false }
        }
    }

    if (showDebug) {
        BackHandler { showDebug = false }
        DebugScreen(model, onBack = { showDebug = false }, backLabel = "Kész")
        return
    }
    val inst = selected
    if (showWeb && inst != null) {
        WebLoginScreen(inst, username, onCode = { code, pkce -> showWeb = false; webSubmit(code, pkce) }, onCancel = { showWeb = false })
        return
    }
    if (onClose != null) BackHandler(onBack = onClose)

    NotebookPage(PageKind.Lined) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().imePadding().padding(bottom = 60.dp)) {
            if (onClose != null) BackRow(onClose, "Mégse")
            // Header
            Column(Modifier.padding(start = K.contentX, end = 24.dp, top = if (onClose != null) 8.dp else 40.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MarginNote(if (isReauth) "A KRÉTA kidobott" else "e-napló, csak szebben", color = K.redPen)
                Text(if (isReauth) (if (webAccount) "Lépj be újra." else "Jelszó kell.") else "Kréta+", style = KFont.condensed(if (isReauth) 64.sp else 96.sp))
                if (isReauth) {
                    Text(
                        if (webAccount) "Lejárt a KRÉTA munkamenet. Lépj be újra a KRÉTA saját oldalán, és megy tovább a szinkron."
                        else "A mentett jelszavadat a KRÉTA már nem fogadja el — valószínűleg megváltoztattad. Írd be az újat, és megy tovább a szinkron.",
                        style = KFont.body(14.sp, K.paper.copy(alpha = 0.75f)),
                    )
                }
            }
            if (inst == null) {
                Column(Modifier.padding(start = K.contentX, end = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("1. Iskola", style = KFont.semi(22.sp))
                    Field(query, { query = it }, "Iskola neve, városa vagy azonosítója")
                    if (loadingSchools) Text("Iskolák betöltése…", style = KFont.body(13.sp, K.pencil))
                    schoolError?.let {
                        Text(it, style = KFont.body(13.sp, K.redPen))
                        Text("Add meg kézzel az intézmény azonosítóját (pl. klik012345001) — megtalálod az intezmenykereso.e-kreta.hu oldalon.",
                            style = KFont.body(13.sp, K.paper.copy(alpha = 0.7f)))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.weight(1f)) { Field(manualCode, { manualCode = it }, "intézményazonosító") }
                            OutlineButton("Tovább") {
                                val code = manualCode.trim().lowercase()
                                if (InstituteDirectory.isValidCode(code)) selected = Institute(code, manualCode.trim(), "") else error = "Ez nem érvényes intézményazonosító."
                            }
                        }
                    }
                    if (query.isNotBlank()) {
                        for (i in InstituteDirectory.search(query, institutes, 30)) {
                            Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { selected = i }
                                .drawBehind { drawLine(K.pencil.copy(alpha = 0.3f), Offset(0f, size.height), Offset(size.width, size.height), 1f) }
                                .padding(vertical = 8.dp)) {
                                Text(i.name, style = KFont.body(16.sp, K.paper, FontWeight.SemiBold))
                                MarginNote("${i.city} · ${i.code}", size = 11.sp)
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.padding(start = K.contentX, end = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            Text(inst.name, style = KFont.semi(20.sp))
                            MarginNote(inst.code, size = 11.sp)
                        }
                        if (!isReauth) OutlineButton("Másik iskola") { selected = null }
                    }
                    Text("2. Belépés", style = KFont.semi(22.sp), modifier = Modifier.padding(top = 10.dp))
                    Field(username, { username = it }, "Felhasználónév (oktatási azonosító)", keyboard = KeyboardType.Ascii)
                    Field(password, { password = it }, "Jelszó", secret = true, onDone = { submit() })
                    error?.let { Text(it, style = KFont.body(13.sp, K.redPen, FontWeight.SemiBold), modifier = Modifier.padding(vertical = 4.dp)) }
                    SlabButton(if (busy) "Belépés…" else "Belépés", enabled = !busy && username.isNotBlank() && password.isNotEmpty()) { submit() }
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(K.ink)
                            .drawBehind { drawRect(K.highlighter, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx())) }
                            .clickable(enabled = !busy, role = Role.Button) { error = null; showWeb = true }.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("Belépés a KRÉTA saját oldalán", style = KFont.body(16.sp, K.paper, FontWeight.Bold))
                        Text("ha a fenti nem megy — itt a KRÉTA kéri a jelszót, nem mi", style = KFont.body(11.sp, K.paper))
                    }
                    Text("A jelszavad csak ennek a telefonnak a titkosított tárolójában (Android Keystore) van. Arra kell, hogy ha a KRÉTA egyszer kidob, a Kréta+ csendben vissza tudjon lépni helyetted.",
                        style = KFont.body(13.sp, K.paper.copy(alpha = 0.6f)), modifier = Modifier.padding(top = 6.dp))
                }
            }
            if (!isReauth) {
                Box(Modifier.padding(start = K.contentX, end = 32.dp, top = 40.dp).clickable(role = Role.Button) { model.startDemo() }) {
                    PaperSlip("demo-button", tape = K.highlighter) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Csak nézelődöm", style = KFont.semi(20.sp, K.ink))
                            Text("Demó: egy kitalált diák teljes tanéve, Wrappeddel együtt.", style = KFont.body(13.sp, K.ink))
                        }
                    }
                }
            }
            Text("Hibakereső napló", style = KFont.body(13.sp, K.pencil),
                modifier = Modifier.padding(start = K.contentX, top = 28.dp).clickable(role = Role.Button) { showDebug = true }.padding(vertical = 6.dp))
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, placeholder: String, secret: Boolean = false,
                  keyboard: KeyboardType = KeyboardType.Text, onDone: (() -> Unit)? = null) {
    Box(
        Modifier.fillMaxWidth().background(K.inkRaised)
            .drawBehind { drawRect(K.highlighter, topLeft = Offset(0f, size.height - 2.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width, 2.dp.toPx())) }
            .padding(12.dp),
    ) {
        if (value.isEmpty()) Text(placeholder, style = KFont.body(16.sp, K.pencil))
        BasicTextField(
            value, onChange, singleLine = true, textStyle = KFont.body(16.sp, K.paper), cursorBrush = SolidColor(K.highlighter),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = if (secret) KeyboardType.Password else keyboard,
                imeAction = if (onDone != null) ImeAction.Done else ImeAction.Next),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * KRÉTA's own login page in a WebView — the way current KRÉTA clients log in. The page runs on
 * idp.e-kreta.hu; Kréta+ never sees the password. When KRÉTA redirects to the app's redirect URI
 * the navigation is stopped and the one-time code is handed back.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebLoginScreen(institute: Institute, username: String, onCode: (String, Pkce) -> Unit, onCancel: () -> Unit) {
    var attempt by remember { mutableStateOf(0) }
    val pkce = remember(attempt) { Pkce.random() }
    val state = remember(attempt) { Pkce.randomToken(16) }
    val nonce = remember(attempt) { Pkce.randomToken(16) }
    var loading by remember { mutableStateOf(true) }
    var failure by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    BackHandler(onBack = onCancel)
    Box(Modifier.fillMaxSize().background(K.ink).statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.clickable(role = Role.Button, onClick = onCancel).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PenGlyph(Glyph.Close, K.paper, Modifier.padding(end = 4.dp))
                    Text("Mégse", style = KFont.note(13.sp, K.paper))
                }
                Text("KRÉTA belépés", style = KFont.semi(17.sp), modifier = Modifier.padding(start = 12.dp))
            }
            key(attempt) {
                AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
                    CookieManager.getInstance().removeAllCookies(null)
                    WebView(c).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.cacheMode = WebSettings.LOAD_NO_CACHE
                        settings.userAgentString = IdpClient.BROWSER_USER_AGENT
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val url = request.url.toString()
                                if (IdpClient.isRedirect(url)) {
                                    val code = IdpClient.codeFromRedirect(url, state)
                                    if (code != null) onCode(code, pkce)
                                    else failure = "A KRÉTA nem adott belépési kódot (${request.url.getQueryParameter("error") ?: "ismeretlen ok"})."
                                    return true
                                }
                                val host = request.url.host ?: ""
                                if (!host.endsWith("e-kreta.hu") && !host.endsWith("ekreta.hu")) {
                                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                    return true
                                }
                                return false
                            }
                            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) { loading = true }
                            override fun onPageFinished(view: WebView, url: String) { loading = false }
                        }
                        loadUrl(IdpClient.webLoginUrl(pkce, state, nonce, username, institute.code))
                    }
                }, onRelease = { it.destroy() })
            }
        }
        if (loading) Text("Betöltés…", style = KFont.body(13.sp, K.paper), modifier = Modifier.align(Alignment.Center))
        failure?.let { f ->
            Column(Modifier.align(Alignment.Center).padding(24.dp).background(K.inkRaised).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(f, style = KFont.body(13.sp, K.redPen, FontWeight.SemiBold))
                OutlineButton("Újra") { failure = null; attempt++ }
            }
        }
    }
}
