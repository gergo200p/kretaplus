package hu.kretaplus.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.kretaplus.app.AppModel
import hu.kretaplus.app.Route
import hu.kretaplus.app.design.EmptyNote
import hu.kretaplus.app.design.K
import hu.kretaplus.app.design.KFont
import hu.kretaplus.app.design.MarginNote
import hu.kretaplus.app.design.OutlineButton
import hu.kretaplus.app.design.PageKind
import hu.kretaplus.app.design.PaperSlip
import hu.kretaplus.app.design.PenCheckbox
import hu.kretaplus.app.design.SectionHeader
import hu.kretaplus.app.design.SubjectPalette
import hu.kretaplus.app.design.SubjectTag
import hu.kretaplus.kit.Absence
import hu.kretaplus.kit.AbsenceKind
import hu.kretaplus.kit.BreakCountdown
import hu.kretaplus.kit.Homework
import hu.kretaplus.kit.Justification
import hu.kretaplus.kit.KretaDate
import hu.kretaplus.kit.Message
import hu.kretaplus.kit.Snapshot
import java.time.Instant

enum class InboxSection(val label: String) { Homework("Házi"), Absences("Hiányzás"), Messages("Üzenetek"), Notes("Feljegyzés") }

@Composable
fun InboxScreen(model: AppModel, initial: InboxSection = InboxSection.Homework) {
    var section by rememberSaveable { mutableStateOf(initial) }
    RefreshablePage(model, PageKind.Lined) {
        Column(Modifier.padding(start = K.contentX, top = 8.dp)) {
            MarginNote("füzet", color = K.redPen)
            Text(section.label, style = KFont.condensed(56.sp))
        }
        SegmentedTabs(section) { section = it }
        val s = model.snapshot ?: return@RefreshablePage
        when (section) {
            InboxSection.Homework -> HomeworkList(model, s)
            InboxSection.Absences -> AbsencesOverview(model, s)
            InboxSection.Messages -> MessagesList(model, s)
            InboxSection.Notes -> NotesList(s)
        }
        BottomSpace()
    }
}

/** Index tabs cut into the page edge: the selected one is paper, the rest are outlines. */
@Composable
private fun SegmentedTabs(selected: InboxSection, onSelect: (InboxSection) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = K.contentX, end = 18.dp, top = 10.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (s in InboxSection.entries) {
            val on = s == selected
            val shape = RoundedCornerShape(2.dp)
            Box(
                Modifier.weight(1f).clip(shape).background(if (on) K.paper else Color.Transparent)
                    .border(1.dp, if (on) K.paper else K.pencil.copy(alpha = 0.5f), shape)
                    .clickable(role = Role.Tab) { onSelect(s) }.padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(s.label, style = KFont.body(13.sp, if (on) K.ink else K.paper.copy(alpha = 0.8f), FontWeight.SemiBold), maxLines = 1) }
        }
    }
}

// Homework

