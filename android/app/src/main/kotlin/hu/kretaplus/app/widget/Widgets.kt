package hu.kretaplus.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import hu.kretaplus.app.AppModel
import hu.kretaplus.app.KretaPlusApp
import hu.kretaplus.app.MainActivity
import hu.kretaplus.app.R
import hu.kretaplus.app.design.SubjectPalette
import hu.kretaplus.kit.AnnouncedTest
import hu.kretaplus.kit.Homework
import hu.kretaplus.kit.KretaDate
import hu.kretaplus.kit.Lesson
import hu.kretaplus.kit.Snapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

// Füzetmixtape tokens for RemoteViews. Widgets can't use custom fonts in text views, so the big
// display texts (headings, numbers, times) are drawn with the app's own condensed face into
// bitmaps; small body text stays live text in the system face.
private val Ink = Color(0xFF121110)
private val Paper = Color(0xFFF2EDE3)
private val Red = Color(0xFFE5322D)
private val Yellow = Color(0xFFF4E04D)
private fun c(color: Color) = ColorProvider(color)
private fun body(size: TextUnit, color: Color, bold: Boolean = false, strike: Boolean = false) =
    TextStyle(color = c(color), fontSize = size, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textDecoration = if (strike) TextDecoration.LineThrough else null)

/** Draws [text] (lines split on \n) with the app's display font; returns the bitmap and its size in dp. */
private fun displayBitmap(ctx: Context, text: String, sizeSp: Float, color: Color): Pair<Bitmap, DpSize> {
    val dm = ctx.resources.displayMetrics
    val tf = runCatching { ResourcesCompat.getFont(ctx, R.font.kreta_condensed_extrabold) }.getOrNull()
        ?: Typeface.create("sans-serif-condensed", Typeface.BOLD)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = tf
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, dm)
        this.color = color.toArgb()
    }
    val lines = text.split("\n")
    val fm = p.fontMetrics
    val lineH = (fm.descent - fm.ascent) * 0.9f
    val w = (lines.maxOf { p.measureText(it) } + 2f).toInt().coerceAtLeast(1)
    val h = (lineH * (lines.size - 1) + fm.descent - fm.ascent + 1f).toInt().coerceAtLeast(1)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    lines.forEachIndexed { i, l -> canvas.drawText(l, 0f, -fm.ascent + i * lineH, p) }
    return bmp to DpSize((w / dm.density).dp, (h / dm.density).dp)
}

/** A display-font text for widgets (an image with the text as its content description). */
@Composable
private fun DisplayText(text: String, sizeSp: Float, color: Color) {
    val (bmp, s) = displayBitmap(LocalContext.current, text, sizeSp, color)
    Image(ImageProvider(bmp), contentDescription = text, modifier = GlanceModifier.size(s.width, s.height))
}

/** Data the widgets read, straight from the app's cached snapshot. */
private data class WidgetData(val snapshot: Snapshot?, val now: Instant, val done: Set<String>)

/** Makes sure the shared model is loaded (the app process may have just started for the widget). */
private suspend fun ensureLoaded(ctx: Context) = withContext(Dispatchers.Main) {
    val model = KretaPlusApp.model(ctx)
    if (model.phase == AppModel.Phase.Loading) model.bootstrap()
}

/**
 * Read inside the widget's composition: the model's snapshot and the done-homework set are Compose
 * state, so a tick on the widget (or any sync) recomposes the running widget session with fresh data.
 */
@Composable
private fun widgetData(ctx: Context): WidgetData {
    val model = KretaPlusApp.model(ctx)
    Widgets.version.intValue // bumped by refresh(): re-reads the clock in a running session too
    return WidgetData(model.snapshot, Instant.now(), model.doneHomework)
}

object Widgets {
    val version = androidx.compose.runtime.mutableIntStateOf(0)

    suspend fun refresh(ctx: Context) {
        androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot { version.intValue++ }
        runCatching {
            TodayWidget().updateAll(ctx)
            NextTestWidget().updateAll(ctx)
            HomeworkWidget().updateAll(ctx)
        }
    }
}

// ——— Today ———

class TodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(120.dp, 120.dp), DpSize(260.dp, 120.dp), DpSize(260.dp, 260.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        ensureLoaded(context)
        provideContent { TodayContent(context, widgetData(context)) }
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = TodayWidget() }

