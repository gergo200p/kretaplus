package hu.kretaplus.app.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.kretaplus.app.AppModel
import hu.kretaplus.app.Route
import hu.kretaplus.app.design.CircledGrade
import hu.kretaplus.app.design.EmptyNote
import hu.kretaplus.app.design.FitText
import hu.kretaplus.app.design.K
import hu.kretaplus.app.design.KFont
import hu.kretaplus.app.design.MarginNote
import hu.kretaplus.app.design.PageKind
import hu.kretaplus.app.design.PaperSlip
import hu.kretaplus.app.design.PenCheckbox
import hu.kretaplus.app.design.SectionHeader
import hu.kretaplus.app.design.SubjectPalette
import hu.kretaplus.app.design.WashiTape
import hu.kretaplus.app.design.gradeText
import hu.kretaplus.app.design.slipAngle
import hu.kretaplus.kit.AnnouncedTest
import hu.kretaplus.kit.Grade
import hu.kretaplus.kit.KretaDate
import hu.kretaplus.kit.RevisionPlanner
import hu.kretaplus.kit.Snapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.util.UUID

@Composable
fun TestsScreen(model: AppModel) {
    RefreshablePage(model) {
        val s = model.snapshot ?: return@RefreshablePage
        val now = model.now
        val today = KretaDate.startOfDay(now)
        val upcoming = s.tests.filter { it.date >= today }.sortedBy { it.date }
        val past = s.tests.filter { it.date < today }.sortedByDescending { it.date }.take(12)
        Column(Modifier.padding(start = K.contentX, end = 18.dp, top = 8.dp)) {
            MarginNote("radar · ${upcoming.size} közelgő", color = K.redPen)
            FitText("Számonkérés", KFont.condensed(56.sp), minScale = 0.6f)
        }
        if (upcoming.isEmpty()) EmptyNote("Nincs bejelentett számonkérés. Gyanús, de elfogadjuk.")
        RadarStrip(upcoming, now)
        Column(Modifier.padding(start = K.contentX, end = 28.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(26.dp)) {
            for (t in upcoming) Box(Modifier.clickable(role = Role.Button) { model.push(Route.TestDetail(t.id)) }) { NextTestSlip(t, now) }
        }
        if (past.isNotEmpty()) {
            SectionHeader("Már megvolt")
            for (t in past) PastTestRow(t, matchingGrade(t, s))
        }
        BottomSpace()
    }
}

private fun matchingGrade(t: AnnouncedTest, s: Snapshot): Grade? =
    s.grades.filter { it.subject.key == t.subject.key && it.date >= t.date && it.date <= KretaDate.addDays(14, t.date) }.minByOrNull { it.date }

/** A 21-day ruler; tests are dropped on it as subject-coloured pins, same-day tests stack upwards. */
@Composable
private fun RadarStrip(tests: List<AnnouncedTest>, now: Instant) {
    val days = 21
    BoxWithConstraints(Modifier.fillMaxWidth().height(64.dp).padding(top = 8.dp)) {
        val w = maxWidth - K.contentX - 18.dp
        Canvas(Modifier.fillMaxWidth().height(56.dp)) {
            val x0 = K.contentX.toPx(); val wp = w.toPx(); val base = 30.dp.toPx()
            drawLine(K.paper.copy(alpha = 0.4f), Offset(x0, base), Offset(x0 + wp, base), 1.dp.toPx())
            for (d in 0 until days) {
                val x = x0 + wp * d / (days - 1)
                val major = d % 7 == 0
                val hh = (if (major) 12 else 6).dp.toPx()
                drawLine(K.paper.copy(alpha = if (major) 0.6f else 0.25f), Offset(x, base - hh / 2), Offset(x, base + hh / 2), 1.dp.toPx())
            }
            val byDay = tests.groupBy { KretaDate.daysBetween(now, it.date) }.filterKeys { it in 0 until days }
            for ((d, list) in byDay) {
                val x = x0 + wp * d / (days - 1)
                list.forEachIndexed { i, t ->
                    val c = Offset(x, base - i * 12.dp.toPx())
                    drawCircle(SubjectPalette.color(t.subject.key), 7.dp.toPx(), c)
                    drawCircle(K.ink, 7.dp.toPx(), c, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                }
            }
        }
        for (d in listOf(0, 7, 14)) {
            Text(if (d == 0) "ma" else "+$d", style = KFont.body(10.sp, K.pencil),
                modifier = Modifier.offset(x = K.contentX + w * (d.toFloat() / (days - 1)) - 4.dp, y = 40.dp))
        }
    }
}

@Composable
private fun PastTestRow(t: AnnouncedTest, grade: Grade?) {
    Row(Modifier.fillMaxWidth().padding(end = 18.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(K.marginX - 4.dp), contentAlignment = Alignment.CenterEnd) {
            Text(KretaDate.dayLabel(t.date, weekday = false), style = KFont.body(11.sp, K.pencil), maxLines = 1)
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(4.dp, 30.dp).background(SubjectPalette.color(t.subject.key), RoundedCornerShape(1.dp)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.subject.name, style = KFont.body(14.sp, K.paper.copy(alpha = 0.8f), androidx.compose.ui.text.font.FontWeight.SemiBold))
            Text(t.topic.ifEmpty { t.mode }, style = KFont.body(12.sp, K.paper.copy(alpha = 0.5f)))
        }
        if (grade != null) CircledGrade(gradeText(grade), size = 24.dp, seed = grade.id.length, animate = false)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TestDetailScreen(model: AppModel, id: String) {
    val test = model.snapshot?.tests?.firstOrNull { it.id == id }
    DetailPage(onBack = { model.pop() }, kind = PageKind.Lined) {
        if (test == null) { EmptyNote("Ez a számonkérés már nincs a naplóban."); return@DetailPage }
        val now = model.now
        val color = SubjectPalette.color(test.subject.key)
        val days = KretaDate.daysBetween(now, test.date)
        val plan = RevisionPlanner.plan(test, now, model.snapshot?.tests ?: emptyList())
        Column(Modifier.padding(start = K.contentX, end = 18.dp, top = 4.dp)) {
            MarginNote(test.mode, color = K.redPen)
            FitText(test.subject.name, KFont.condensed(52.sp), minScale = 0.6f, maxLines = 2)
            if (test.topic.isNotEmpty()) Text(test.topic, style = KFont.semi(22.sp, color))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${maxOf(0, days)}", style = KFont.condensed(120.sp, K.highlighter))
                Text(if (days <= 0) "ma van" else "nap van hátra", style = KFont.semi(20.sp), modifier = Modifier.padding(bottom = 18.dp))
            }
            Text("${KretaDate.dayLabel(test.date)}${test.lessonNumber?.let { ", $it. óra" } ?: ""} · ${test.teacher}", style = KFont.body(14.sp, K.paper.copy(alpha = 0.7f)))
        }
        SectionHeader("Ismétlési terv", if (plan.isEmpty()) null else "${plan.sumOf { it.minutes }} perc")
        if (plan.isEmpty()) EmptyNote(if (days <= 0) "Ma már csak a mély levegő segít." else "Holnap lesz. Egy gyors átnézés belefér.")
        val haptics = LocalHapticFeedback.current
        val done = model.revisionDone
        for (session in plan) {
            val isDone = session.id in done
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Checkbox) {
                    if (!isDone) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    model.toggleRevision(session.id)
                }.padding(end = 18.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(Modifier.width(K.marginX - 4.dp), contentAlignment = Alignment.TopEnd) {
                    Text(KretaDate.dayLabel(session.day, weekday = false), style = KFont.body(11.sp, K.pencil), maxLines = 1)
                }
                Spacer(Modifier.width(12.dp))
                PenCheckbox(isDone)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(session.task, style = KFont.body(14.sp, K.paper.copy(alpha = if (isDone) 0.4f else 0.95f))
                        .copy(textDecoration = if (isDone) TextDecoration.LineThrough else null))
                    MarginNote("${session.minutes} perc", size = 10.sp)
                }
            }
        }
        SectionHeader("Jegyzet és fotók")
        NotesAndPhotos(model, test)
        BottomSpace()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotesAndPhotos(model: AppModel, test: AnnouncedTest) {
    val ctx = LocalContext.current
    val color = SubjectPalette.color(test.subject.key)
    var note by remember(test.id) { mutableStateOf(model.attachment(test.id).note) }
    val dir = remember { File(ctx.filesDir, "test-photos").apply { mkdirs() } }
    var images by remember(test.id) { mutableStateOf<List<Pair<String, ImageBitmap>>>(emptyList()) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(test.id, reload) {
        images = withContext(Dispatchers.IO) {
            model.attachment(test.id).photoFiles.mapNotNull { f -> loadThumb(File(dir, f))?.let { f to it } }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        var a = model.attachment(test.id)
        for (u in uris) {
            val name = "${test.id.filter { it.isLetterOrDigit() }}-${UUID.randomUUID().toString().take(8)}.jpg"
            runCatching { ctx.contentResolver.openInputStream(u)?.use { input -> File(dir, name).outputStream().use { input.copyTo(it) } } }
                .onSuccess { a = a.copy(photoFiles = a.photoFiles + name) }
        }
        model.setAttachment(a, test.id)
        reload++
    }
    PaperSlip("note-${test.id}", Modifier.padding(start = K.contentX, end = 24.dp), tape = color, tilt = 0.6f) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box {
                if (note.isEmpty()) Text("pl. a 4. feladattípus biztos lesz", style = KFont.body(15.sp, K.pencil))
                BasicTextField(note, { v -> note = v; model.setAttachment(model.attachment(test.id).copy(note = v), test.id) },
                    textStyle = KFont.body(15.sp, K.ink), cursorBrush = SolidColor(K.redPen), modifier = Modifier.fillMaxWidth(), minLines = 3)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for ((name, img) in images) {
                    Box(Modifier.rotate(slipAngle(name, 3f)).combinedClickable(onClick = {}, onLongClickLabel = "Törlés", onLongClick = {
                        val a = model.attachment(test.id)
                        File(dir, name).delete()
                        model.setAttachment(a.copy(photoFiles = a.photoFiles - name), test.id)
                        reload++
                    })) {
                        Image(img, null, Modifier.size(92.dp, 120.dp).clip(RoundedCornerShape(1.dp)), contentScale = ContentScale.Crop)
                        WashiTape(color, Modifier.align(Alignment.TopCenter).offset(y = (-6).dp), width = 40.dp)
                    }
                }
                Column(
                    Modifier.size(92.dp, 120.dp).border(1.5.dp, K.ink.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                        .clickable(role = Role.Button) { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text("+", style = KFont.condensed(30.sp, K.ink.copy(alpha = 0.7f)))
                    Text("Fotó a füzetből", style = KFont.body(11.sp, K.ink.copy(alpha = 0.7f)))
                }
            }
            if (images.isNotEmpty()) MarginNote("hosszan nyomva: törlés", color = K.ink.copy(alpha = 0.5f), size = 10.sp)
        }
    }
}

private fun loadThumb(f: File): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.path, bounds)
    var sample = 1
    while (bounds.outWidth / sample > 600) sample *= 2
    BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
}.getOrNull()
