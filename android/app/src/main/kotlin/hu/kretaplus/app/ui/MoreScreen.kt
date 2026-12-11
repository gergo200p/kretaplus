package hu.kretaplus.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.kretaplus.app.AppModel
import hu.kretaplus.app.AppIcons
import hu.kretaplus.app.Biometric
import hu.kretaplus.app.Export
import hu.kretaplus.app.Scheduler
import hu.kretaplus.app.design.LocalAccent
import hu.kretaplus.app.Route
import hu.kretaplus.app.design.AccentChoice
import hu.kretaplus.app.design.Glyph
import hu.kretaplus.app.design.K
import hu.kretaplus.app.design.KFont
import hu.kretaplus.app.design.MarginNote
import hu.kretaplus.app.design.NotebookPage
import hu.kretaplus.app.design.OutlineButton
import hu.kretaplus.app.design.PageKind
import hu.kretaplus.app.design.PenGlyph
import hu.kretaplus.app.design.hardShadow
import hu.kretaplus.kit.DebugEntry
import hu.kretaplus.kit.DebugLog
import hu.kretaplus.kit.KretaDate
import hu.kretaplus.kit.WrappedEngine

@Composable
fun MoreScreen(model: AppModel) {
    val ctx = LocalContext.current
    val now = model.now
    val st = model.settings
    NotebookPage(PageKind.Plain) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(bottom = 110.dp)) {
            Column(Modifier.padding(start = K.contentX, top = 8.dp, bottom = 8.dp)) {
                MarginNote("beállítások, extrák", color = K.redPen)
                Text("Több", style = KFont.condensed(56.sp))
            }

            Group("Wrapped") {
                val year = WrappedEngine.yearEdition(now)
                WrappedRow(year.title, "naptári év", K.highlighter) { model.openWrapped(year) }
                WrappedEngine.nextYearUnlock(now)?.let { Hint("Az idei Év Wrapped ${KretaDate.dayLabel(it, weekday = false)} nyílik.") }
                val sem = WrappedEngine.semesterEdition(now, model.snapshot?.calendar ?: emptyList())
                WrappedRow(sem.title, "lezárt félév", K.pink) { model.openWrapped(sem) }
            }

            Group("Fiókok") {
                for (a in model.accounts) {
                    Row(Modifier.fillMaxWidth().clickable { model.switchAccount(a.id) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(a.displayName, style = KFont.body(16.sp))
                            Text(a.schoolName, style = KFont.body(12.sp, K.pencil))
                        }
                        if (a.id == model.currentAccountId) MarginNote("aktív", color = K.highlighter)
                        OutlineButton("Kilépés", Modifier.padding(start = 10.dp), color = K.redPen) { model.removeAccount(a.id) }
                    }
                }
                Action("+ Új fiók hozzáadása") { model.loginPrefill = null; model.showLoginSheet = true }
                if (model.accounts.none { it.isDemo }) Action("Demó fiók") { model.startDemo() }
            }

            Group("Okos ébresztő") {
                Toggle("Ébresztő az első óra előtt", st.alarmEnabled) { on ->
                    st.updateAlarmEnabled(on); model.settingsChanged()
                    if (on && !Scheduler.canExact(ctx) && Build.VERSION.SDK_INT >= 31) {
                        runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName))) }
                    }
                }
                Stepper("Ennyivel előtte: ${st.alarmLead} perc", { st.updateAlarmLead((st.alarmLead - 5).coerceAtLeast(20)); model.settingsChanged() },
                    { st.updateAlarmLead((st.alarmLead + 5).coerceAtMost(180)); model.settingsChanged() })
                if (st.alarmEnabled) {
                    Hint(if (st.nextAlarm.isNotEmpty()) "Következő: ${st.nextAlarm}" else "Nincs tanítási nap a következő két hétben.", K.highlighter)
                    Hint("Minden szinkron után újratervez: ha elmarad az első óra, később csörög.")
                    if (!Scheduler.canFullScreen(ctx) && Build.VERSION.SDK_INT >= 34) {
                        Hint("A telefon most nem engedi, hogy az ébresztő teljes képernyőn jelenjen meg (csak értesítésként szól).", K.redPen)
                        Action("Teljes képernyős ébresztő engedélyezése") {
                            runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + ctx.packageName))) }
                        }
                    }
                } else {
                    model.snapshot?.let { s -> Scheduler.nextWake(s, now, st.alarmLead) }?.let { (wake, lesson) ->
                        Hint("Legközelebb ${KretaDate.dayLabel(wake, weekday = false)} ${KretaDate.time(wake)}-kor szólna (első óra ${KretaDate.time(lesson.start)}).")
                    }
                }
            }

            Group("Értesítések") {
                Toggle("Reggeli összefoglaló", st.morningBrief) { st.updateMorningBrief(it); model.settingsChanged() }
                if (st.morningBrief) {
                    val m = st.morningMinutes
                    Stepper("Időpont: %d:%02d".format(m / 60, m % 60), { st.updateMorningMinutes((m - 15).coerceAtLeast(300)); model.settingsChanged() },
                        { st.updateMorningMinutes((m + 15).coerceAtMost(600)); model.settingsChanged() })
                }
                Toggle("Új jegy", st.notifyGrades) { st.updateNotifyGrades(it) }
                Toggle("Új számonkérés", st.notifyTests) { st.updateNotifyTests(it) }
                Toggle("Elmaradó óra", st.notifyCancel) { st.updateNotifyCancel(it) }
                Toggle("Élő óra értesítés (visszaszámláló)", st.liveLesson) { st.updateLiveLesson(it); model.afterDataChange() }
                Hint("Az új jegyekről és dolgozatokról a háttérfrissítés szól, nagyjából óránként.")
            }

            Group("Naptár") {
                var includeTimetable by remember { mutableStateOf(true) }
                var msg by remember { mutableStateOf<String?>(null) }
                Toggle("Órarend is (2 hét)", includeTimetable) { includeTimetable = it }
                Action("Exportálás a naptárba (.ics)") {
                    model.snapshot?.let { s -> msg = runCatching { Export.exportCalendar(ctx, s, now, includeTimetable) }.getOrElse { it.message } }
                }
                Action("Házik emlékeztetőként (előző este 18:00)") {
                    model.snapshot?.let { s -> msg = runCatching { Export.exportHomeworkReminders(ctx, s, now, model.doneHomework) }.getOrElse { it.message } }
                }
                msg?.let { Hint(it, K.highlighter) }
            }

            Group("Kinézet és adatvédelem") {
                Text("Kiemelőszín", style = KFont.body(15.sp), modifier = Modifier.padding(top = 6.dp))
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (c in AccentChoice.entries) {
                        val on = st.accent == c.name
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(2.dp)).background(c.color)
                                .border(3.dp, if (on) K.paper else Color.Transparent, RoundedCornerShape(2.dp))
                                .clickable(role = Role.RadioButton, onClickLabel = c.label) { st.updateAccent(c.name) },
                        )
                    }
                }
                Text("Alkalmazásikon", style = KFont.body(15.sp), modifier = Modifier.padding(top = 10.dp))
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    for ((name, label) in AppIcons.all) {
                        val on = st.appIcon == name
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable(role = Role.RadioButton, onClickLabel = label) {
                                if (!on) { st.updateAppIcon(name); runCatching { AppIcons.apply(ctx, name) } }
                            }) {
                            Image(painterResource(AppIcons.preview(name)), contentDescription = label,
                                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
                                    .border(3.dp, if (on) LocalAccent.current else Color.Transparent, RoundedCornerShape(12.dp)))
                            Text(label, style = KFont.note(11.sp, if (on) K.paper else K.pencil), modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                Toggle("Új jegyek elrejtése, amíg meg nem nézed", st.gradeReveal) { st.updateGradeReveal(it) }
                val activity = LocalContext.current as? FragmentActivity
                var lockMsg by remember { mutableStateOf<String?>(null) }
                Toggle("Zárolás ujjlenyomattal / PIN-kóddal", st.biometricLock) { on ->
                    if (!on) { st.updateBiometricLock(false); return@Toggle }
                    if (!Biometric.available(ctx)) { lockMsg = "Előbb állíts be képernyőzárat a telefonon."; return@Toggle }
                    activity?.let { act -> Biometric.prompt(act, "Zárolás bekapcsolása") { ok -> if (ok) st.updateBiometricLock(true) } }
                }
                lockMsg?.let { Hint(it, K.redPen) }
            }

            Group("Hibakeresés") {
                Action("Hibakereső napló") { model.push(Route.Debug) }
                Text("Szinkron: ${model.status.label(now)}", style = KFont.body(14.sp, K.pencil))
                model.status.lastError?.let { Text(it, style = KFont.body(12.sp, K.redPen)) }
            }

            Text("A Kréta+ nem hivatalos KRÉTA-kliens, nincs kapcsolatban az eKRÉTA Zrt.-vel. Betűtípus: Bricolage Grotesque (SIL OFL 1.1).",
                style = KFont.body(12.sp, K.pencil), modifier = Modifier.padding(start = K.contentX, end = 24.dp, top = 24.dp))
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = K.contentX, end = 18.dp, top = 22.dp)) {
        MarginNote(title, color = K.paper.copy(alpha = 0.55f))
        Column(Modifier.padding(top = 4.dp), content = content)
    }
}

