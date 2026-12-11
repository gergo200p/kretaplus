@file:Suppress("PropertyName")

package hu.kretaplus.kit

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Raw KRÉTA JSON shapes. Every field is optional: KRÉTA changes shapes without notice and a
// single missing field must never break a sync.

val KretaJson = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true; explicitNulls = false }

@Serializable data class NUD(val Uid: String? = null, val Nev: String? = null, val Leiras: String? = null)

@Serializable
data class TantargyDTO(val Uid: String? = null, val Nev: String? = null, val Kategoria: NUD? = null, val SortIndex: Int? = null) {
    fun toSubject(fallbackName: String? = null): Subject {
        val name = (if (!Nev.isNullOrEmpty()) Nev else fallbackName) ?: Kategoria?.Leiras ?: "Ismeretlen"
        return Subject(id = Uid ?: name.folded, name = SubjectNames.display(name), category = Kategoria?.Nev ?: name.folded)
    }
}

object SubjectNames {
    /** KRÉTA subject names are often lowercase ("matematika"); capitalise the first letter only. */
    fun display(raw: String): String = raw.trim().replaceFirstChar { it.uppercase() }
}

@Serializable
data class ErtekelesDTO(
    val Uid: String? = null, val ErtekeloTanarNeve: String? = null, val Tantargy: TantargyDTO? = null, val Tema: String? = null,
    val Tipus: NUD? = null, val Mod: NUD? = null, val ErtekFajta: NUD? = null, val Jelleg: String? = null,
    val SzamErtek: Int? = null, val SzovegesErtek: String? = null, val SulySzazalekErteke: Int? = null,
    val RogzitesDatuma: String? = null, val KeszitesDatuma: String? = null, val LattamozasDatuma: String? = null,
) {
    fun toModel(): Grade? {
        val uid = Uid ?: return null
        val date = KretaDate.parse(KeszitesDatuma) ?: KretaDate.parse(RogzitesDatuma) ?: return null
        val t = (Tipus?.Nev ?: "").folded
        val type = when {
            t.contains("evkozi") -> GradeType.MidYear
            t.contains("felevi") || t.startsWith("i_felev") -> GradeType.HalfYear
            t.contains("evvegi") || t.contains("ev_vegi") -> GradeType.EndOfYear
            t.contains("negyedev") -> GradeType.Quarter
            else -> if (t.isEmpty()) GradeType.MidYear else GradeType.Other
        }
        val numeric = (ErtekFajta?.Nev ?: "Osztalyzat").folded.contains("osztalyzat")
        val value = if (numeric) SzamErtek?.takeIf { it in 1..5 } else null
        return Grade(
            id = uid, date = date, recordedAt = KretaDate.parse(RogzitesDatuma) ?: date, seenAt = KretaDate.parse(LattamozasDatuma),
            subject = (Tantargy ?: TantargyDTO()).toSubject(), topic = Tema, mode = Mod?.Leiras, type = type, value = value,
            textValue = SzovegesErtek ?: value?.toString() ?: "–", weightPercent = SulySzazalekErteke ?: 100,
            teacher = ErtekeloTanarNeve ?: "",
        )
    }
}

@Serializable
data class OrarendElemDTO(
    val Uid: String? = null, val Datum: String? = null, val KezdetIdopont: String? = null, val VegIdopont: String? = null,
    val Nev: String? = null, val Oraszam: Int? = null, val Tantargy: TantargyDTO? = null, val TanarNeve: String? = null,
    val HelyettesTanarNeve: String? = null, val TeremNeve: String? = null, val Tema: String? = null, val Allapot: NUD? = null,
    val Tipus: NUD? = null, val TanuloJelenlet: NUD? = null, val BejelentettSzamonkeresUid: String? = null,
    val HaziFeladatUid: String? = null,
) {
    fun toModel(): Lesson? {
        val uid = Uid ?: return null
        val start = KretaDate.parse(KezdetIdopont) ?: return null
        val end = KretaDate.parse(VegIdopont) ?: return null
        // School-calendar pseudo-events are not lessons.
        if ((Tipus?.Nev ?: "") == "TanevRendjeEsemeny") return null
        val cancelled = (Allapot?.Nev ?: "").folded == "elmaradt"
        val subject = Tantargy?.toSubject(fallbackName = Nev)
        return Lesson(
            id = uid, date = KretaDate.parse(Datum) ?: start, start = start, end = end, subject = subject,
            name = Nev ?: subject?.name ?: "", number = Oraszam, teacher = TanarNeve ?: "",
            substituteTeacher = HelyettesTanarNeve?.takeIf { it.isNotEmpty() }, room = TeremNeve ?: "", topic = Tema,
            state = if (cancelled) LessonState.Cancelled else LessonState.Normal,
            announcedTestId = BejelentettSzamonkeresUid, homeworkId = HaziFeladatUid, presence = TanuloJelenlet?.Nev,
        )
    }
}

