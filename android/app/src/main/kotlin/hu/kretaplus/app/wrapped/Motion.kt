package hu.kretaplus.app.wrapped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import hu.kretaplus.app.design.FitText
import hu.kretaplus.app.design.LocalStaticMotion
import hu.kretaplus.app.design.PenEasing
import hu.kretaplus.app.design.drawTrimmed
import hu.kretaplus.kit.SeededRandom
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** 0 → 1 after [delayMs]; 1 immediately when motion is static. Optional haptic when it lands. */
@Composable
fun appear(delayMs: Int, spec: AnimationSpec<Float> = spring(dampingRatio = 0.62f, stiffness = 420f), haptic: Boolean = false): Float {
    val static = LocalStaticMotion.current
    val a = remember { Animatable(if (static) 1f else 0f) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(static) {
        if (static) { a.snapTo(1f); return@LaunchedEffect }
        kotlinx.coroutines.delay(delayMs.toLong())
        if (haptic) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        a.animateTo(1f, spec)
    }
    return a.value
}

/** Linear-ish progress used for count-ups and draw-ons. */
@Composable
fun progress(delayMs: Int, durationMs: Int, easing: androidx.compose.animation.core.Easing = FastOutSlowInEasing): Float =
    appear(delayMs, tween(durationMs, easing = easing))

/** A number that counts up from 0 to [target]. */
@Composable
fun CountUp(target: Int, style: TextStyle, modifier: Modifier = Modifier, delayMs: Int = 0, durationMs: Int = 1100, format: (Int) -> String = { "%,d".format(it).replace(',', ' ') }) {
    val p = progress(delayMs, durationMs)
    FitText(format((target * p).toInt().coerceAtMost(target)), style, modifier, minScale = 0.35f)
}

/** Lines that land one after another, sliding up (the kinetic headline). */
@Composable
fun KineticText(text: String, style: TextStyle, modifier: Modifier = Modifier, delayMs: Int = 0, staggerMs: Int = 140) {
    Column(modifier) {
        text.split("\n").forEachIndexed { i, line ->
            val p = appear(delayMs + i * staggerMs, spring(dampingRatio = 0.8f, stiffness = 300f))
            Text(line, style = style, modifier = Modifier.graphicsLayer { alpha = p.coerceIn(0f, 1f); translationY = (1 - p) * 28.dp.toPx() })
        }
    }
}

/** A pen stroke drawn on over time. */
@Composable
fun DrawOn(path: (Size) -> Path, color: Color, width: Float, modifier: Modifier, delayMs: Int = 0, durationMs: Int = 700) {
    val p = progress(delayMs, durationMs, PenEasing)
    Canvas(modifier) { drawTrimmed(path(size), p, color, width.dp.toPx()) }
}

/** Paper confetti burst for the personality reveal (frozen in the final scatter when static). */
@Composable
fun ConfettiBurst(colors: List<Color>, modifier: Modifier = Modifier.fillMaxSize()) {
    val t = progress(700, 1800, LinearEasing)
    val pieces = remember {
        val r = SeededRandom(99)
        List(46) { Triple(r.double(0.0, 2 * PI), r.double(0.25, 1.0), r.int(0, 1000)) }
    }
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height * 0.38f)
        val reach = min(size.width, size.height) * 0.75f
        pieces.forEachIndexed { i, (a, speed, seed) ->
            val d = (reach * speed * t).toFloat()
            val fall = (t * t * size.height * 0.25f)
            val pos = Offset(c.x + (cos(a) * d).toFloat(), c.y + (sin(a) * d).toFloat() + fall)
            rotate(seed + t * 540f, pos) {
                drawRect(colors[i % colors.size], topLeft = Offset(pos.x - 5.dp.toPx(), pos.y - 3.dp.toPx()), size = Size(10.dp.toPx(), 6.dp.toPx()), alpha = 1f - 0.4f * t)
            }
        }
    }
}