@Composable
private fun HomeworkList(model: AppModel, s: Snapshot) {
    var showDone by rememberSaveable { mutableStateOf(false) }
    val today = KretaDate.startOfDay(model.now)
    val done = model.doneHomework
    val open = s.homework.filter { it.dueAt >= today }.sortedBy { it.dueAt }
    val visible = if (showDone) open else open.filter { it.id !in done }
    Row(Modifier.padding(start = K.contentX, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlineButton(if (showDone) "Kész is: be" else "Kész is: ki", color = K.pencil) { showDone = !showDone }
    }
    if (visible.isEmpty()) EmptyNote(if (open.isEmpty()) "Nincs házi. Gyanús, de elfogadjuk." else "Minden kész. Mehet a Netflix.")
    val groups = visible.groupBy { KretaDate.startOfDay(it.dueAt) }.toSortedMap()
    for ((day, items) in groups) {
        SectionHeader(dueLabel(day, today), "${items.size} db")
        for (h in items) HomeworkRow(model, h, h.id in done)
    }
}

private fun dueLabel(d: Instant, today: Instant) = when (KretaDate.daysBetween(today, d)) {
    0 -> "Mára"
    1 -> "Holnapra"
    else -> KretaDate.dayLabel(d).replaceFirstChar { it.uppercase() }
}

@Composable
private fun HomeworkRow(model: AppModel, hw: Homework, done: Boolean) {
    val haptics = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().padding(end = 18.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.width(K.marginX).height(30.dp).clickable(role = Role.Checkbox, onClickLabel = if (done) "Kész, visszavonás" else "Megjelölés készként") {
                if (!done) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                model.toggleHomework(hw.id)
            },
            contentAlignment = Alignment.Center,
        ) { PenCheckbox(done) }
        Spacer(Modifier.width(K.contentX - K.marginX - 4.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SubjectTag(hw.subject.name, hw.subject.key)
            Text(hw.text, style = KFont.body(16.sp, K.paper.copy(alpha = if (done) 0.4f else 0.95f)).copy(textDecoration = if (done) TextDecoration.LineThrough else null))
            Text(hw.teacher, style = KFont.body(12.sp, K.pencil))
        }
    }
}

// Absences

@Composable
private fun AbsencesOverview(model: AppModel, s: Snapshot) {
    val (from, to) = BreakCountdown.schoolYear(model.now)
    val list = s.absences.filter { it.date >= from && it.date <= to }
    val missed = list.filter { it.kind == AbsenceKind.Absence }
    val lates = list.filter { it.kind == AbsenceKind.Late }
    val pending = missed.count { it.justification == Justification.Pending }
    val unjust = missed.count { it.justification == Justification.Unjustified }
    val bySubject = missed.mapNotNull { it.subject }.groupBy { it.key }.map { it.value[0] to it.value.size }.sortedByDescending { it.second }
    Row(Modifier.padding(start = K.contentX), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("${missed.size}", style = KFont.condensed(110.sp))
        Column(Modifier.padding(bottom = 18.dp)) {
            Text("hiányzott óra", style = KFont.semi(20.sp))
            MarginNote("ebben a tanévben")
        }
    }
    Row(Modifier.padding(start = K.contentX, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stat("${missed.size - pending - unjust}", "igazolt", K.mint)
        Stat("$pending", "igazolandó", K.highlighter)
        Stat("$unjust", "igazolatlan", K.redPen)
        Stat("${lates.size}", "késés", K.paper)
    }
    if (pending > 0) {
        Text("$pending óra még igazolásra vár. Szólj otthon, mielőtt igazolatlan lesz belőle.", style = KFont.body(13.sp, K.highlighter, FontWeight.SemiBold),
            modifier = Modifier.padding(start = K.contentX, end = 24.dp))
    }
    if (bySubject.isNotEmpty()) {
        SectionHeader("Tárgyanként")
        val maxN = bySubject[0].second.coerceAtLeast(1)
        for ((subj, n) in bySubject.take(8)) {
            Row(Modifier.padding(start = K.contentX, top = 3.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(subj.name, style = KFont.body(14.sp), modifier = Modifier.width(150.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.size((140f * n / maxN).dp, 12.dp).background(SubjectPalette.color(subj.key)))
                Text("$n", style = KFont.body(12.sp, K.pencil))
            }
        }
    }
    SectionHeader("Napló")
    val days = list.groupBy { KretaDate.startOfDay(it.date) }.toSortedMap(compareByDescending<Instant> { it })
    if (days.isEmpty()) EmptyNote("Egyetlen hiányzás sem. Ennyi erővel bérelhetnél padot.")
    for ((day, items) in days.entries.take(30)) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.width(K.marginX - 4.dp), contentAlignment = Alignment.TopEnd) {
                Text(KretaDate.dayLabel(day, weekday = false), style = KFont.body(11.sp, K.pencil), maxLines = 1)
            }
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                for (a in items.sortedBy { it.lessonNumber ?: 0 }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(7.dp).background(justColor(a), CircleShape))
                        Text("${a.lessonNumber?.let { "$it. " } ?: ""}${a.subject?.name ?: "óra"}", style = KFont.body(14.sp, K.paper.copy(alpha = 0.9f)))
                        if (a.kind == AbsenceKind.Late) MarginNote("késés ${a.minutesLate ?: 0} p", color = K.highlighter, size = 10.sp)
                    }
                }
            }
        }
    }
}

