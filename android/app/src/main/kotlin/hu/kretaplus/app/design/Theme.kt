package hu.kretaplus.app.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import hu.kretaplus.app.R
import hu.kretaplus.kit.folded

/** Tokens from DESIGN.md. Dark first: the page is xerox-black, slips are paper. */
object K {
    val ink = Color(0xFF121110)
    val inkRaised = Color(0xFF1C1A18)
    val paper = Color(0xFFF2EDE3)
    val paperShade = Color(0xFFE3DCCD)
    val pencil = Color(0xFF8C877D)
    val redPen = Color(0xFFE5322D)
    val highlighter = Color(0xFFF4E04D)
    val tape = Color(0xFFFAF8F2)
    val ballpoint = Color(0xFF2346D8)
    val mint = Color(0xFF3DDC97)
    val sky = Color(0xFF2EC4E6)
    val pink = Color(0xFFF15BB5)
    val green = Color(0xFF2FA84F)

    val marginX = 52.dp
    val contentX = 64.dp
}

fun hex(v: Long): Color = Color(0xFF000000 or v)

/** Kreta Display = Bricolage Grotesque static instances (OFL), see DESIGN.md §3. */
object KFont {
    val condensed = FontFamily(Font(R.font.kreta_condensed_extrabold, FontWeight.ExtraBold))
    val display = FontFamily(Font(R.font.kreta_extrabold, FontWeight.ExtraBold))
    val semi = FontFamily(Font(R.font.kreta_semibold, FontWeight.SemiBold))
    val note = FontFamily(Font(R.font.kreta_condensed_medium, FontWeight.Medium))

    fun condensed(size: TextUnit, color: Color = K.paper) = TextStyle(fontFamily = condensed, fontSize = size, color = color, lineHeight = size * 1.0)
    fun display(size: TextUnit, color: Color = K.paper) = TextStyle(fontFamily = display, fontSize = size, color = color, lineHeight = size * 1.08)
    fun semi(size: TextUnit, color: Color = K.paper) = TextStyle(fontFamily = semi, fontSize = size, color = color, lineHeight = size * 1.2)
    fun note(size: TextUnit = 12.sp, color: Color = K.pencil) =
        TextStyle(fontFamily = note, fontSize = size, color = color, letterSpacing = 1.1.sp, lineHeight = size * 1.25)
    /** System body text (Roboto), used for long-form text like iOS uses SF. */
    fun body(size: TextUnit = 15.sp, color: Color = K.paper, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontSize = size, color = color, fontWeight = weight, lineHeight = size * 1.3)
}

/** Margin note: small caps, wide tracking, pencil grey. */
@Composable
fun MarginNote(text: String, modifier: Modifier = Modifier, color: Color = K.pencil, size: TextUnit = 12.sp, maxLines: Int = 2) {
    Text(text.uppercase(), modifier = modifier, style = KFont.note(size, color), maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** Per-subject colours (DESIGN.md §4), matched on the folded subject name, falling back to a stable hash. */
object SubjectPalette {
    private data class Row(val keys: List<String>, val hex: Long, val darkText: Boolean)
    private val table = listOf(
        Row(listOf("matematika", "matek"), 0xFF6A13, true),
        Row(listOf("magyar", "irodalom", "nyelvtan"), 0xFFC93C, true),
        Row(listOf("tortenelem"), 0xC4552B, false),
        Row(listOf("angol"), 0x3DDC97, true),
        Row(listOf("nemet", "francia", "spanyol", "olasz", "orosz", "latin"), 0x00B5A5, true),
        Row(listOf("fizika"), 0x4D7CFE, false),
        Row(listOf("kemia"), 0xB6F23D, true),
        Row(listOf("biologia", "termeszettudomany"), 0x2FA84F, false),
        Row(listOf("foldrajz"), 0x2EC4E6, true),
        Row(listOf("informatika", "digitalis"), 0xF15BB5, true),
        Row(listOf("testneveles", "sport"), 0xFF8FA3, true),
        Row(listOf("enek", "zene"), 0x9B5DE5, false),
        Row(listOf("rajz", "vizualis", "mozgokep"), 0xFEE440, true),
    )
    private val fallback = listOf(0xFF6A13L, 0x3DDC97L, 0x2EC4E6L, 0xF15BB5L, 0xFFC93CL, 0xB6F23DL, 0x00B5A5L, 0xFF8FA3L)

    fun color(key: String): Color = entry(key).first
    fun onColor(key: String): Color = entry(key).second

    private fun entry(key: String): Pair<Color, Color> {
        val k = key.folded
        if (k.contains("osztalyfonok") || k.contains("etika") || k.contains("hit")) return hex(0xD9CFBD) to K.ink
        table.firstOrNull { row -> row.keys.any { k.contains(it) } }?.let { return hex(it.hex) to (if (it.darkText) K.ink else K.paper) }
        return hex(fallback[(fnv(k) % fallback.size.toULong()).toInt()]) to K.ink
    }
}

fun fnv(s: String): ULong {
    var h = 0xcbf29ce484222325uL
    for (b in s.toByteArray()) { h = h xor (b.toUByte().toULong()); h *= 0x100000001b3uL }
    return h
}

/** Stable small rotation for "placed paper" from an id (−range…+range degrees). */
fun slipAngle(id: String, range: Float = 2f): Float = ((fnv(id) % 1000uL).toFloat() / 1000f) * range * 2 - range

enum class AccentChoice(val label: String, val color: Color) {
    RedPen("Piros toll", K.redPen), Highlighter("Szövegkiemelő", K.highlighter), Ballpoint("Golyóstoll", K.ballpoint), Mint("Menta", K.mint)
}

/** True in screenshots / with animations off: every animation shows its final frame. */
val LocalStaticMotion = compositionLocalOf { false }
val LocalAccent = compositionLocalOf { K.redPen }