@Composable
private fun Hint(text: String, color: Color = K.pencil) = Text(text, style = KFont.body(12.sp, color), modifier = Modifier.padding(vertical = 4.dp))

@Composable
private fun Action(text: String, onClick: () -> Unit) {
    Text(text, style = KFont.body(15.sp, K.highlighter, FontWeight.SemiBold),
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 10.dp))
}

@Composable
private fun Toggle(text: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!value) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = KFont.body(15.sp), modifier = Modifier.weight(1f))
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = K.redPen, checkedThumbColor = K.paper,
            uncheckedTrackColor = K.inkRaised, uncheckedThumbColor = K.pencil, uncheckedBorderColor = K.pencil))
    }
}

@Composable
private fun Stepper(text: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = KFont.body(15.sp), modifier = Modifier.weight(1f))
        OutlineButton("−", color = K.paper, onClick = onMinus)
        OutlineButton("+", Modifier.padding(start = 6.dp), color = K.paper, onClick = onPlus)
    }
}

@Composable
private fun WrappedRow(title: String, sub: String, color: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(2.dp)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).hardShadow(shape, dy = 3.dp).clip(shape).background(color)
            .clickable(role = Role.Button, onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = KFont.condensed(24.sp, K.ink))
            MarginNote(sub, color = K.ink.copy(alpha = 0.6f), size = 10.sp)
        }
        PenGlyph(Glyph.Play, K.ink, Modifier.size(20.dp))
    }
}