@Serializable
data class SzamonkeresDTO(
    val Uid: String? = null, val Datum: String? = null, val BejelentesDatuma: String? = null, val RogzitoTanarNeve: String? = null,
    val OrarendiOraOraszama: Int? = null, val Tantargy: TantargyDTO? = null, val TantargyNeve: String? = null,
    val Temaja: String? = null, val Modja: NUD? = null,
) {
    fun toModel(): AnnouncedTest? {
        val uid = Uid ?: return null
        val date = KretaDate.parse(Datum) ?: return null
        return AnnouncedTest(
            id = uid, date = date, announcedAt = KretaDate.parse(BejelentesDatuma) ?: date,
            subject = (Tantargy ?: TantargyDTO(Nev = TantargyNeve)).toSubject(fallbackName = TantargyNeve),
            topic = Temaja ?: "", mode = Modja?.Leiras ?: "Számonkérés", teacher = RogzitoTanarNeve ?: "",
            lessonNumber = OrarendiOraOraszama,
        )
    }
}

@Serializable
data class HaziFeladatDTO(
    val Uid: String? = null, val Tantargy: TantargyDTO? = null, val TantargyNeve: String? = null,
    val RogzitoTanarNeve: String? = null, val Szoveg: String? = null, val FeladasDatuma: String? = null,
    val HataridoDatuma: String? = null,
) {
    fun toModel(): Homework? {
        val uid = Uid ?: return null
        val due = KretaDate.parse(HataridoDatuma) ?: return null
        return Homework(
            id = uid, subject = (Tantargy ?: TantargyDTO(Nev = TantargyNeve)).toSubject(fallbackName = TantargyNeve),
            teacher = RogzitoTanarNeve ?: "", text = HtmlText.plain(Szoveg), postedAt = KretaDate.parse(FeladasDatuma) ?: due, dueAt = due,
        )
    }
}

@Serializable
data class MulasztasDTO(
    val Uid: String? = null, val Datum: String? = null, val RogzitoTanarNeve: String? = null, val Tantargy: TantargyDTO? = null,
    val Ora: OraDTO? = null, val Tipus: NUD? = null, val KesesPercben: Int? = null, val IgazolasAllapota: String? = null,
    val IgazolasTipusa: NUD? = null,
) {
    @Serializable data class OraDTO(val KezdoDatum: String? = null, val VegDatum: String? = null, val Oraszam: Int? = null)

    fun toModel(): Absence? {
        val uid = Uid ?: return null
        val date = KretaDate.parse(Datum) ?: KretaDate.parse(Ora?.KezdoDatum) ?: return null
        val kind = if ((Tipus?.Nev ?: "").folded == "keses") AbsenceKind.Late else AbsenceKind.Absence
        val just = when ((IgazolasAllapota ?: "").folded) {
            "igazolt" -> Justification.Justified
            "igazolatlan" -> Justification.Unjustified
            else -> Justification.Pending
        }
        return Absence(
            id = uid, subject = Tantargy?.toSubject(), date = date, lessonStart = KretaDate.parse(Ora?.KezdoDatum),
            lessonEnd = KretaDate.parse(Ora?.VegDatum), lessonNumber = Ora?.Oraszam, kind = kind, justification = just,
            justificationType = IgazolasTipusa?.Leiras, minutesLate = KesesPercben, teacher = RogzitoTanarNeve ?: "",
        )
    }
}

