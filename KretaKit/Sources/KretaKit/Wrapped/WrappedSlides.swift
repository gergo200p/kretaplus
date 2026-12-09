import Foundation

public enum WrappedSlideKind: String, Sendable, CaseIterable, Hashable {
    case intro, lessons, grades, mainCharacter, comeback, bossFight, streak, hellWeek, teacher, earlyBird, absences, personality, summary
}

/// Copy for one slide. The UI decides layout; this decides words and numbers.
public struct WrappedSlide: Sendable, Identifiable, Hashable {
    public var id: WrappedSlideKind { kind }
    public var kind: WrappedSlideKind
    /// Small top label (margin note)
    public var kicker: String
    /// The giant thing (number, grade, name)
    public var hero: String
    /// Headline lines (for kinetic type, one line per entry)
    public var lines: [String]
    /// The joke / context line
    public var punchline: String
    /// Extra small facts
    public var footnotes: [String]
}

public enum WrappedCopy {
    static func plural(_ n: Int, _ word: String) -> String { "\(n.formatted0) \(word)" }

    public static func slides(for r: WrappedReport) -> [WrappedSlide] {
        var out: [WrappedSlide] = []
        let name = r.studentFirstName
        let period: String = {
            switch r.edition {
            case .year(let y): return "\(y)"
            case .semester(let y, let h): return "\(y)/\(String(y + 1).suffix(2)) \(h == 1 ? "első" : "második") félév"
            }
        }()

        let introHero: String = {
            switch r.edition {
            case .year(let y): return "\(y)"
            case .semester(let y, let h): return "\(h == 1 ? "I." : "II.") félév \(String(y).suffix(2))/\(String(y + 1).suffix(2))"
            }
        }()
        out.append(WrappedSlide(kind: .intro, kicker: "Kréta+ \(r.edition.shortTitle)", hero: introHero,
                                lines: ["\(name),", "ez volt", "a te", "\(period.count > 4 ? "féléved" : "éved")."],
                                punchline: "Jegyek, órák, hiányzások. Minden, amit a napló tud rólad — csak viccesebben.",
                                footnotes: r.coverageNote.map { [$0] } ?? []))

        let hours = r.minutesInClass / 60
        out.append(WrappedSlide(kind: .lessons, kicker: "Ennyi órát ültél végig", hero: r.lessonsAttended.formatted0,
                                lines: ["tanóra.", "\(hours.formatted0) óra a padban."],
                                punchline: hours > 300 ? "Ez kb. \(max(1, hours / 2)) Netflix-sorozatnyi idő. Csak kevesebb cliffhangerrel."
                                                       : "Ennyi idő alatt egy tanár kétszer is elmondja, hogy „ezt írjátok le”.",
                                footnotes: ["\((Double(r.minutesInClass) / 1440).hu(1)) teljes nap, egyhuzamban"]))

        let common = r.mostCommonGrade ?? 0
        let commonCount = r.distribution[common] ?? 0
        let gradeJoke: String = {
            switch common {
            case 5: return "Az ötös nálad nem esemény, hanem szokás."
            case 4: return "A négyes a te comfort zone-od. Kényelmes, meleg, kicsit unalmas."
            case 3: return "A hármas: se nem hős, se nem bűnös. Svájc a jegyek között."
            case 2: return "Kettes. A „még épp átmentem” művészete."
            default: return "Lesz ez még jobb is. Tényleg."
            }
        }()
        out.append(WrappedSlide(kind: .grades, kicker: "Jegyek összesen", hero: r.gradeCount.formatted0,
                                lines: ["jegy került", "a naplóba.", "A kedvenced:"],
                                punchline: gradeJoke, footnotes: ["\(common)-es: \(commonCount)×", "átlag: \(r.overallAverage?.hu() ?? "–")"]))

        if let m = r.mainCharacter {
            out.append(WrappedSlide(kind: .mainCharacter, kicker: "Főszereplő tantárgy", hero: m.average.hu(),
                                    lines: [m.subject.name, "volt a te", "sorozatod."],
                                    punchline: "\(m.gradeCount) jegy, \(m.average.hu()) átlag. Ebben a tárgyban te vagy a main character, a többiek csak statiszták.",
                                    footnotes: []))
        }

        if let c = r.comeback {
            out.append(WrappedSlide(kind: .comeback, kicker: "Comeback of the year", hero: "+\((c.to - c.from).hu())",
                                    lines: [c.subject.name, "\(c.from.hu()) → \(c.to.hu())"],
                                    punchline: "Az első felében még azt hitted, ez nem a te tárgyad. A második felében bebizonyítottad, hogy de.",
                                    footnotes: []))
        } else {
            out.append(WrappedSlide(kind: .comeback, kicker: "Comeback of the year", hero: "0",
                                    lines: ["Nem volt comeback.", "Nem is kellett."],
                                    punchline: "Ahhoz, hogy visszagyere, előbb el kéne menni. Te végig itt voltál.", footnotes: []))
        }

        if let b = r.bossFight {
            let roast: String = {
                switch b.average {
                case ..<2.5: return "Ez nem tantárgy volt, hanem endgame boss. Még élsz, és ez a lényeg."
                case ..<3.3: return "\(b.subject.name): a tárgy, ami minden héten megkérdezte, biztos ezt akarod-e. Te maradtál. Respect."
                case ..<4.0: return "A legnehezebb tárgyad átlaga \(b.average.hu()). Ha ez a mélypont, a többi elég magasan van."
                default: return "A „legrosszabb” tárgyad \(b.average.hu()). Ezt mások csillagos ötösnek hívnák."
                }
            }()
            out.append(WrappedSlide(kind: .bossFight, kicker: "Boss fight", hero: b.average.hu(), lines: [b.subject.name],
                                    punchline: roast, footnotes: ["\(b.gradeCount) jegy"]))
        }

        out.append(WrappedSlide(kind: .streak, kicker: "Leghosszabb ötös-sorozat", hero: "\(r.longestFiveStreak)",
                                lines: r.longestFiveStreak >= 2 ? ["ötös egymás után.", "Megszakítás nélkül."] : ["Az ötösök", "egyedül járnak."],
                                punchline: r.longestFiveStreak >= 5 ? "Ilyenkor a tanári is suttog rólad."
                                    : r.longestFiveStreak >= 2 ? "Rövid, de intenzív. Mint egy jó szünet."
                                    : "Jövőre kettő egymás után. Megbeszéltük.",
                                footnotes: streakFootnotes(r)))

        if let hw = r.hellWeekStart {
            let n = r.hellWeekTests.count
            out.append(WrappedSlide(kind: .hellWeek, kicker: "A pokoli hét", hero: "\(n)",
                                    lines: ["számonkérés", "egyetlen héten.", KretaDate.dayLabel(hw, weekday: false) + " hete"],
                                    punchline: n >= 4 ? "Kávé, jegyzetek, pánik, ismétlés. Túlélted. Ezt már senki nem veheti el."
                                                      : "Volt húzósabb heted is az életben, de a naplóban ez volt a csúcs.",
                                    footnotes: r.hellWeekTests.map { "\(KretaDate.weekdayShort[KretaDate.weekdayIndex($0.date)]) · \($0.subject.name)" }))
        }

        if let t = r.topTeacher {
            out.append(WrappedSlide(kind: .teacher, kicker: "Aki a legtöbbször osztályzott", hero: "\(r.topTeacherCount)",
                                    lines: [t], punchline: "\(r.topTeacherCount) jegy tőle, átlagban \(r.topTeacherAverage?.hu() ?? "–"). Ő ismeri a kézírásodat a legjobban.",
                                    footnotes: []))
        }

        let earliest = r.earliestStart.map(KretaDate.time) ?? "–"
        out.append(WrappedSlide(kind: .earlyBird, kicker: "Korán kelő", hero: r.earlyLessons.formatted0,
                                lines: ["óra kezdődött", "8:00 előtt."],
                                punchline: r.earlyLessons > 20 ? "A legkorábbi \(earliest)-kor. Ilyenkor a nap még be se jelentkezett, te már igen."
                                    : r.earlyLessons > 0 ? "Néhányszor a nap előtt értél be. Ezt is tudjuk rólad."
                                    : "Egyetlen nulladik óra sem. Ezt nevezik jó órarendnek.",
                                footnotes: r.earlyLessons > 0 ? ["legkorábban: \(earliest)"] : []))

        out.append(WrappedSlide(kind: .absences, kicker: "Hiányzások", hero: r.absenceLessons.formatted0,
                                lines: ["óráról hiányoztál,", "\(r.absenceDays) napon."],
                                punchline: r.absenceLessons == 0 ? "Nulla. Ennyi erővel bérelhetnél egy padot a suliban."
                                    : r.absenceLessons < 20 ? "Pár nap, amikor az ágy erősebb volt. Megesik a legjobbakkal is."
                                    : "Volt egy időszak, amikor a teád és a takaród volt a legjobb barátod. Jobbulást utólag is.",
                                footnotes: [r.lateCount > 0 ? "késés: \(r.lateCount)×, összesen \(r.lateMinutes) perc" : "egyetlen késés sem"]))

        out.append(WrappedSlide(kind: .personality, kicker: "A suli-személyiséged", hero: r.archetype.title,
                                lines: [r.archetype.title], punchline: r.archetype.blurb, footnotes: [r.archetypeReason]))

        out.append(WrappedSlide(kind: .summary, kicker: "\(name) · \(period)", hero: r.overallAverage?.hu() ?? "–",
                                lines: ["Összegzés"],
                                punchline: "Mentsd el, oszd meg, vagy tagadd le. A tiéd.",
                                footnotes: ["\(r.lessonsAttended.formatted0) óra", "\(r.gradeCount) jegy",
                                            "főszereplő: \(r.mainCharacter?.subject.name ?? "–")", "személyiség: \(r.archetype.title)"]))
        return out
    }
}

private func streakFootnotes(_ r: WrappedReport) -> [String] {
    var out: [String] = []
    if let a = r.streakStart, let b = r.streakEnd, r.longestFiveStreak >= 2 {
        out.append("\(KretaDate.dayLabel(a, weekday: false)) – \(KretaDate.dayLabel(b, weekday: false))")
    }
    let subjects = Array(Set(r.streakSubjects)).sorted()
    if !subjects.isEmpty {
        out.append(subjects.prefix(4).joined(separator: " · ") + (subjects.count > 4 ? " · +\(subjects.count - 4)" : ""))
    }
    return out
}

extension Int {
    /// 1 234 with a thin non-breaking space, Hungarian style.
    var formatted0: String {
        let s = String(self)
        guard s.count > 3 else { return s }
        var out = ""
        for (i, ch) in s.reversed().enumerated() {
            if i > 0 && i % 3 == 0 { out.append("\u{202F}") }
            out.append(ch)
        }
        return String(out.reversed())
    }
}

public extension Int {
    var huGrouped: String { formatted0 }
}