@Composable
private fun TodayContent(ctx: Context, d: WidgetData) {
    val size = LocalSize.current
    val lessons = d.snapshot?.lessons ?: emptyList()
    val current = lessons.firstOrNull { !it.isCancelled && it.start <= d.now && d.now < it.end }
    val next = lessons.filter { !it.isCancelled && it.start > d.now }.minByOrNull { it.start }
    Row(
        GlanceModifier.fillMaxSize().background(Ink).padding(12.dp).cornerRadius(16.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Column(GlanceModifier.width(if (size.width >= 250.dp) 120.dp else size.width - 24.dp)) {
            SmallToday(ctx, d, current, next)
        }
        if (size.width >= 250.dp) {
            Spacer(GlanceModifier.width(12.dp))
            val day = current?.start ?: next?.start ?: d.now
            val todays = lessons.filter { KretaDate.isSameDay(it.start, day) }.sortedBy { it.start }
            Column(GlanceModifier.fillMaxWidth()) {
                Text(KretaDate.dayLabel(day).uppercase(), style = body(11.sp, Red, bold = true), maxLines = 1)
                Spacer(GlanceModifier.height(3.dp))
                todays.take(if (size.height >= 250.dp) 9 else 5).forEach { l -> LessonLine(l, l.id == current?.id) }
                if (size.height >= 250.dp) {
                    d.snapshot?.tests?.filter { it.date >= KretaDate.startOfDay(d.now) }?.minByOrNull { it.date }?.let { t ->
                        Spacer(GlanceModifier.height(6.dp))
                        Text("Következő számonkérés", style = body(11.sp, Yellow, bold = true))
                        Text("${t.subject.name} · ${KretaDate.dayLabel(t.date, false)}", style = body(13.sp, Paper, bold = true), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.SmallToday(ctx: Context, d: WidgetData, current: Lesson?, next: Lesson?) {
    when {
        current != null -> {
            Text("MOST · ${current.room}", style = body(11.sp, Yellow, bold = true), maxLines = 1)
            AndroidRemoteViews(countdown(ctx, current.end, d.now))
            SubjectChip(current)
            Spacer(GlanceModifier.defaultWeight())
            next?.let { Text("utána: ${it.displayName}", style = body(11.sp, Paper.copy(alpha = 0.7f)), maxLines = 1) }
        }
        next != null -> {
            val label = if (KretaDate.isSameDay(next.start, d.now)) "KÖVETKEZŐ" else KretaDate.dayLabel(next.start).uppercase()
            Text(label, style = body(11.sp, Yellow, bold = true), maxLines = 1)
            DisplayText(KretaDate.time(next.start), 42f, Paper)
            SubjectChip(next)
            Text(next.room, style = body(12.sp, Paper.copy(alpha = 0.7f)), maxLines = 1)
        }
        d.snapshot == null -> Text("Nyisd meg a Kréta+-t a belépéshez.", style = body(13.sp, Paper))
        else -> DisplayText("Mára\nennyi.", 36f, Paper)
    }
}

@Composable
private fun SubjectChip(l: Lesson) {
    val key = l.subject?.key ?: l.name
    Box(GlanceModifier.background(SubjectPalette.color(key)).padding(horizontal = 4.dp)) {
        Text(l.displayName, style = body(13.sp, SubjectPalette.onColor(key), bold = true), maxLines = 1)
    }
}

@Composable
private fun LessonLine(l: Lesson, isCurrent: Boolean) {
    Row(GlanceModifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(KretaDate.time(l.start), style = body(11.sp, Paper.copy(alpha = 0.5f)), modifier = GlanceModifier.width(34.dp), maxLines = 1)
        Box(GlanceModifier.width(3.dp).height(12.dp).background(SubjectPalette.color(l.subject?.key ?: l.name))) {}
        Spacer(GlanceModifier.width(6.dp))
        Text(l.displayName, style = body(12.sp, if (l.isCancelled) Red else Paper, bold = isCurrent, strike = l.isCancelled),
            modifier = GlanceModifier.defaultWeight(), maxLines = 1)
        Text(l.room, style = body(11.sp, Paper.copy(alpha = 0.5f)), maxLines = 1)
    }
}

/** A real ticking countdown (Chronometer), like the iOS `Text(timerInterval:)`. */
private fun countdown(ctx: Context, end: Instant, now: Instant): RemoteViews =
    RemoteViews(ctx.packageName, R.layout.widget_countdown).apply {
        val base = SystemClock.elapsedRealtime() + (end.toEpochMilli() - now.toEpochMilli())
        setChronometer(R.id.countdown, base, null, true)
        setChronometerCountDown(R.id.countdown, true)
    }

// ——— Next test ———

class NextTestWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Single
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        ensureLoaded(context)
        provideContent { NextTestContent(widgetData(context)) }
    }
}

class NextTestWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = NextTestWidget() }

@Composable
private fun NextTestContent(d: WidgetData) {
    val t: AnnouncedTest? = d.snapshot?.tests?.filter { it.date >= KretaDate.startOfDay(d.now) }?.minByOrNull { it.date }
    val days = t?.let { KretaDate.daysBetween(d.now, it.date) }
    Column(GlanceModifier.fillMaxSize().background(Yellow).padding(12.dp).cornerRadius(16.dp).clickable(actionStartActivity<MainActivity>())) {
        Text("DOLGOZAT", style = body(11.sp, Ink.copy(alpha = 0.6f), bold = true))
        DisplayText(when (days) { null -> "–"; 0 -> "MA"; else -> "$days" }, 58f, Red)
        if (days != null && days > 0) Text("nap múlva", style = body(11.sp, Ink, bold = true))
        Spacer(GlanceModifier.defaultWeight())
        Text(t?.subject?.name ?: "Semmi a láthatáron", style = body(14.sp, Ink, bold = true), maxLines = 1)
        t?.topic?.takeIf { it.isNotEmpty() }?.let { Text(it, style = body(11.sp, Ink.copy(alpha = 0.7f)), maxLines = 1) }
    }
}

// ——— Homework (interactive) ———

class HomeworkWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(260.dp, 120.dp), DpSize(260.dp, 260.dp)))
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        ensureLoaded(context)
        provideContent { HomeworkContent(widgetData(context)) }
    }
}

class HomeworkWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = HomeworkWidget() }

