package hu.kretaplus.app.design

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Notebook grid (négyzetrácsos füzet) with the red margin line. */
@Composable
fun GridPaper(modifier: Modifier = Modifier, spacing: Dp = 20.dp, color: Color = K.pencil.copy(alpha = 0.14f), margin: Boolean = true) {
    Canvas(modifier.fillMaxSize()) {
        val step = spacing.toPx()
        val stroke = 0.5.dp.toPx()
        var x = 0f
        while (x <= size.width) { drawLine(color, Offset(x, 0f), Offset(x, size.height), stroke); x += step }
        var y = 0f
        while (y <= size.height) { drawLine(color, Offset(0f, y), Offset(size.width, y), stroke); y += step }
        if (margin) {
            val m = K.marginX.toPx()
            drawLine(K.redPen.copy(alpha = 0.55f), Offset(m, 0f), Offset(m, size.height), 1.dp.toPx())
        }
    }
}

/** Lined paper (vonalas füzet), 28 dp pitch. */
@Composable
fun LinedPaper(modifier: Modifier = Modifier, pitch: Dp = 28.dp, color: Color = K.pencil.copy(alpha = 0.18f)) {
    Canvas(modifier.fillMaxSize()) {
        val step = pitch.toPx()
        var y = step
        while (y <= size.height) { drawLine(color, Offset(0f, y), Offset(size.width, y), 0.6.dp.toPx()); y += step }
        val m = K.marginX.toPx()
        drawLine(K.redPen.copy(alpha = 0.55f), Offset(m, 0f), Offset(m, size.height), 1.dp.toPx())
    }
}

enum class PageKind { Grid, Lined, Plain }

/** Full-screen page: ink background + paper ruling + grain. Content scrolls over a fixed ruling. */
@Composable
fun NotebookPage(kind: PageKind = PageKind.Grid, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(K.ink).grain(0.06f)) {
        when (kind) {
            PageKind.Grid -> GridPaper()
            PageKind.Lined -> LinedPaper()
            PageKind.Plain -> {}
        }
        content()
    }
}

private val grainBrush: ShaderBrush by lazy {
    val n = 160
    val rnd = java.util.Random(7)
    val px = IntArray(n * n) {
        val v = rnd.nextInt(256)
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    val bmp = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    ShaderBrush(ImageShader(bmp.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

/** Static film grain blended over the content (DESIGN.md: print texture, never a gradient). */
fun Modifier.grain(amount: Float = 0.06f): Modifier = drawWithContent {
    drawContent()
    drawRect(grainBrush, alpha = amount * 1.6f, blendMode = BlendMode.Overlay)
}
