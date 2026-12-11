package hu.kretaplus.app.wrapped

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.kretaplus.app.Export
import hu.kretaplus.app.design.Glyph
import hu.kretaplus.app.design.KFont
import hu.kretaplus.app.design.LocalStaticMotion
import hu.kretaplus.app.design.PenGlyph
import hu.kretaplus.app.design.grain
import hu.kretaplus.kit.WrappedCopy
import hu.kretaplus.kit.WrappedReport
import hu.kretaplus.kit.WrappedSlideKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** 1080×1920 (9:16) story image: the slide centred on its own background colour, as on iOS. */
private fun storyFrame(shot: Bitmap, bg: Int): Bitmap {
    val src = if (shot.config == Bitmap.Config.HARDWARE) shot.copy(Bitmap.Config.ARGB_8888, false) else shot
    val out = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(out)
    c.drawColor(bg)
    val scale = minOf(1080f / src.width, 1920f / src.height)
    val w = src.width * scale; val h = src.height * scale
    c.drawBitmap(src, null, android.graphics.RectF((1080 - w) / 2, (1920 - h) / 2, (1080 + w) / 2, (1920 + h) / 2),
        android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
    return out
}

private fun durationMs(kind: WrappedSlideKind): Int = when (kind) {
    WrappedSlideKind.Intro, WrappedSlideKind.Personality -> 9000
    WrappedSlideKind.Summary -> 30000
    WrappedSlideKind.HellWeek, WrappedSlideKind.Streak, WrappedSlideKind.Grades -> 8000
    else -> 7000
}

/**
 * Full-screen story: segmented progress, tap left third = back, elsewhere = next,
 * hold = pause, swipe down = close. Each slide can be shared as a PNG.
 */
@Composable
fun WrappedStory(report: WrappedReport, startIndex: Int, autoplay: Boolean, onClose: () -> Unit) {
    val slides = remember(report) { WrappedCopy.slides(report) }
    val static = LocalStaticMotion.current
    var index by remember(report) { mutableIntStateOf(startIndex.coerceIn(0, slides.lastIndex)) }
    var paused by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val layer = rememberGraphicsLayer()
    var dragY by remember { mutableFloatStateOf(0f) }

    fun go(to: Int) {
        if (to < 0) { scope.launch { progress.snapTo(0f) }; return }
        if (to > slides.lastIndex) { onClose(); return }
        index = to
    }

    BackHandler { onClose() }

    // Status bar icons follow the slide: dark icons on the light slides (paper, yellow, mint, pink).
    val view = LocalView.current
    val lightSlide = palette(slides[index].kind, report.archetype).bg.luminance() > 0.45f
    DisposableEffect(lightSlide) {
        val window = (view.context as? android.app.Activity)?.window
        val ctl = window?.let { WindowCompat.getInsetsController(it, view) }
        ctl?.isAppearanceLightStatusBars = lightSlide
        ctl?.isAppearanceLightNavigationBars = lightSlide
        onDispose { ctl?.isAppearanceLightStatusBars = false; ctl?.isAppearanceLightNavigationBars = false }
    }

    LaunchedEffect(index) { progress.snapTo(if (static || !autoplay) 0.35f else 0f) }
    LaunchedEffect(index, paused, autoplay, static) {
        if (!autoplay || static || paused) return@LaunchedEffect
        val total = durationMs(slides[index].kind)
        val remaining = ((1f - progress.value) * total).toInt().coerceAtLeast(1)
        progress.animateTo(1f, tween(remaining, easing = LinearEasing))
        if (index < slides.lastIndex) index += 1
    }

    val slide = slides[index]
    val pal = palette(slide.kind, report.archetype)

    Box(
        Modifier.fillMaxSize().background(pal.bg)
            .pointerInput(slides.size) {
                detectTapGestures(
                    onPress = {
                        paused = true
                        tryAwaitRelease()
                        paused = false
                    },
                    onTap = { o -> if (o.x < size.width / 3f) go(index - 1) else go(index + 1) },
                )
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { if (dragY > 140.dp.toPx()) onClose(); dragY = 0f },
                    onDragCancel = { dragY = 0f },
                    onVerticalDrag = { _, d -> dragY = (dragY + d).coerceAtLeast(0f) },
                )
            },
    ) {
        // The captured part: everything a shared PNG should show (slide + small mark), no controls.
        Box(
            Modifier.fillMaxSize()
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }
                .background(pal.bg)
                .grain(0.07f),
        ) {
            key(index) { SlideView(slide, report, pal) }
            Text(
                "Kréta+ · ${report.edition.shortTitle}",
                style = KFont.note(12.sp, pal.fg.copy(alpha = 0.7f)),
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 28.dp, bottom = 28.dp),
            )
        }

        // Chrome
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp).padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            slides.indices.forEach { i ->
                val fill = when {
                    i < index -> 1f
                    i == index -> progress.value
                    else -> 0f
                }
                Canvas(Modifier.weight(1f).height(3.dp)) {
                    val r = CornerRadius(size.height / 2)
                    drawRoundRect(pal.fg.copy(alpha = 0.25f), cornerRadius = r)
                    drawRoundRect(pal.fg, size = Size(size.width * fill, size.height), cornerRadius = r)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(top = 20.dp, start = 22.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Kréta+", style = KFont.condensed(18.sp, pal.fg))
            Text("  ${report.edition.shortTitle}", style = KFont.note(13.sp, pal.fg.copy(alpha = 0.75f)))
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(4.dp)).semantics { contentDescription = "Megosztás" }
                    .clickable {
                        scope.launch {
                            val shot = layer.toImageBitmap().asAndroidBitmap()
                            val bg = pal.bg.toArgb()
                            val file = withContext(Dispatchers.IO) {
                                val story = storyFrame(shot, bg)
                                val dir = File(context.cacheDir, "share").apply { mkdirs() }
                                File(dir, "kretaplus-wrapped-${index + 1}.png").also { f ->
                                    FileOutputStream(f).use { story.compress(Bitmap.CompressFormat.PNG, 100, it) }
                                }
                            }
                            Export.sharePng(context, listOf(file))
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { PenGlyph(Glyph.Share, pal.fg, Modifier.size(22.dp)) }
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(4.dp)).semantics { contentDescription = "Bezárás" }.clickable { onClose() },
                contentAlignment = Alignment.Center,
            ) { PenGlyph(Glyph.Close, pal.fg, Modifier.size(22.dp)) }
        }
    }
}

