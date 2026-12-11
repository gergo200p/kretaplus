package hu.kretaplus.app.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val PenEasing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)

/** Hand-drawn ellipse (red-pen circle) that overshoots its start like a real pen stroke. */
fun penCirclePath(size: Size, seed: Int = 1, turns: Double = 1.1): Path {
    val p = Path()
    val cx = size.width / 2.0; val cy = size.height / 2.0; val rx = size.width / 2.0; val ry = size.height / 2.0
    val phase = (seed % 7) * 0.7 + 2.2
    val n = 90
    for (i in 0..n) {
        val f = i.toDouble() / n
        val t = f * PI * 2 * turns + phase
        val wob = 1 + 0.035 * sin(3 * t + seed) + 0.02 * sin(7 * t) + f * 0.07
        val x = (cx + rx * wob * cos(t)).toFloat(); val y = (cy + ry * wob * sin(t)).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    return p
}

/** Slightly wavy horizontal stroke (strike-through / underline). */
fun penLinePath(size: Size, seed: Int = 3, amplitude: Float = 1.6f): Path {
    val p = Path()
    val n = 24
    for (i in 0..n) {
        val f = i.toFloat() / n
        val x = size.width * f
        val y = size.height / 2 + amplitude * sin(f * 9 + seed) - f * 1.5f
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    return p
}

/** Hand-drawn arrow (comeback slide). */
fun penArrowPath(s: Size): Path = Path().apply {
    val ax = 0f; val ay = s.height * 0.9f
    val bx = s.width; val by = s.height * 0.08f
    moveTo(ax, ay)
    cubicTo(s.width * 0.35f, s.height * 1.15f, s.width * 0.55f, s.height * 0.15f, bx, by)
    moveTo(bx, by); lineTo(bx - s.width * 0.16f, by + s.height * 0.02f)
    moveTo(bx, by); lineTo(bx - s.width * 0.05f, by + s.height * 0.2f)
}

/** Draws the first `fraction` of a path (the SwiftUI `trim(from:to:)` equivalent). */
fun DrawScope.drawTrimmed(path: Path, fraction: Float, color: Color, width: Float, cap: StrokeCap = StrokeCap.Round) {
    if (fraction <= 0f) return
    val style = Stroke(width = width, cap = cap, join = StrokeJoin.Round)
    if (fraction >= 1f) { drawPath(path, color, style = style); return }
    val pm = PathMeasure(); pm.setPath(path, false)
    val dst = Path()
    pm.getSegment(0f, pm.length * fraction, dst, true)
    drawPath(dst, color, style = style)
}

/** 0 → 1 once on first composition (or immediately when motion is static). */
@Composable
fun rememberDrawOn(durationMs: Int = 550, delayMs: Int = 100, key: Any? = Unit): Float {
    val static = LocalStaticMotion.current
    val a = remember(key) { Animatable(if (static) 1f else 0f) }
    LaunchedEffect(key, static) {
        if (static) a.snapTo(1f) else a.animateTo(1f, tween(durationMs, delayMs, PenEasing))
    }
    return a.value
}

/** A grade written and circled in red pen. The stroke animates on first appearance. */
@Composable
fun CircledGrade(text: String, modifier: Modifier = Modifier, size: Dp = 34.dp, color: Color = K.redPen, seed: Int = 1, animate: Boolean = true) {
    val drawn = if (animate) rememberDrawOn(key = text + seed) else 1f
    Box(modifier.size(size * 1.25f).semantics { contentDescription = "Jegy: $text" }, contentAlignment = Alignment.Center) {
        Text(text, style = KFont.condensed((size.value).sp, color), maxLines = 1)
        Canvas(Modifier.matchParentSize()) {
            val pad = -size.toPx() * 0.08f
            val s = Size(this.size.width - 2 * pad, this.size.height - 2 * pad)
            val path = penCirclePath(s, seed)
            path.translate(Offset(pad, pad))
            drawTrimmed(path, drawn, color, maxOf(1.6.dp.toPx(), size.toPx() / 16))
        }
    }
}

/** Highlighter swipe behind content ("now"). */
@Composable
fun Modifier.highlighted(active: Boolean = true, color: Color = K.highlighter): Modifier {
    if (!active) return this
    val p = rememberDrawOn(500, 0, key = "hl")
    return this.drawBehind {
        rotate(-0.8f) {
            drawRect(color.copy(alpha = 0.85f), topLeft = Offset(-4.dp.toPx(), size.height * 0.22f),
                size = Size(size.width * p + 8.dp.toPx(), size.height * 0.62f))
        }
    }
}

/** Washi tape strip with torn zig-zag ends. */
@Composable
fun WashiTape(color: Color, modifier: Modifier = Modifier, width: Dp = 54.dp, angle: Float = -4f) {
    val shown = rememberDrawOn(220, 120, key = "tape")
    Canvas(modifier.width(width).size(width, 16.dp).graphicsLayer {
        rotationZ = angle; scaleX = shown; transformOrigin = TransformOrigin(0f, 0.5f)
    }) {
        val torn = tornEdges(size)
        clipPath(torn) {
            drawRect(color.copy(alpha = 0.82f))
            var x = -size.height
            while (x < size.width) {
                drawLine(Color.White.copy(alpha = 0.18f), Offset(x, size.height), Offset(x + size.height, 0f), 3.dp.toPx())
                x += 9.dp.toPx()
            }
        }
    }
}

private fun DrawScope.tornEdges(s: Size): Path = Path().apply {
    val teeth = 5
    val h = s.height / teeth
    val d = 3.dp.toPx(); val two = 2.dp.toPx()
    moveTo(two, 0f); lineTo(s.width - two, 0f)
    for (i in 0 until teeth) lineTo(s.width - (if (i % 2 == 0) 0f else d), h * i + h / 2)
    lineTo(s.width - two, s.height); lineTo(two, s.height)
    for (i in (0 until teeth).reversed()) lineTo(if (i % 2 == 0) 0f else d, h * i + h / 2)
    close()
}

/** Correction tape over the old teacher with the substitute written on top. */
@Composable
fun CorrectionTape(old: String, new: String, modifier: Modifier = Modifier) {
    val p = rememberDrawOn(300, 150, key = old + new)
    Box(modifier.semantics { contentDescription = "Helyettesítés: $new, $old helyett" }) {
        Text(old, style = KFont.body(14.sp, K.pencil), maxLines = 1)
        Box(Modifier.matchParentSizeIn(this).graphicsLayer { scaleX = p; transformOrigin = TransformOrigin(0f, 0.5f) }
            .drawBehind {
                drawRect(Color.Black.copy(alpha = 0.25f), topLeft = Offset(-3.dp.toPx(), 1.dp.toPx()), size = Size(size.width + 6.dp.toPx(), size.height))
                drawRect(K.tape, topLeft = Offset(-3.dp.toPx(), 0f), size = Size(size.width + 6.dp.toPx(), size.height))
            })
        Text(new, style = KFont.body(14.sp, K.ballpoint, FontWeight.SemiBold), maxLines = 1,
            modifier = Modifier.padding(start = 4.dp).graphicsLayer { alpha = p })
    }
}

/** matchParentSize for a child of [scope]. */
fun Modifier.matchParentSizeIn(scope: BoxScope): Modifier = with(scope) { this@matchParentSizeIn.matchParentSize() }

/** Hard print shadow: an offset copy of the shape, never blurred (DESIGN.md bans soft shadows). */
fun Modifier.hardShadow(shape: Shape = RoundedCornerShape(2.dp), dx: Dp = 0.dp, dy: Dp = 3.dp, alpha: Float = 0.35f): Modifier = drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    translate(dx.toPx(), dy.toPx()) {
        drawOutline(outline, Color.Black.copy(alpha = alpha))
    }
}

/** Paper slip: straight edges, print shadow, stable tilt, optional washi tape. Content sits on paper. */
@Composable
fun PaperSlip(
    id: String,
    modifier: Modifier = Modifier,
    tape: Color? = null,
    tilt: Float = 1.6f,
    fill: Color = K.paper,
    contentPadding: Dp = 14.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val static = LocalStaticMotion.current
    val placed = remember(id) { Animatable(if (static) 1f else 0f) }
    LaunchedEffect(id, static) { if (static) placed.snapTo(1f) else placed.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)) }
    val angle = slipAngle(id, tilt) * (2.5f - 1.5f * placed.value)
    Box(modifier.graphicsLayer { rotationZ = angle; translationY = (1 - placed.value) * -14.dp.toPx() }) {
        Box(
            Modifier.fillMaxWidth()
                .hardShadow()
                .clip(RoundedCornerShape(2.dp))
                .background(fill)
                .padding(contentPadding),
            content = content,
        )
        if (tape != null) WashiTape(tape, Modifier.align(Alignment.TopCenter).offset(y = (-8).dp))
    }
}

/** Die-cut sticker: white outline + hard shadow. */
@Composable
fun Sticker(color: Color, modifier: Modifier = Modifier, angle: Float = -6f, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier.rotate(angle).hardShadow(shape, 1.dp, 3.dp, 0.4f).clip(shape).background(color)
            .border(3.dp, Color.White, shape).padding(horizontal = 12.dp, vertical = 7.dp),
        content = content,
    )
}

/** Wavy red strike-through drawn over the content. */
fun Modifier.penStrike(active: Boolean, seed: Int = 3, color: Color = K.redPen): Modifier =
    if (!active) this else drawWithContent {
        drawContent()
        drawPath(penLinePath(size, seed), color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
    }