@Serializable
data class FeljegyzesDTO(
    val Uid: String? = null, val Cim: String? = null, val Tartalom: String? = null, val TartalomFormazott: String? = null,
    val KeszitoTanarNeve: String? = null, val Datum: String? = null, val Tipus: NUD? = null,
) {
    fun toModel(): Note? {
        val uid = Uid ?: return null
        val d = KretaDate.parse(Datum) ?: return null
        val body = if (!Tartalom.isNullOrEmpty()) Tartalom else HtmlText.plain(TartalomFormazott)
        return Note(id = uid, title = Cim ?: "", body = body, date = d, teacher = KeszitoTanarNeve ?: "", kind = Tipus?.Leiras ?: "")
    }
}

@Serializable
data class TanuloAdatlapDTO(val Uid: String? = null, val Nev: String? = null, val IntezmenyAzonosito: String? = null, val IntezmenyNev: String? = null)

@Serializable
data class OsztalyCsoportDTO(
    val Uid: String? = null, val Nev: String? = null, val IsAktiv: Boolean? = null, val Tipus: String? = null,
    val OktatasNevelesiFeladat: NUD? = null,
)

@Serializable
data class OsztalyAtlagDTO(val Uid: String? = null, val Tantargy: TantargyDTO? = null, val TanuloAtlag: Double? = null, val OsztalyCsoportAtlag: Double? = null) {
    fun toModel(): ClassAverage? {
        val t = Tantargy ?: return null
        return ClassAverage(subjectKey = t.toSubject().key, studentAverage = TanuloAtlag, classAverage = OsztalyCsoportAtlag)
    }
}

@Serializable
data class TanevRendjeDTO(val Uid: String? = null, val Datum: String? = null, val Naptipus: NUD? = null) {
    fun toModel(): SchoolCalendarDay? {
        val uid = Uid ?: return null
        val d = KretaDate.parse(Datum) ?: return null
        val n = (Naptipus?.Nev ?: "").folded
        val kind = when {
            n == "tanitasi_nap" -> CalendarDayKind.SchoolDay
            n == "tanitasi_szunet" -> CalendarDayKind.SchoolBreak
            n == "tanitas_nelkuli_munkanap" -> CalendarDayKind.NoTeachingWorkday
            n == "elso_tanitasi_nap" -> CalendarDayKind.FirstDay
            n == "utolso_tanitasi_nap" -> CalendarDayKind.LastDay
            n.contains("felev") -> CalendarDayKind.SemesterEnd
            n.contains("unnep") -> CalendarDayKind.Holiday
            else -> CalendarDayKind.Other
        }
        return SchoolCalendarDay(id = uid, date = d, kind = kind, label = Naptipus?.Leiras ?: "")
    }
}

@Serializable
data class PostaladaElemDTO(
    val azonosito: Long? = null, val isElolvasva: Boolean? = null, val isToroltElem: Boolean? = null,
    val tipus: Tipus? = null, val uzenet: Uzenet? = null,
) {
    @Serializable data class Tipus(val kod: String? = null)
    @Serializable data class Csatolmany(val azonosito: Long? = null, val fajlNev: String? = null)
    @Serializable data class Uzenet(
        val azonosito: Long? = null, val kuldesDatum: String? = null, val feladoNev: String? = null,
        val feladoTitulus: String? = null, val targy: String? = null, val szoveg: String? = null,
        val csatolmanyok: List<Csatolmany>? = null,
    )

    fun toModel(): Message? {
        val id = azonosito ?: return null
        val u = uzenet ?: return null
        if (isToroltElem == true) return null
        tipus?.kod?.let { if (it != "BEERKEZETT") return null }
        return Message(
            id = id.toString(), messageId = (u.azonosito ?: id).toString(), isRead = isElolvasva ?: false,
            sender = u.feladoNev ?: "", senderTitle = u.feladoTitulus, subject = u.targy ?: "(nincs tárgy)",
            sentAt = KretaDate.parse(u.kuldesDatum) ?: java.time.Instant.now(), body = u.szoveg?.let(HtmlText::plain),
            attachmentNames = (u.csatolmanyok ?: emptyList()).mapNotNull { it.fajlNev },
        )
    }
}

@Serializable
data class TokenResponseDTO(
    val access_token: String? = null, val refresh_token: String? = null, val id_token: String? = null,
    val expires_in: Int? = null, val token_type: String? = null, val error: String? = null, val error_description: String? = null,
)
