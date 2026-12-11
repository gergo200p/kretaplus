package hu.kretaplus.kit

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Date helpers. KRÉTA returns UTC ISO-8601 timestamps (sometimes with fractional seconds,
 * sometimes without a zone designator for the e-ügyintézés API). Everything that is "a day"
 * is bucketed in Europe/Budapest.
 */
object KretaDate {
    val zone: ZoneId = ZoneId.of("Europe/Budapest")
    private val queryFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    /** Parses any timestamp shape KRÉTA is known to send. */
    fun parse(string: String?): Instant? {
        val s = string?.trim().orEmpty()
        if (s.isEmpty()) return null
        runCatching { return Instant.parse(s) }
        runCatching { return OffsetDateTime.parse(s).toInstant() }
        runCatching { return LocalDateTime.parse(s).atZone(zone).toInstant() }
        runCatching { return LocalDate.parse(s.take(10)).atStartOfDay(zone).toInstant() }
        return null
    }

    /** `yyyy-MM-dd` in Budapest time, the format KRÉTA query parameters use. */
    fun queryString(i: Instant): String = queryFormat.format(i.atZone(zone))

    fun iso(i: Instant): String = i.truncatedTo(ChronoUnit.SECONDS).toString()

    fun local(i: Instant): ZonedDateTime = i.atZone(zone)
    fun localDate(i: Instant): LocalDate = i.atZone(zone).toLocalDate()

    fun startOfDay(i: Instant): Instant = localDate(i).atStartOfDay(zone).toInstant()

    fun addDays(n: Int, to: Instant): Instant = i(to).plusDays(n.toLong()).toInstant()
    private fun i(x: Instant) = x.atZone(zone)

    fun daysBetween(a: Instant, b: Instant): Int = ChronoUnit.DAYS.between(localDate(a), localDate(b)).toInt()

    fun isSameDay(a: Instant, b: Instant): Boolean = localDate(a) == localDate(b)

    /** Builds a Budapest-local instant. */
    fun make(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Instant =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, zone).toInstant()

    fun at(day: Instant, hour: Int, minute: Int): Instant =
        localDate(day).atTime(hour, minute).atZone(zone).toInstant()

    /** Monday 00:00 of the week containing the instant. */
    fun startOfWeek(i: Instant): Instant =
        localDate(i).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(zone).toInstant()

    /** Weekday index 0 = Monday … 6 = Sunday. */
    fun weekdayIndex(i: Instant): Int = localDate(i).dayOfWeek.value - 1

    fun year(i: Instant) = local(i).year
    fun month(i: Instant) = local(i).monthValue
    fun hour(i: Instant) = local(i).hour
    fun minute(i: Instant) = local(i).minute

    private val monthsShort = listOf("jan.", "febr.", "márc.", "ápr.", "máj.", "jún.", "júl.", "aug.", "szept.", "okt.", "nov.", "dec.")
    private val monthsLong = listOf("január", "február", "március", "április", "május", "június", "július", "augusztus", "szeptember", "október", "november", "december")
    val weekdayNames = listOf("hétfő", "kedd", "szerda", "csütörtök", "péntek", "szombat", "vasárnap")
    val weekdayShort = listOf("H", "K", "Sze", "Cs", "P", "Szo", "V")

    /** „dec. 9., kedd” */
    fun dayLabel(i: Instant, weekday: Boolean = true): String {
        val z = local(i)
        val base = "${monthsShort[z.monthValue - 1]} ${z.dayOfMonth}."
        return if (weekday) "$base, ${weekdayNames[weekdayIndex(i)]}" else base
    }

    fun monthName(month: Int) = monthsLong[(month - 1).coerceIn(0, 11)]
    fun monthShort(month: Int) = monthsShort[(month - 1).coerceIn(0, 11)]

    /** „8:00” */
    fun time(i: Instant): String { val z = local(i); return "%d:%02d".format(z.hour, z.minute) }

    /** „12 perce”, „3 órája”, „tegnap”, „5 napja” */
    fun relativePast(from: Instant, now: Instant): String {
        val s = max(0L, Duration.between(from, now).seconds)
        if (s < 60) return "épp most"
        val m = s / 60
        if (m < 60) return "$m perce"
        val h = m / 60
        if (h < 24) return "$h órája"
        val d = daysBetween(from, now)
        return if (d == 1) "tegnap" else "$d napja"
    }
}

fun Instant.plusMinutes(m: Long): Instant = plusSeconds(m * 60)
fun Instant.plusHours(h: Double): Instant = plusMillis((h * 3_600_000).toLong())
fun secondsBetween(a: Instant, b: Instant): Double = Duration.between(a, b).toMillis() / 1000.0

