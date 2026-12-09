import Foundation

/// A complete fake student: two school years (the previous one and the current one up to
/// three weeks ahead), generated deterministically relative to `now`.
/// All names, schools and texts are invented.
public enum DemoData {
    public static let instituteCode = "demo-gesztenyes"
    public static let accountId = "demo"

    struct SubjectPlan {
        let name: String
        let category: String
        let teacher: String
        let room: String
        let weekly: Int
        /// skill at start of previous year → end of current
        let skillStart: Double
        let skillEnd: Double
        let noise: Double
        let topics: [String]
        let homework: [String]
    }

    static let plans: [SubjectPlan] = [
        .init(name: "Matematika", category: "matematika", teacher: "Kovács Bence", room: "204", weekly: 4, skillStart: 2.7, skillEnd: 4.5, noise: 0.7,
              topics: ["Másodfokú egyenletek", "Függvények", "Trigonometria", "Valószínűség", "Vektorok", "Logaritmus", "Sorozatok", "Koordinátageometria"],
              homework: ["Tankönyv 112/4–9.", "Gyakorló feladatlap a másodfokú egyenletekből.", "Füzetben: 3 szöveges feladat, levezetéssel.", "Oldd meg a 2. feladatsort, a megoldást ne puskázd ki a hátuljából."]),
        .init(name: "Magyar nyelv és irodalom", category: "magyar_nyelv_es_irodalom", teacher: "Szabó Réka", room: "112", weekly: 4, skillStart: 4.4, skillEnd: 4.6, noise: 0.5,
              topics: ["Petőfi Sándor lírája", "Az Ember tragédiája", "Romantika", "Érvelés", "Arany János balladái", "Mikszáth novellák", "Szövegértés"],
              homework: ["Olvasd el: Arany János — Ágnes asszony.", "Fogalmazás: 1 oldal, 'Mit jelent ma hősnek lenni?'", "Verselemzés vázlat: Szeptember végén.", "Memoriter: Nemzeti dal első 3 versszak."]),
        .init(name: "Történelem", category: "tortenelem", teacher: "Tóth Gábor", room: "115", weekly: 3, skillStart: 3.9, skillEnd: 4.1, noise: 0.6,
              topics: ["Reformkor", "1848–49", "Kiegyezés", "Ipari forradalom", "Első világháború", "Trianon"],
              homework: ["Vázlat: a kiegyezés okai, 5 pontban.", "Térképes feladat a munkafüzetben, 34. oldal.", "Évszámok: 1848–1867, kártyákon."]),
        .init(name: "Angol nyelv", category: "angol_nyelv", teacher: "Nagy Emma", room: "301", weekly: 4, skillStart: 4.7, skillEnd: 4.95, noise: 0.25,
              topics: ["Present Perfect", "Phrasal verbs", "Essay writing", "Reported speech", "Conditionals", "Listening practice"],
              homework: ["Workbook p. 46, ex. 1–4.", "Write a 150-word essay: 'My perfect weekend'.", "Learn the unit 5 vocabulary list."]),
        .init(name: "Német nyelv", category: "nemet_nyelv", teacher: "Horváth Klára", room: "302", weekly: 3, skillStart: 3.4, skillEnd: 3.8, noise: 0.7,
              topics: ["Perfekt", "Akkusativ", "Wechselpräpositionen", "Meine Familie", "Reisen"],
              homework: ["Arbeitsbuch S. 23, Übung 2–5.", "Szavak: Lektion 4, első oszlop.", "Írj 8 mondatot Perfektben a hétvégédről."]),
        .init(name: "Fizika", category: "fizika", teacher: "Varga Dénes", room: "Fizika labor", weekly: 2, skillStart: 3.0, skillEnd: 2.9, noise: 0.8,
              topics: ["Newton törvényei", "Munka és energia", "Hőtan", "Elektrosztatika", "Egyenes vonalú mozgás"],
              homework: ["Feladatgyűjtemény 2.14–2.18.", "Mérési jegyzőkönyv befejezése.", "Képletek kigyűjtése a füzet hátuljába."]),
        .init(name: "Kémia", category: "kemia", teacher: "Molnár Anna", room: "Kémia előadó", weekly: 2, skillStart: 3.6, skillEnd: 3.9, noise: 0.6,
              topics: ["Atomszerkezet", "Periódusos rendszer", "Kémiai kötések", "Sav-bázis reakciók", "Redoxi folyamatok"],
              homework: ["Munkafüzet 18. oldal.", "Rendezd az egyenleteket a feladatlapon.", "Tanuld meg az első 20 elem vegyjelét."]),
        .init(name: "Biológia", category: "biologia", teacher: "Kiss Márton", room: "Bio terem", weekly: 2, skillStart: 4.2, skillEnd: 4.4, noise: 0.5,
              topics: ["A sejt", "Genetika alapjai", "Evolúció", "Ökológia", "Az emberi test"],
              homework: ["Ábra a füzetbe: az állati sejt részei.", "Olvasd el a 9. leckét.", "Kiselőadás vázlat: egy védett magyar faj."]),
        .init(name: "Földrajz", category: "foldrajz", teacher: "Farkas Zsuzsa", room: "118", weekly: 1, skillStart: 4.4, skillEnd: 4.5, noise: 0.5,
              topics: ["Lemeztektonika", "Éghajlati övek", "Magyarország vízrajza", "Népesség"],
              homework: ["Vaktérkép: Magyarország folyói.", "Atlasz-feladat: 5 kérdés a lapon."]),
        .init(name: "Informatika", category: "informatika", teacher: "Balogh Ádám", room: "Gépterem", weekly: 2, skillStart: 4.5, skillEnd: 4.8, noise: 0.4,
              topics: ["Python alapok", "Ciklusok", "Táblázatkezelés", "Hálózatok", "Algoritmusok"],
              homework: ["Írj programot, ami kiírja az első 20 Fibonacci-számot.", "Táblázat: osztálypénz kimutatás, képletekkel."]),
        .init(name: "Testnevelés", category: "testneveles", teacher: "Papp Gergely", room: "Tornaterem", weekly: 5, skillStart: 4.5, skillEnd: 4.6, noise: 0.5,
              topics: ["Kosárlabda", "Atlétika", "Torna", "Röplabda", "Cooper-teszt"], homework: []),
        .init(name: "Ének-zene", category: "enek_zene", teacher: "Lakatos Ilona", room: "Énekterem", weekly: 1, skillStart: 4.8, skillEnd: 4.8, noise: 0.3,
              topics: ["Kodály", "Bécsi klasszika", "Népdalok"], homework: ["Tanuld meg a népdal első két versszakát."]),
        .init(name: "Osztályfőnöki", category: "osztalyfonoki", teacher: "Szabó Réka", room: "112", weekly: 1, skillStart: 0, skillEnd: 0, noise: 0,
              topics: ["Osztálykirándulás szervezése", "Pályaorientáció", "Osztályügyek"], homework: []),
    ]

