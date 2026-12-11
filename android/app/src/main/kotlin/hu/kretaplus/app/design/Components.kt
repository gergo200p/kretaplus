package hu.kretaplus.app.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.kretaplus.kit.Grade
import hu.kretaplus.kit.SyncStatus
import java.time.Instant

/** One-line text that shrinks to fit (SwiftUI `minimumScaleFactor`). */
@Composable
fun FitText(text: String, style: TextStyle, modifier: Modifier = Modifier, minScale: Float = 0.5f, maxLines: Int = 1) {
    val max = style.fontSize
    BasicText(
        text, modifier, style = style, maxLines = maxLines, softWrap = maxLines > 1,
        autoSize = TextAutoSize.StepBased(minFontSize = max * minScale, maxFontSize = max, stepSize = 1.sp),
    )
}

/** Section header written next to the margin, optional margin note on the right. */
@Composable
fun SectionHeader(title: String, trailing: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = K.contentX, end = 20.dp, top = 22.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(title, style = KFont.semi(22.sp), modifier = Modifier.weight(1f).semantics { heading() }, maxLines = 2)
        if (trailing != null) MarginNote(trailing, Modifier.padding(start = 8.dp, bottom = 3.dp), maxLines = 1)
    }
}

/** Screen masthead: margin note + huge condensed title, top-left. */
@Composable
fun PageTitle(title: String, note: String?, noteColor: Color = K.redPen, size: TextUnit = 56.sp, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = K.contentX, end = 18.dp, top = 8.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            if (note != null) MarginNote(note, color = noteColor)
            FitText(title, KFont.condensed(size), Modifier.semantics { heading() }, minScale = 0.6f)
        }
        trailing?.invoke()
    }
}

/** Sync status sticker: "Szinkron: 12 perce" on highlighter, or a red warning. */
@Composable
fun SyncBadge(status: SyncStatus, syncing: Boolean, isDemo: Boolean, now: Instant, onTap: () -> Unit) {
    val health = status.health(now)
    val bad = health == SyncStatus.Health.Failing || health == SyncStatus.Health.Stale
    val bg = if (bad && !isDemo) K.redPen else K.highlighter
    val fg = if (bad && !isDemo) K.paper else K.ink
    val label = when {
        syncing -> "Szinkron…"
        isDemo -> "Demó mód"
        health == SyncStatus.Health.Fresh -> status.label(now)
        health == SyncStatus.Health.Stale -> "Régi adat · ${status.label(now)}"
        health == SyncStatus.Health.Failing -> "Nem sikerült frissíteni"
        else -> "Még nem volt szinkron"
    }
    val shape = RoundedCornerShape(3.dp)
    Box(
        Modifier.rotate(-2f).hardShadow(shape, dy = 2.dp, alpha = 0.4f).clip(shape).background(bg)
            .clickable(role = Role.Button, onClickLabel = "Részletek a hibakereső naplóban", onClick = onTap)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(label, style = KFont.body(12.sp, fg, FontWeight.SemiBold), maxLines = 1)
    }
}

/** Subject colour bar + name, used in rows. */
@Composable
fun SubjectTag(name: String, key: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(4.dp, 14.dp).background(SubjectPalette.color(key), RoundedCornerShape(1.dp)))
        MarginNote(name, size = 11.sp, maxLines = 1)
    }
}

/** Empty state in the student's voice. */
@Composable
fun EmptyNote(text: String, modifier: Modifier = Modifier) {
    Text(text, style = KFont.semi(20.sp, K.paper.copy(alpha = 0.75f)),
        modifier = modifier.fillMaxWidth().padding(start = K.contentX, end = 40.dp, top = 24.dp, bottom = 24.dp))
}

fun gradeText(g: Grade): String = g.value?.toString() ?: g.textValue.take(3)

fun averageColor(a: Double?): Color = when {
    a == null -> K.pencil
    a < 2 -> K.redPen
    a >= 4.5 -> K.highlighter
    else -> K.paper
}