private fun justColor(a: Absence) = when (a.justification) {
    Justification.Justified -> K.mint
    Justification.Pending -> K.highlighter
    Justification.Unjustified -> K.redPen
}

@Composable
private fun Stat(n: String, label: String, c: Color) {
    Column {
        Text(n, style = KFont.condensed(30.sp, c))
        MarginNote(label, size = 10.sp)
    }
}

// Messages

@Composable
private fun MessagesList(model: AppModel, s: Snapshot) {
    if (s.messages.isEmpty()) EmptyNote("Üres a postaláda. A tanárok most pihennek.")
    for (m in s.messages) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { model.push(Route.MessageDetail(m.id)) }.padding(end = 18.dp, top = 10.dp, bottom = 10.dp)) {
            Box(Modifier.width(K.contentX - 4.dp).padding(top = 6.dp), contentAlignment = Alignment.TopCenter) {
                if (!m.isRead) Box(Modifier.size(9.dp).background(K.redPen, CircleShape))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row {
                    Text(m.sender, style = KFont.body(14.sp, K.paper, if (m.isRead) FontWeight.Normal else FontWeight.Bold), modifier = Modifier.weight(1f), maxLines = 1)
                    Text(KretaDate.relativePast(m.sentAt, model.now), style = KFont.body(12.sp, K.pencil))
                }
                Text(m.subject, style = KFont.body(16.sp, K.paper.copy(alpha = 0.9f), if (m.isRead) FontWeight.Normal else FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (m.attachmentNames.isNotEmpty()) Text("+ ${m.attachmentNames.size} melléklet", style = KFont.body(12.sp, K.pencil))
            }
        }
    }
}

@Composable
fun MessageDetailScreen(model: AppModel, id: String) {
    val base = model.snapshot?.messages?.firstOrNull { it.id == id }
    var full by remember(id) { mutableStateOf<Message?>(null) }
    LaunchedEffect(id) { if (base != null) full = model.loadMessage(base) }
    DetailPage(onBack = { model.pop() }, kind = PageKind.Lined) {
        val m = full ?: base
        if (m == null) { EmptyNote("Ez az üzenet már nincs meg."); return@DetailPage }
        Column(Modifier.padding(start = K.contentX, end = 24.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MarginNote("${m.sender}${m.senderTitle?.let { " · $it" } ?: ""}", color = K.redPen)
            Text(m.subject, style = KFont.display(30.sp))
            Text("${KretaDate.dayLabel(m.sentAt)} ${KretaDate.time(m.sentAt)}", style = KFont.body(12.sp, K.pencil))
            val body = m.body
            if (body != null) {
                PaperSlip("msg-${m.id}", Modifier.padding(top = 10.dp), tape = K.highlighter, tilt = 0.5f) {
                    SelectionContainer { Text(body, style = KFont.body(16.sp, K.ink)) }
                }
            } else {
                Text("Betöltés…", style = KFont.body(14.sp, K.pencil))
            }
            for (a in m.attachmentNames) Text("Melléklet: $a", style = KFont.body(12.sp, K.pencil))
        }
    }
}

// Notes

@Composable
private fun NotesList(s: Snapshot) {
    if (s.notes.isEmpty()) EmptyNote("Nincs feljegyzés. Se dicséret, se intő — a tökéletes egyensúly.")
    Column(Modifier.padding(start = K.contentX, end = 28.dp, top = 14.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        for (n in s.notes) {
            PaperSlip(n.id, tape = if (n.kind.lowercase().contains("dics")) K.mint else K.redPen) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MarginNote(n.kind, color = K.redPen, size = 10.sp)
                    Text(n.title, style = KFont.semi(19.sp, K.ink))
                    Text(n.body, style = KFont.body(14.sp, K.ink.copy(alpha = 0.85f)))
                    Text("${n.teacher} · ${KretaDate.dayLabel(n.date, weekday = false)}", style = KFont.body(12.sp, K.ink.copy(alpha = 0.55f)))
                }
            }
        }
    }
}