    /// Bell schedule: period → (hour, minute) start; 45-minute lessons.
    static let bells: [Int: (Int, Int)] = [0: (7, 10), 1: (8, 0), 2: (8, 55), 3: (9, 50), 4: (10, 50), 5: (11, 45), 6: (12, 40), 7: (13, 35)]

    /// Weekly timetable: day index (0 = Monday) → periods → subject index into `plans`.
    static let week: [[Int: Int]] = [
        [1: 0, 2: 1, 3: 3, 4: 5, 5: 10, 6: 7],                 // hétfő
        [0: 10, 1: 2, 2: 0, 3: 4, 4: 1, 5: 9, 6: 9],             // kedd (0. óra tesi)
        [1: 3, 2: 1, 3: 6, 4: 0, 5: 2, 6: 12, 7: 11],            // szerda
        [0: 10, 1: 4, 2: 3, 3: 5, 4: 7, 5: 1, 6: 8],             // csütörtök (0. óra tesi)
        [1: 0, 2: 4, 3: 2, 4: 3, 5: 6, 6: 10],                   // péntek
    ]

    struct YearShape {
        let start: Date, end: Date, semesterEnd: Date
        let breaks: [(String, Date, Date)]
    }

    static func shape(forYearStarting y: Int) -> YearShape {
        let firstMonday: Date = {
            var d = KretaDate.make(y, 9, 1)
            while KretaDate.weekdayIndex(d) > 4 { d = KretaDate.addDays(1, to: d) }
            return d
        }()
        return YearShape(start: firstMonday, end: KretaDate.make(y + 1, 6, 19), semesterEnd: KretaDate.make(y + 1, 1, 23),
                         breaks: [("Őszi szünet", KretaDate.make(y, 10, 23), KretaDate.make(y, 11, 2)),
                                  ("Téli szünet", KretaDate.make(y, 12, 22), KretaDate.make(y + 1, 1, 2)),
                                  ("Tavaszi szünet", KretaDate.make(y + 1, 4, 2), KretaDate.make(y + 1, 4, 10))])
    }