private val HomeworkIdKey = ActionParameters.Key<String>("homeworkId")

class ToggleHomeworkAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[HomeworkIdKey]
        android.util.Log.i("KretaPlus", "widget: homework tick ${id != null}")
        if (id == null) return
        withContext(Dispatchers.Main) {
            val model = KretaPlusApp.model(context)
            if (model.phase == AppModel.Phase.Loading) model.bootstrap()
            model.toggleHomework(id)
        }
        HomeworkWidget().update(context, glanceId)
    }
}

@Composable
private fun HomeworkContent(d: WidgetData) {
    val size = LocalSize.current
    val items: List<Homework> = (d.snapshot?.homework ?: emptyList()).filter { it.dueAt >= KretaDate.startOfDay(d.now) }.sortedBy { it.dueAt }
    Column(GlanceModifier.fillMaxSize().background(Paper).padding(12.dp).cornerRadius(16.dp)) {
        Row(GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>()), verticalAlignment = Alignment.CenterVertically) {
            Box(GlanceModifier.defaultWeight()) { DisplayText("Házi", 24f, Ink) }
            Text("${items.count { it.id !in d.done }} nyitott", style = body(11.sp, Red, bold = true))
        }
        Spacer(GlanceModifier.height(4.dp))
        if (items.isEmpty()) Text("Nincs házi. Gyanús, de elfogadjuk.", style = body(12.sp, Ink.copy(alpha = 0.7f)))
        items.take(if (size.height >= 250.dp) 7 else 3).forEach { h ->
            val done = h.id in d.done
            Row(
                GlanceModifier.fillMaxWidth().padding(vertical = 3.dp)
                    .clickable(actionRunCallback<ToggleHomeworkAction>(actionParametersOf(HomeworkIdKey to h.id))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(GlanceModifier.size(16.dp).background(if (done) Red else Ink).padding(2.dp)) {
                    if (!done) Box(GlanceModifier.fillMaxSize().background(Paper)) {}
                }
                Spacer(GlanceModifier.width(8.dp))
                Column(GlanceModifier.defaultWeight()) {
                    Text("${h.subject.name} · ${KretaDate.dayLabel(h.dueAt, false)}", style = body(11.sp, Ink.copy(alpha = 0.75f), bold = true), maxLines = 1)
                    Text(h.text, style = body(12.sp, Ink.copy(alpha = if (done) 0.4f else 1f), strike = done), maxLines = 1)
                }
            }
        }
    }
}