/** Copyable request/response log. Passwords, tokens and auth codes are redacted at write time. */
@Composable
fun DebugScreen(model: AppModel, onBack: () -> Unit, backLabel: String = "Vissza") {
    val ctx = LocalContext.current
    val entries by DebugLog.shared.entries.collectAsState()
    val expanded = remember { mutableStateListOf<String>() }
    var copied by remember { mutableStateOf(false) }
    fun exportText(): String {
        val s = model.status
        return "Kréta+ debug log — ${java.time.Instant.now()}\nSzinkron: ${s.label(model.now)}\nHiba: ${s.lastError ?: "nincs"}\n\n" + DebugLog.shared.exportText()
    }
    NotebookPage(PageKind.Plain) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(bottom = 110.dp)) {
            BackRow(onBack, backLabel)
            Column(Modifier.padding(start = K.contentX, end = 18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MarginNote("jelszavak és tokenek kitakarva", color = K.redPen)
                Text("Hibakereső", style = KFont.condensed(48.sp))
                val s = model.status
                Text(s.label(model.now), style = KFont.body(14.sp, K.paper, FontWeight.SemiBold))
                s.lastAttempt?.let { Text("Utolsó próbálkozás: ${KretaDate.dayLabel(it, weekday = false)} ${KretaDate.time(it)}", style = KFont.body(12.sp, K.pencil)) }
                s.lastError?.let { Text("Hiba: $it", style = KFont.body(12.sp, K.redPen)) }
                if (s.consecutiveFailures > 0) Text("Egymás utáni sikertelen szinkron: ${s.consecutiveFailures}", style = KFont.body(12.sp, K.redPen))
                Text("Fiók: ${model.currentAccount?.displayName ?: "–"} · ${model.currentAccount?.instituteCode ?: ""}", style = KFont.body(12.sp, K.pencil))
                Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlineButton(if (copied) "Kimásolva" else "Másolás") {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Kréta+ napló", exportText()))
                        copied = true
                    }
                    OutlineButton("Küldés", color = K.paper) {
                        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Kréta+ napló").putExtra(Intent.EXTRA_TEXT, exportText())
                        ctx.startActivity(Intent.createChooser(i, "Napló küldése"))
                    }
                    OutlineButton("Törlés", color = K.redPen) { DebugLog.shared.clear() }
                }
                MarginNote("${entries.size} bejegyzés")
            }
            for (e in entries.reversed()) {
                val key = e.id
                val open = key in expanded
                Column(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 3.dp).background(K.inkRaised)
                        .clickable { if (open) expanded.remove(key) else expanded.add(key) }.padding(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(e.kind.name.uppercase(), style = KFont.note(10.sp, kindColor(e.kind)), modifier = Modifier.padding(end = 6.dp, top = 2.dp))
                        Text(e.title, style = KFont.body(12.sp, K.paper, FontWeight.SemiBold), modifier = Modifier.weight(1f),
                            maxLines = if (open) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                        Text(KretaDate.time(e.date), style = KFont.body(11.sp, K.pencil))
                    }
                    if (open && e.detail.isNotEmpty()) {
                        SelectionContainer {
                            Text(e.detail, style = KFont.body(11.sp, K.paper.copy(alpha = 0.85f)).copy(fontFamily = FontFamily.Monospace), modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun kindColor(k: DebugEntry.Kind) = when (k) {
    DebugEntry.Kind.Warning -> K.redPen
    DebugEntry.Kind.Auth -> K.highlighter
    DebugEntry.Kind.Sync -> K.mint
    else -> K.pencil
}
