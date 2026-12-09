import Foundation

// Raw KRÉTA JSON shapes. Every field is optional: KRÉTA changes shapes without notice
// and a single missing field must never break a sync.

public struct NUD: Codable, Sendable { public var Uid: String?; public var Nev: String?; public var Leiras: String? }

public struct UidRef: Codable, Sendable {
    public var Uid: String?; public var Nev: String?
}

public struct TantargyDTO: Codable, Sendable {
    public var Uid: String?
    public var Nev: String?
    public var Kategoria: NUD?
    public var SortIndex: Int?

    func toSubject(fallbackName: String? = nil) -> Subject {
        let name = (Nev?.isEmpty == false ? Nev : fallbackName) ?? Kategoria?.Leiras ?? "Ismeretlen"
        return Subject(id: Uid ?? name.folded, name: SubjectNames.display(name), category: Kategoria?.Nev ?? name.folded)
    }
}

public enum SubjectNames {
    /// KRÉTA subject names are often lowercase ("matematika"); capitalise the first letter only.
    public static func display(_ raw: String) -> String {
        let t = raw.trimmingCharacters(in: .whitespaces)
        guard let f = t.first else { return t }
        return f.uppercased() + t.dropFirst()
    }
}

public struct ErtekelesDTO: Codable, Sendable {
    public var Uid: String?
    public var ErtekeloTanarNeve: String?
    public var Tantargy: TantargyDTO?
    public var Tema: String?
    public var Tipus: NUD?
    public var Mod: NUD?
    public var ErtekFajta: NUD?
    public var Jelleg: String?
    public var SzamErtek: Int?
    public var SzovegesErtek: String?
    public var SulySzazalekErteke: Int?
    public var RogzitesDatuma: String?
    public var KeszitesDatuma: String?
    public var LattamozasDatuma: String?

    public func toModel() -> Grade? {
        guard let uid = Uid, let date = KretaDate.parse(KeszitesDatuma) ?? KretaDate.parse(RogzitesDatuma) else { return nil }
        let typeName = (Tipus?.Nev ?? "").folded
        let type: GradeType
        switch typeName {
        case let t where t.contains("evkozi"): type = .midYear
        case let t where t.contains("felevi") || t.hasPrefix("i_felev"): type = .halfYear
        case let t where t.contains("evvegi") || t.contains("ev_vegi"): type = .endOfYear
        case let t where t.contains("negyedev"): type = .quarter
        default: type = typeName.isEmpty ? .midYear : .other
        }
        let isNumeric = (ErtekFajta?.Nev ?? "Osztalyzat").folded.contains("osztalyzat")
        let value: Int? = isNumeric ? SzamErtek.flatMap { (1...5).contains($0) ? $0 : nil } : nil
        return Grade(id: uid, date: date, recordedAt: KretaDate.parse(RogzitesDatuma) ?? date, seenAt: KretaDate.parse(LattamozasDatuma),
                     subject: (Tantargy ?? TantargyDTO()).toSubject(), topic: Tema, mode: Mod?.Leiras, type: type, value: value,
                     textValue: SzovegesErtek ?? (value.map(String.init) ?? "–"), weightPercent: SulySzazalekErteke ?? 100,
                     teacher: ErtekeloTanarNeve ?? "")
    }
}

public struct OrarendElemDTO: Codable, Sendable {
    public var Uid: String?
    public var Datum: String?
    public var KezdetIdopont: String?
    public var VegIdopont: String?
    public var Nev: String?
    public var Oraszam: Int?
    public var Tantargy: TantargyDTO?
    public var TanarNeve: String?
    public var HelyettesTanarNeve: String?
    public var TeremNeve: String?
    public var Tema: String?
    public var Allapot: NUD?
    public var Tipus: NUD?
    public var TanuloJelenlet: NUD?
    public var BejelentettSzamonkeresUid: String?
    public var HaziFeladatUid: String?