    static func isBreak(_ d: Date, _ s: YearShape) -> Bool {
        s.breaks.contains { d >= KretaDate.startOfDay($0.1) && d <= KretaDate.startOfDay($0.2) }
    }

    public static func snapshot(now: Date = Date()) -> Snapshot {
        var rng = SeededRandom(seed: 20261209)
        let cal = KretaDate.calendar
        let currentYearStart = KretaDate.components(BreakCountdown.schoolYear(containing: now).lowerBound).year ?? 2026
        let shapes = [shape(forYearStarting: currentYearStart - 1), shape(forYearStarting: currentYearStart)]
        let horizon = KretaDate.addDays(21, to: KretaDate.startOfDay(now))
        let overallStart = shapes[0].start
        let totalSpan = max(1, shapes[1].end.timeIntervalSince(overallStart))

        let subjects = plans.map { Subject(id: "demo-\($0.category)", name: $0.name, category: $0.category) }

        var lessons: [Lesson] = []
        var calendar: [SchoolCalendarDay] = []
        var schoolDays: [Date] = []

        for (yi, s) in shapes.enumerated() {
            calendar.append(SchoolCalendarDay(id: "cal-first-\(yi)", date: s.start, kind: .firstDay, label: "Első tanítási nap"))
            calendar.append(SchoolCalendarDay(id: "cal-last-\(yi)", date: s.end, kind: .lastDay, label: "Utolsó tanítási nap"))
            calendar.append(SchoolCalendarDay(id: "cal-sem-\(yi)", date: s.semesterEnd, kind: .semesterEnd, label: "Első félév vége"))
            for b in s.breaks {
                var d = KretaDate.startOfDay(b.1); var i = 0
                while d <= b.2 {
                    calendar.append(SchoolCalendarDay(id: "cal-\(yi)-\(b.0)-\(i)", date: d, kind: .schoolBreak, label: b.0))
                    d = KretaDate.addDays(1, to: d); i += 1
                }
            }
            var d = s.start
            while d <= min(s.end, horizon) {
                let wd = KretaDate.weekdayIndex(d)
                if wd < 5 && !isBreak(d, s) {
                    schoolDays.append(d)
                    for (period, si) in week[wd].sorted(by: { $0.key < $1.key }) {
                        let p = plans[si]
                        let (h, m) = bells[period]!
                        let start = cal.date(bySettingHour: h, minute: m, second: 0, of: d)!
                        let end = start.addingTimeInterval(45 * 60)
                        let id = "L-\(KretaDate.queryString(d))-\(period)"
                        let roll = Double.random(in: 0..<1, using: &rng)
                        var state = LessonState.normal
                        var sub: String? = nil
                        if roll < 0.018 { state = .cancelled } else if roll < 0.055 {
                            sub = rng.pick(plans.map(\.teacher).filter { $0 != p.teacher })
                        }
                        let topic = p.topics[Int(Double(lessons.count) / 7).quotientAndRemainder(dividingBy: p.topics.count).remainder]
                        lessons.append(Lesson(id: id, date: d, start: start, end: end, subject: subjects[si], name: p.name, number: period,
                                              teacher: p.teacher, substituteTeacher: sub, room: p.room, topic: topic, state: state,
                                              presence: start < now ? "Jelenlet" : nil))
                    }
                }
                d = KretaDate.addDays(1, to: d)
            }
        }

        // Make the demo "today" lively: if today is a school day, one substitution + one cancellation.
        let todayIdx = lessons.indices.filter { KretaDate.isSameDay(lessons[$0].start, now) }
        if todayIdx.count >= 5 {
            lessons[todayIdx[3]].substituteTeacher = "Fekete Orsolya"
            lessons[todayIdx[3]].state = .normal
            lessons[todayIdx[todayIdx.count - 1]].state = .cancelled
            lessons[todayIdx[todayIdx.count - 1]].substituteTeacher = nil
        }

        // Maths gets a real comeback arc (drives the Comeback slide and "A Comeback Kid"):
        // stuck around 2.7 until a spring pivot, then a quick climb to ~4.6.
        let nowYear = KretaDate.components(now).year ?? 2026
        let pivot = min(KretaDate.make(nowYear, 4, 15), now.addingTimeInterval(-100 * 86400))
        func skill(_ p: SubjectPlan, at d: Date) -> Double {
            if p.category == "matematika" {
                let x = d.timeIntervalSince(pivot) / (21 * 86400)
                return p.skillStart + (p.skillEnd + 0.1 - p.skillStart) / (1 + exp(-x))
            }
            let f = d.timeIntervalSince(overallStart) / totalSpan
            return p.skillStart + (p.skillEnd - p.skillStart) * min(1, max(0, f))
        }
        func gradeValue(_ p: SubjectPlan, _ d: Date, bonus: Double = 0) -> Int {
            let u1 = Double.random(in: 0.0001..<1, using: &rng), u2 = Double.random(in: 0..<1, using: &rng)
            let n = sqrt(-2 * log(u1)) * cos(2 * .pi * u2)
            return min(5, max(1, Int((skill(p, at: d) + bonus + n * p.noise).rounded())))
        }

        // Announced tests: témazáró every ~6 weeks for 2+ hour subjects, plus a hell week.
        var tests: [AnnouncedTest] = []
        var grades: [Grade] = []
        var homework: [Homework] = []
        let gradeModes = ["Szóbeli felelet", "Írásbeli röpdolgozat", "Házi dolgozat", "Órai munka", "Projektmunka", "Írásbeli dolgozat"]

        for (si, p) in plans.enumerated() where p.skillStart > 0 {
            let subjLessons = lessons.filter { $0.subject?.id == subjects[si].id && !$0.isCancelled }
            guard !subjLessons.isEmpty else { continue }
            // Tests
            if p.weekly >= 2 {
                var i = 9 + Int.random(in: 0..<5, using: &rng)
                var n = 0
                while i < subjLessons.count {
                    let l = subjLessons[i]
                    let big = n % 2 == 0
                    let topic = p.topics[n % p.topics.count]
                    let t = AnnouncedTest(id: "T-\(si)-\(n)", date: KretaDate.startOfDay(l.start), announcedAt: KretaDate.addDays(-8, to: l.start),
                                          subject: subjects[si], topic: topic, mode: big ? "Témazáró dolgozat" : "Írásbeli dolgozat",
                                          teacher: p.teacher, lessonNumber: l.number)
                    tests.append(t)
                    if l.start < now {
                        let v = gradeValue(p, l.start, bonus: big ? -0.15 : 0)
                        grades.append(Grade(id: "G-T-\(si)-\(n)", date: KretaDate.addDays(3, to: l.start), recordedAt: KretaDate.addDays(3, to: l.start),
                                            subject: subjects[si], topic: topic, mode: big ? "Írásbeli témazáró dolgozat" : "Írásbeli dolgozat",
                                            type: .midYear, value: v, textValue: "\(v)", weightPercent: big ? 200 : 100, teacher: p.teacher))
                    }
                    i += p.weekly * 3 + Int.random(in: 0..<p.weekly * 2, using: &rng)
                    n += 1
                }
            }
            // Other grades: roughly one every 2.2 weeks per weekly hour… capped
            let every = max(3, Int(Double(subjLessons.count) / Double(max(6, p.weekly * 9))))
            var j = Int.random(in: 1..<every, using: &rng)
            var k = 0
            while j < subjLessons.count && subjLessons[j].start < now {
                let l = subjLessons[j]
                let v = gradeValue(p, l.start)
                grades.append(Grade(id: "G-\(si)-\(k)", date: l.start, recordedAt: l.end.addingTimeInterval(3600 * Double(Int.random(in: 1..<30, using: &rng))),
                                    subject: subjects[si], topic: l.topic, mode: rng.pick(gradeModes), type: .midYear, value: v,
                                    textValue: "\(v)", weightPercent: 100, teacher: rng.chance(0.08) ? "Fekete Orsolya" : p.teacher))
                j += every + Int.random(in: -1...2, using: &rng)
                k += 1
            }
            // Homework: ~30% of lessons get homework due at the next lesson of the subject
            if !p.homework.isEmpty {
                for (idx, l) in subjLessons.enumerated() where idx + 1 < subjLessons.count && rng.chance(0.3) {
                    let due = subjLessons[idx + 1]
                    guard due.start > KretaDate.addDays(-45, to: now) else { continue }
                    homework.append(Homework(id: "H-\(si)-\(idx)", subject: subjects[si], teacher: p.teacher, text: rng.pick(p.homework),
                                             postedAt: l.start, dueAt: KretaDate.startOfDay(due.start)))
                }
            }
            // Half-year grade (previous year's first semester)
            let sem = shapes[0].semesterEnd
            if sem < now {
                let prior = grades.filter { $0.subject.id == subjects[si].id && $0.date < sem }
                if let avg = Averages.weighted(prior) {
                    let v = Averages.rounded(avg)
                    grades.append(Grade(id: "G-HY-\(si)", date: sem, recordedAt: sem, subject: subjects[si], topic: nil, mode: nil, type: .halfYear,
                                        value: v, textValue: "\(v)", weightPercent: 0, teacher: p.teacher))
                }
            }
        }

        // Hell week in the current school year: the 3rd week of November, if it is in the past, else in March of the previous year.
        let hellAnchor: Date = {
            let nov = KretaDate.make(currentYearStart, 11, 17)
            return nov < now ? nov : KretaDate.make(currentYearStart, 3, 16)
        }()
        for (n, si) in [0, 2, 5, 4, 6].enumerated() {
            let day = KretaDate.addDays(n, to: KretaDate.startOfWeek(hellAnchor))
            if let l = lessons.first(where: { KretaDate.isSameDay($0.start, day) && $0.subject?.id == subjects[si].id }) ?? lessons.first(where: { KretaDate.isSameDay($0.start, day) }) {
                let subj = l.subject ?? subjects[si]
                let pi = plans.firstIndex { $0.name == subj.name } ?? si
                tests.removeAll { KretaDate.isSameDay($0.date, day) && $0.subject.id == subj.id }
                grades.removeAll { $0.id.hasPrefix("G-T-") && $0.subject.id == subj.id && KretaDate.isSameDay($0.date, KretaDate.addDays(3, to: day)) }
                tests.append(AnnouncedTest(id: "T-HELL-\(n)", date: day, announcedAt: KretaDate.addDays(-10, to: day), subject: subj,
                                           topic: plans[pi].topics.last ?? "", mode: "Témazáró dolgozat", teacher: plans[pi].teacher, lessonNumber: l.number))
                if day < now {
                    let v = gradeValue(plans[pi], day, bonus: -0.4)
                    grades.append(Grade(id: "G-HELL-\(n)", date: KretaDate.addDays(2, to: day), recordedAt: KretaDate.addDays(2, to: day), subject: subj,
                                        topic: plans[pi].topics.last, mode: "Írásbeli témazáró dolgozat", type: .midYear, value: v, textValue: "\(v)",
                                        weightPercent: 200, teacher: plans[pi].teacher))
                }
            }
        }

        // Guarantee a test tomorrow-ish and two fresh grades for Today.
        if let next = lessons.first(where: { $0.start > KretaDate.addDays(1, to: KretaDate.startOfDay(now)) && $0.subject?.category == "fizika" && !$0.isCancelled }) {
            tests.removeAll { KretaDate.isSameDay($0.date, next.start) && $0.subject.category == "fizika" }
            tests.append(AnnouncedTest(id: "T-NEXT", date: KretaDate.startOfDay(next.start), announcedAt: KretaDate.addDays(-6, to: now), subject: next.subject!,
                                       topic: "Munka és energia", mode: "Témazáró dolgozat", teacher: "Varga Dénes", lessonNumber: next.number))
        }
        if let next2 = lessons.first(where: { $0.start > KretaDate.addDays(4, to: now) && $0.subject?.category == "tortenelem" && !$0.isCancelled }) {
            tests.append(AnnouncedTest(id: "T-NEXT2", date: KretaDate.startOfDay(next2.start), announcedAt: KretaDate.addDays(-3, to: now), subject: next2.subject!,
                                       topic: "Kiegyezés", mode: "Írásbeli dolgozat", teacher: "Tóth Gábor", lessonNumber: next2.number))
        }
        // A proper five-streak: 11 fives in a row in the October before "now" (or the one before that).
        do {
            let octYear = KretaDate.make(nowYear, 11, 1) < now ? nowYear : nowYear - 1
            let from = KretaDate.make(octYear, 10, 1), to = KretaDate.make(octYear, 11, 1)
            let ordered = grades.indices
                .filter { grades[$0].date >= from && grades[$0].date < to && grades[$0].type == .midYear && grades[$0].value != nil }
                .sorted { grades[$0].date == grades[$1].date ? grades[$0].id < grades[$1].id : grades[$0].date < grades[$1].date }
            for i in ordered.dropFirst(2).prefix(11) { grades[i].value = 5; grades[i].textValue = "5" }
        }

        // Only the hand-placed "new" grades may look recent; nothing may be in the future.
        grades.removeAll { $0.recordedAt > now.addingTimeInterval(-36 * 3600) || $0.date > now }
        let recent: [(Int, Int, String)] = [(0, 5, "Írásbeli dolgozat"), (3, 5, "Szóbeli felelet"), (5, 3, "Írásbeli röpdolgozat")]
        for (n, r) in recent.enumerated() {
            let when = now.addingTimeInterval(-Double(n + 1) * 5400 - 1800)
            grades.append(Grade(id: "G-NEW-\(n)", date: KretaDate.startOfDay(when), recordedAt: when, subject: subjects[r.0],
                                topic: plans[r.0].topics.first, mode: r.2, type: .midYear, value: r.1, textValue: "\(r.1)",
                                weightPercent: 100, teacher: plans[r.0].teacher))
        }

        // Absences: a flu week in February of the previous school year, plus lates and a few single days.
        var absences: [Absence] = []
        let fluStart = KretaDate.startOfWeek(KretaDate.make(currentYearStart, 2, 9))
        let fluDays = (0..<4).map { KretaDate.addDays($0, to: fluStart) }
        var singleDays = [KretaDate.make(currentYearStart - 1, 11, 6), KretaDate.make(currentYearStart, 5, 4), KretaDate.make(currentYearStart, 10, 13)]
        singleDays = singleDays.filter { $0 < now }
        for (i, l) in lessons.enumerated() where l.start < now && !l.isCancelled {
            let isFlu = fluDays.contains { KretaDate.isSameDay($0, l.start) }
            let isSingle = singleDays.contains { KretaDate.isSameDay($0, l.start) }
            if isFlu || isSingle {
                absences.append(Absence(id: "A-\(i)", subject: l.subject, date: KretaDate.startOfDay(l.start), lessonStart: l.start, lessonEnd: l.end,
                                        lessonNumber: l.number, kind: .absence, justification: isFlu ? .justified : (rng.chance(0.5) ? .justified : .pending),
                                        justificationType: isFlu ? "Orvosi igazolás" : "Szülői igazolás", minutesLate: nil, teacher: l.teacher))
                lessons[i].presence = "Hianyzas"
            } else if l.number == 0 && rng.chance(0.09) {
                let mins = Int.random(in: 3...14, using: &rng)
                absences.append(Absence(id: "A-\(i)", subject: l.subject, date: KretaDate.startOfDay(l.start), lessonStart: l.start, lessonEnd: l.end,
                                        lessonNumber: l.number, kind: .late, justification: .unjustified, justificationType: nil,
                                        minutesLate: mins, teacher: l.teacher))
            }
        }

        let messages: [Message] = [
            Message(id: "M1", messageId: "M1", isRead: false, sender: "Szabó Réka", senderTitle: "osztályfőnök", subject: "Osztálykirándulás — befizetés péntekig",
                    sentAt: now.addingTimeInterval(-3 * 3600), body: "Kedves 10.B!\n\nA tavaszi osztálykirándulás előlegét (15 000 Ft) péntekig kérem befizetni az osztálypénz-felelősnél. A szülői beleegyező nyilatkozatot is ekkor hozzátok.\n\nSzabó Réka", attachmentNames: ["nyilatkozat.pdf"]),
            Message(id: "M2", messageId: "M2", isRead: false, sender: "Varga Dénes", senderTitle: "fizikatanár", subject: "Témazáró: munka és energia",
                    sentAt: now.addingTimeInterval(-26 * 3600), body: "A témazáró anyaga: a tankönyv 4. fejezete (munka, teljesítmény, mechanikai energia, energiamegmaradás). Számológépet hozzatok! Képletgyűjteményt nem lehet használni.", attachmentNames: []),
            Message(id: "M3", messageId: "M3", isRead: true, sender: "Gesztenyés Gimnázium titkárság", senderTitle: nil, subject: "Téli szünet időpontja",
                    sentAt: now.addingTimeInterval(-4 * 86400), body: "A téli szünet előtti utolsó tanítási nap december 19. (péntek). A szünet utáni első tanítási nap január 5. (hétfő).", attachmentNames: []),
            Message(id: "M4", messageId: "M4", isRead: true, sender: "Nagy Emma", senderTitle: "angoltanár", subject: "Speaking competition",
                    sentAt: now.addingTimeInterval(-9 * 86400), body: "Lili, szeretnélek benevezni a kerületi angol szóbeli versenyre. Beszéljünk róla a jövő heti órán!", attachmentNames: []),
            Message(id: "M5", messageId: "M5", isRead: true, sender: "Papp Gergely", senderTitle: "testnevelő", subject: "Cooper-teszt időpont",
                    sentAt: now.addingTimeInterval(-15 * 86400), body: "A Cooper-teszt jövő csütörtökön lesz a 0. órában. Sportcipő kötelező.", attachmentNames: []),
            Message(id: "M6", messageId: "M6", isRead: true, sender: "Balogh Ádám", senderTitle: "informatikatanár", subject: "Python projekt leadás",
                    sentAt: now.addingTimeInterval(-22 * 86400), body: "A projekteket a Classroomba töltsétek fel, határidő vasárnap éjfél.", attachmentNames: ["projekt_leiras.pdf"]),
        ]
        let notes: [Note] = [
            Note(id: "N1", title: "Dicséret", body: "Kiemelkedő teljesítmény a kerületi angol versenyen.", date: KretaDate.addDays(-40, to: now), teacher: "Nagy Emma", kind: "Szaktanári dicséret"),
            Note(id: "N2", title: "Felszerelés", body: "Fizika órán nem volt nála a munkafüzet.", date: KretaDate.addDays(-63, to: now), teacher: "Varga Dénes", kind: "Szaktanári figyelmeztetés"),
        ]

        let classAverages = plans.enumerated().compactMap { si, p -> ClassAverage? in
            guard p.skillStart > 0 else { return nil }
            let mine = Averages.weighted(grades.filter { $0.subject.id == subjects[si].id && $0.date >= shapes[1].start })
            return ClassAverage(subjectKey: subjects[si].key, studentAverage: mine, classAverage: min(4.8, max(2.4, (mine ?? 3.8) - 0.35 + Double(si % 3) * 0.12)))
        }

        return Snapshot(student: Student(name: "Fazekas Lili", schoolName: "Gesztenyés Gimnázium", instituteCode: instituteCode, className: "10.B"),
                        grades: grades.sorted { $0.date > $1.date }, lessons: lessons.sorted { $0.start < $1.start },
                        tests: tests.sorted { $0.date < $1.date }, homework: homework.sorted { $0.dueAt < $1.dueAt },
                        absences: absences.sorted { $0.date > $1.date }, notes: notes, messages: messages, calendar: calendar,
                        classAverages: classAverages, fetchedAt: now)
    }
}