/** Hungarian decimal: 4,62 */
fun Double.hu(digits: Int = 2): String = String.format(Locale.ROOT, "%.${digits}f", this).replace('.', ',')

/** 1 234 with a narrow no-break space, Hungarian style. */
val Int.grouped: String
    get() {
        val s = toString()
        if (s.length <= 3) return s
        val out = StringBuilder()
        s.reversed().forEachIndexed { i, c -> if (i > 0 && i % 3 == 0) out.append(' '); out.append(c) }
        return out.reverse().toString()
    }

private val combining = Regex("\\p{Mn}+")

/** Lowercased, diacritics folded: "Matematika " -> "matematika", "Ő" -> "o". */
val String.folded: String
    get() = combining.replace(Normalizer.normalize(this, Normalizer.Form.NFD), "").lowercase(Locale.ROOT).trim()

/** Stable 64-bit FNV-1a hash. */
val String.stableHash: ULong
    get() {
        var h = 0xcbf29ce484222325uL
        for (b in toByteArray(Charsets.UTF_8)) { h = h xor (b.toUByte().toULong()); h *= 0x100000001b3uL }
        return h
    }

/** Deterministic RNG (SplitMix64) so demo data and tests are stable. */
class SeededRandom(seed: Long) {
    private var state: ULong = seed.toULong() + 0x9E3779B97F4A7C15uL
    fun next(): ULong {
        state += 0x9E3779B97F4A7C15uL
        var z = state
        z = (z xor (z shr 30)) * 0xBF58476D1CE4E5B9uL
        z = (z xor (z shr 27)) * 0x94D049BB133111EBuL
        return z xor (z shr 31)
    }
    /** Uniform in [0, 1). */
    fun nextDouble(): Double = (next() shr 11).toDouble() / (1uL shl 53).toDouble()
    fun double(from: Double, until: Double) = from + (until - from) * nextDouble()
    /** Uniform in [from, until). */
    fun int(from: Int, until: Int): Int = if (until <= from) from else from + (next() % (until - from).toULong()).toInt()
    /** Uniform in [from, to] inclusive. */
    fun intIn(from: Int, to: Int): Int = int(from, to + 1)
    fun chance(p: Double) = nextDouble() < p
    fun <T> pick(items: List<T>): T = items[int(0, items.size)]
}

/** KRÉTA sends homework and messages as HTML fragments. We only need readable text. */
object HtmlText {
    private val entities = mapOf(
        "&nbsp;" to " ", "&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&#39;" to "'", "&apos;" to "'",
        "&ndash;" to "–", "&mdash;" to "—", "&hellip;" to "…", "&aacute;" to "á", "&eacute;" to "é", "&iacute;" to "í",
        "&oacute;" to "ó", "&ouml;" to "ö", "&odblac;" to "ő", "&uacute;" to "ú", "&uuml;" to "ü", "&udblac;" to "ű",
        "&Aacute;" to "Á", "&Eacute;" to "É", "&Iacute;" to "Í", "&Oacute;" to "Ó", "&Ouml;" to "Ö", "&Odblac;" to "Ő",
        "&Uacute;" to "Ú", "&Uuml;" to "Ü", "&Udblac;" to "Ű",
    )

    fun plain(html: String?): String {
        if (html.isNullOrEmpty()) return ""
        var s: String = html
        for ((p, r) in listOf("<br\\s*/?>" to "\n", "</p>" to "\n", "</li>" to "\n", "<li>" to "• ", "</div>" to "\n")) {
            s = Regex(p, RegexOption.IGNORE_CASE).replace(s, r)
        }
        s = Regex("<[^>]+>").replace(s, "")
        for ((k, v) in entities) s = s.replace(k, v)
        s = Regex("&#([0-9]+);").replace(s) { m -> m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: "" }
        val out = mutableListOf<String>()
        for (l in s.split("\n").map { it.trim() }) if (!(l.isEmpty() && (out.lastOrNull()?.isEmpty() ?: true))) out.add(l)
        return out.joinToString("\n").trim()
    }
}

/** Serializes an Instant as epoch milliseconds. */
object InstantSerializer : KSerializer<Instant> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("Instant", PrimitiveKind.LONG)
    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeLong(value.toEpochMilli())
    override fun deserialize(decoder: Decoder): Instant = Instant.ofEpochMilli(decoder.decodeLong())
}

internal fun clamp(v: Double, lo: Double, hi: Double) = min(hi, max(lo, v))