    public func toModel() -> Lesson? {
        guard let uid = Uid, let start = KretaDate.parse(KezdetIdopont), let end = KretaDate.parse(VegIdopont) else { return nil }
        // School-calendar pseudo-events are not lessons.
        if (Tipus?.Nev ?? "") == "TanevRendjeEsemeny" { return nil }
        let cancelled = (Allapot?.Nev ?? "").folded == "elmaradt"
        let subject = Tantargy.map { $0.toSubject(fallbackName: Nev) }
        return Lesson(id: uid, date: KretaDate.parse(Datum) ?? start, start: start, end: end, subject: subject, name: Nev ?? subject?.name ?? "",
                      number: Oraszam, teacher: TanarNeve ?? "", substituteTeacher: HelyettesTanarNeve?.isEmpty == true ? nil : HelyettesTanarNeve,
                      room: TeremNeve ?? "", topic: Tema, state: cancelled ? .cancelled : .normal,
                      announcedTestId: BejelentettSzamonkeresUid, homeworkId: HaziFeladatUid, presence: TanuloJelenlet?.Nev)
    }
}

public struct SzamonkeresDTO: Codable, Sendable {
    public var Uid: String?
    public var Datum: String?
    public var BejelentesDatuma: String?
    public var RogzitoTanarNeve: String?
    public var OrarendiOraOraszama: Int?
    public var Tantargy: TantargyDTO?
    public var TantargyNeve: String?
    public var Temaja: String?
    public var Modja: NUD?

    public func toModel() -> AnnouncedTest? {
        guard let uid = Uid, let date = KretaDate.parse(Datum) else { return nil }
        return AnnouncedTest(id: uid, date: date, announcedAt: KretaDate.parse(BejelentesDatuma) ?? date,
                             subject: (Tantargy ?? TantargyDTO(Nev: TantargyNeve)).toSubject(fallbackName: TantargyNeve),
                             topic: Temaja ?? "", mode: Modja?.Leiras ?? "Számonkérés", teacher: RogzitoTanarNeve ?? "",
                             lessonNumber: OrarendiOraOraszama)
    }
}

public struct HaziFeladatDTO: Codable, Sendable {
    public var Uid: String?
    public var Tantargy: TantargyDTO?
    public var TantargyNeve: String?
    public var RogzitoTanarNeve: String?
    public var Szoveg: String?
    public var FeladasDatuma: String?
    public var HataridoDatuma: String?

    public func toModel() -> Homework? {
        guard let uid = Uid, let due = KretaDate.parse(HataridoDatuma) else { return nil }
        return Homework(id: uid, subject: (Tantargy ?? TantargyDTO(Nev: TantargyNeve)).toSubject(fallbackName: TantargyNeve),
                        teacher: RogzitoTanarNeve ?? "", text: HTMLText.plain(Szoveg),
                        postedAt: KretaDate.parse(FeladasDatuma) ?? due, dueAt: due)
    }
}

public struct MulasztasDTO: Codable, Sendable {
    public struct OraDTO: Codable, Sendable { public var KezdoDatum: String?; public var VegDatum: String?; public var Oraszam: Int? }
    public var Uid: String?
    public var Datum: String?
    public var RogzitoTanarNeve: String?
    public var Tantargy: TantargyDTO?
    public var Ora: OraDTO?
    public var Tipus: NUD?
    public var KesesPercben: Int?
    public var IgazolasAllapota: String?
    public var IgazolasTipusa: NUD?

    public func toModel() -> Absence? {
        guard let uid = Uid, let date = KretaDate.parse(Datum) ?? KretaDate.parse(Ora?.KezdoDatum) else { return nil }
        let kind: AbsenceKind = (Tipus?.Nev ?? "").folded == "keses" ? .late : .absence
        let just: Justification
        switch (IgazolasAllapota ?? "").folded {
        case "igazolt": just = .justified
        case "igazolatlan": just = .unjustified
        default: just = .pending
        }
        return Absence(id: uid, subject: Tantargy?.toSubject(), date: date, lessonStart: KretaDate.parse(Ora?.KezdoDatum),
                       lessonEnd: KretaDate.parse(Ora?.VegDatum), lessonNumber: Ora?.Oraszam, kind: kind, justification: just,
                       justificationType: IgazolasTipusa?.Leiras, minutesLate: KesesPercben, teacher: RogzitoTanarNeve ?? "")
    }
}

public struct FeljegyzesDTO: Codable, Sendable {
    public var Uid: String?
    public var Cim: String?
    public var Tartalom: String?
    public var TartalomFormazott: String?
    public var KeszitoTanarNeve: String?
    public var Datum: String?
    public var Tipus: NUD?