/** Pen-drawn checkbox: an empty square, ticked with a red stroke. */
@Composable
fun PenCheckbox(done: Boolean, modifier: Modifier = Modifier, boxColor: Color = K.paper.copy(alpha = 0.6f)) {
    Canvas(modifier.size(22.dp)) {
        val s = size.width
        drawRect(boxColor, style = Stroke(1.5.dp.toPx()))
        if (done) {
            val p = Path().apply { moveTo(s * 0.14f, s * 0.55f); lineTo(s * 0.41f, s * 0.86f); lineTo(s * 1.09f, -s * 0.09f) }
            drawPath(p, K.redPen, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Foil cover for scratch-to-reveal. */
@Composable
fun FoilCover(hint: String, color: Color, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(color)
            var x = -size.height
            while (x < size.width) {
                drawLine(Color.White.copy(alpha = 0.12f), Offset(x, size.height), Offset(x + size.height, 0f), 1.dp.toPx())
                x += 5.dp.toPx()
            }
        }
        MarginNote(hint, color = K.ink.copy(alpha = 0.7f), size = 11.sp, maxLines = 1)
    }
}

/**
 * Scratch-off: the cover is erased under the finger; past ~45% (or on a tap) it reveals.
 * The erasing happens in an offscreen layer so only the cover becomes transparent.
 */
@Composable
fun ScratchReveal(
    modifier: Modifier = Modifier,
    lineWidth: Dp = 30.dp,
    onReveal: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
    cover: @Composable BoxScope.() -> Unit,
) {
    val strokes = remember { mutableStateListOf<Path>() }
    var version by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }
    val touched = remember { HashSet<Int>() }
    val grid = 8
    Box(modifier.semantics { contentDescription = "Rejtett jegy — koppints vagy kaparj a felfedéshez" }) {
        content()
        if (!done) {
            Box(
                Modifier.matchParentSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .pointerInput(Unit) {
                        detectTapGestures { done = true; onReveal() }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { o -> strokes.add(Path().apply { moveTo(o.x, o.y) }); version++ },
                            onDrag = { change, _ ->
                                val pos = change.position
                                strokes.lastOrNull()?.lineTo(pos.x, pos.y); version++
                                val cx = (pos.x / size.width * grid).toInt().coerceIn(0, grid - 1)
                                val cy = (pos.y / size.height * grid).toInt().coerceIn(0, grid - 1)
                                touched.add(cy * grid + cx)
                                if (touched.size > grid * grid * 0.45 && !done) { done = true; onReveal() }
                            },
                        )
                    },
            ) {
                cover()
                Canvas(Modifier.matchParentSize()) {
                    if (version < 0) return@Canvas
                    for (p in strokes) drawPath(p, Color.Black, style = Stroke(lineWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = BlendMode.Clear)
                }
            }
        }
    }
}

/** Hand-drawn tab glyphs (no icon font: everything on the page is pen and paper). */
enum class Glyph { Sun, Pencil, Scope, Tray, Dots, Back, Close, Share, Play, Arrow }

@Composable
fun PenGlyph(glyph: Glyph, color: Color, modifier: Modifier = Modifier.size(24.dp)) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val st = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (glyph) {
            Glyph.Sun -> {
                drawArc(color, 180f, 180f, false, topLeft = Offset(w * 0.22f, h * 0.36f), size = androidx.compose.ui.geometry.Size(w * 0.56f, h * 0.56f), style = st)
                drawLine(color, Offset(w * 0.06f, h * 0.66f), Offset(w * 0.94f, h * 0.66f), st.width, StrokeCap.Round)
                for (a in listOf(-60.0, -90.0, -120.0)) {
                    val r = Math.toRadians(a); val cx = w / 2; val cy = h * 0.64f
                    drawLine(color, Offset(cx + (w * 0.38f * Math.cos(r)).toFloat(), cy + (h * 0.38f * Math.sin(r)).toFloat()),
                        Offset(cx + (w * 0.5f * Math.cos(r)).toFloat(), cy + (h * 0.5f * Math.sin(r)).toFloat()), st.width, StrokeCap.Round)
                }
                drawLine(color, Offset(w * 0.25f, h * 0.84f), Offset(w * 0.75f, h * 0.84f), st.width, StrokeCap.Round)
            }
            Glyph.Pencil -> {
                val p = Path().apply { moveTo(w * 0.18f, h * 0.82f); lineTo(w * 0.24f, h * 0.6f); lineTo(w * 0.7f, h * 0.14f); lineTo(w * 0.86f, h * 0.3f); lineTo(w * 0.4f, h * 0.76f); close() }
                drawPath(p, color, style = st)
                drawLine(color, Offset(w * 0.6f, h * 0.24f), Offset(w * 0.76f, h * 0.4f), st.width)
            }
            Glyph.Scope -> {
                drawCircle(color, w * 0.36f, style = st); drawCircle(color, w * 0.16f, style = st)
                drawLine(color, Offset(w / 2, 0f), Offset(w / 2, h * 0.26f), st.width, StrokeCap.Round)
                drawLine(color, Offset(w / 2, h * 0.74f), Offset(w / 2, h), st.width, StrokeCap.Round)
                drawLine(color, Offset(0f, h / 2), Offset(w * 0.26f, h / 2), st.width, StrokeCap.Round)
                drawLine(color, Offset(w * 0.74f, h / 2), Offset(w, h / 2), st.width, StrokeCap.Round)
            }
            Glyph.Tray -> {
                val p = Path().apply { moveTo(w * 0.1f, h * 0.55f); lineTo(w * 0.1f, h * 0.85f); lineTo(w * 0.9f, h * 0.85f); lineTo(w * 0.9f, h * 0.55f) }
                drawPath(p, color, style = st)
                drawLine(color, Offset(w * 0.1f, h * 0.55f), Offset(w * 0.35f, h * 0.55f), st.width)
                drawLine(color, Offset(w * 0.65f, h * 0.55f), Offset(w * 0.9f, h * 0.55f), st.width)
                drawLine(color, Offset(w * 0.35f, h * 0.55f), Offset(w * 0.4f, h * 0.68f), st.width)
                drawLine(color, Offset(w * 0.4f, h * 0.68f), Offset(w * 0.6f, h * 0.68f), st.width)
                drawLine(color, Offset(w * 0.6f, h * 0.68f), Offset(w * 0.65f, h * 0.55f), st.width)
                drawLine(color, Offset(w * 0.25f, h * 0.18f), Offset(w * 0.75f, h * 0.18f), st.width, StrokeCap.Round)
                drawLine(color, Offset(w * 0.2f, h * 0.36f), Offset(w * 0.8f, h * 0.36f), st.width, StrokeCap.Round)
            }
            Glyph.Dots -> for (i in 0..2) drawCircle(color, w * 0.08f, Offset(w * (0.2f + 0.3f * i), h / 2))
            Glyph.Back -> drawPath(Path().apply { moveTo(w * 0.62f, h * 0.18f); lineTo(w * 0.3f, h * 0.5f); lineTo(w * 0.62f, h * 0.82f) }, color, style = st)
            Glyph.Close -> {
                drawLine(color, Offset(w * 0.22f, h * 0.22f), Offset(w * 0.78f, h * 0.78f), st.width, StrokeCap.Round)
                drawLine(color, Offset(w * 0.78f, h * 0.22f), Offset(w * 0.22f, h * 0.78f), st.width, StrokeCap.Round)
            }
            Glyph.Share -> {
                drawPath(Path().apply { moveTo(w * 0.3f, h * 0.42f); lineTo(w * 0.2f, h * 0.42f); lineTo(w * 0.2f, h * 0.9f); lineTo(w * 0.8f, h * 0.9f); lineTo(w * 0.8f, h * 0.42f); lineTo(w * 0.7f, h * 0.42f) }, color, style = st)
                drawLine(color, Offset(w / 2, h * 0.08f), Offset(w / 2, h * 0.62f), st.width, StrokeCap.Round)
                drawPath(Path().apply { moveTo(w * 0.32f, h * 0.26f); lineTo(w / 2, h * 0.08f); lineTo(w * 0.68f, h * 0.26f) }, color, style = st)
            }
            Glyph.Play -> drawPath(Path().apply { moveTo(w * 0.28f, h * 0.18f); lineTo(w * 0.82f, h * 0.5f); lineTo(w * 0.28f, h * 0.82f); close() }, color)
            Glyph.Arrow -> {
                drawLine(color, Offset(w * 0.12f, h / 2), Offset(w * 0.86f, h / 2), st.width * 1.6f, StrokeCap.Round)
                drawPath(Path().apply { moveTo(w * 0.56f, h * 0.2f); lineTo(w * 0.88f, h / 2); lineTo(w * 0.56f, h * 0.8f) }, color, style = Stroke(st.width * 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** Primary button: highlighter slab with a hard shadow. */
@Composable
fun SlabButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = K.highlighter, onClick: () -> Unit) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier.fillMaxWidth().hardShadow(shape, dy = 3.dp, alpha = 0.5f).clip(shape).background(if (enabled) color else color.copy(alpha = 0.4f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = KFont.body(16.sp, K.ink, FontWeight.Bold)) }
}

/** Small outlined button used for secondary actions. */
@Composable
fun OutlineButton(text: String, modifier: Modifier = Modifier, color: Color = K.highlighter, onClick: () -> Unit) {
    val shape = RoundedCornerShape(3.dp)
    Text(
        text, style = KFont.body(13.sp, color, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = modifier.clip(shape).border(1.5.dp, color, shape).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun HSpace(w: Dp) = Spacer(Modifier.width(w))