    public func toModel() -> Note? {
        guard let uid = Uid, let d = KretaDate.parse(Datum) else { return nil }
        let body = Tartalom?.isEmpty == false ? Tartalom! : HTMLText.plain(TartalomFormazott)
        return Note(id: uid, title: Cim ?? "", body: body, date: d, teacher: KeszitoTanarNeve ?? "", kind: Tipus?.Leiras ?? "")
    }
}

public struct TanuloAdatlapDTO: Codable, Sendable {
    public var Uid: String?
    public var Nev: String?
    public var IntezmenyAzonosito: String?
    public var IntezmenyNev: String?
}

public struct OsztalyCsoportDTO: Codable, Sendable {
    public var Uid: String?
    public var Nev: String?
    public var IsAktiv: Bool?
    public var Tipus: String?
    public var OktatasNevelesiFeladat: NUD?
}

public struct OsztalyAtlagDTO: Codable, Sendable {
    public var Uid: String?
    public var Tantargy: TantargyDTO?
    public var TanuloAtlag: Double?
    public var OsztalyCsoportAtlag: Double?

    public func toModel() -> ClassAverage? {
        guard let t = Tantargy else { return nil }
        return ClassAverage(subjectKey: t.toSubject().key, studentAverage: TanuloAtlag, classAverage: OsztalyCsoportAtlag)
    }
}

public struct TanevRendjeDTO: Codable, Sendable {
    public var Uid: String?
    public var Datum: String?
    public var Naptipus: NUD?

    public func toModel() -> SchoolCalendarDay? {
        guard let uid = Uid, let d = KretaDate.parse(Datum) else { return nil }
        let n = (Naptipus?.Nev ?? "").folded
        let kind: CalendarDayKind
        switch n {
        case "tanitasi_nap": kind = .schoolDay
        case "tanitasi_szunet": kind = .schoolBreak
        case "tanitas_nelkuli_munkanap": kind = .noTeachingWorkday
        case "elso_tanitasi_nap": kind = .firstDay
        case "utolso_tanitasi_nap": kind = .lastDay
        case let s where s.contains("felev"): kind = .semesterEnd
        case let s where s.contains("unnep"): kind = .holiday
        default: kind = .other
        }
        return SchoolCalendarDay(id: uid, date: d, kind: kind, label: Naptipus?.Leiras ?? "")
    }
}

public struct PostaladaElemDTO: Codable, Sendable {
    public struct Tipus: Codable, Sendable { public var kod: String? }
    public struct Csatolmany: Codable, Sendable { public var azonosito: Int?; public var fajlNev: String? }
    public struct Uzenet: Codable, Sendable {
        public var azonosito: Int?
        public var kuldesDatum: String?
        public var feladoNev: String?
        public var feladoTitulus: String?
        public var targy: String?
        public var szoveg: String?
        public var csatolmanyok: [Csatolmany]?
    }
    public var azonosito: Int?
    public var isElolvasva: Bool?
    public var isToroltElem: Bool?
    public var tipus: Tipus?
    public var uzenet: Uzenet?

    public func toModel() -> Message? {
        guard let id = azonosito, let u = uzenet, isToroltElem != true else { return nil }
        if let k = tipus?.kod, k != "BEERKEZETT" { return nil }
        return Message(id: String(id), messageId: String(u.azonosito ?? id), isRead: isElolvasva ?? false, sender: u.feladoNev ?? "",
                       senderTitle: u.feladoTitulus, subject: u.targy ?? "(nincs tárgy)", sentAt: KretaDate.parse(u.kuldesDatum) ?? Date(),
                       body: u.szoveg.map(HTMLText.plain), attachmentNames: (u.csatolmanyok ?? []).compactMap(\.fajlNev))
    }
}

public struct InstituteDTO: Codable, Sendable {
    public var instituteId: Int?
    public var instituteCode: String?
    public var name: String?
    public var city: String?

    public func toModel() -> Institute? {
        guard let code = instituteCode, !code.isEmpty else { return nil }
        return Institute(code: code, name: name ?? code, city: city ?? "")
    }
}

public struct TokenResponseDTO: Codable, Sendable {
    public var access_token: String?
    public var refresh_token: String?
    public var id_token: String?
    public var expires_in: Int?
    public var token_type: String?
    public var error: String?
    public var error_description: String?
}
