import SwiftUI
import KretaKit

struct SlidePalette {
    var bg: Color
    var fg: Color
    var accent: Color

    static func h(_ v: UInt32) -> Color { SubjectPalette.hex(v) }

    /// DESIGN.md §4 — one bold pairing per slide.
    static func forSlide(_ kind: WrappedSlideKind, archetype: Archetype) -> SlidePalette {
        switch kind {
        case .intro: return .init(bg: h(0x121110), fg: h(0xF2EDE3), accent: h(0xE5322D))
        case .lessons: return .init(bg: h(0xFF6A13), fg: h(0x121110), accent: h(0xF2EDE3))
        case .grades: return .init(bg: h(0xF2EDE3), fg: h(0x121110), accent: h(0xE5322D))
        case .mainCharacter: return .init(bg: h(0x1F3D2B), fg: h(0xB6F23D), accent: h(0xF2EDE3))
        case .comeback: return .init(bg: h(0xF4E04D), fg: h(0x121110), accent: h(0x2346D8))
        case .bossFight: return .init(bg: h(0x2A0F0E), fg: h(0xFF8FA3), accent: h(0xE5322D))
        case .streak: return .init(bg: h(0x2346D8), fg: h(0xF2EDE3), accent: h(0xF4E04D))
        case .hellWeek: return .init(bg: h(0x121110), fg: h(0xF4E04D), accent: h(0xE5322D))
        case .teacher: return .init(bg: h(0x3DDC97), fg: h(0x121110), accent: h(0x121110))
        case .earlyBird: return .init(bg: h(0x0E2233), fg: h(0xFFC93C), accent: h(0x2EC4E6))
        case .absences: return .init(bg: h(0xF15BB5), fg: h(0x121110), accent: h(0xF2EDE3))
        case .personality: return archetypePalette(archetype)
        case .summary: return .init(bg: h(0xF2EDE3), fg: h(0x121110), accent: h(0xE5322D))
        }
    }

    static func archetypePalette(_ a: Archetype) -> SlidePalette {
        switch a {
        case .hajrazo: return .init(bg: h(0xFF6A13), fg: h(0x121110), accent: h(0xF2EDE3))
        case .stabilOtos: return .init(bg: h(0x2346D8), fg: h(0xF2EDE3), accent: h(0xF4E04D))
        case .comebackKid: return .init(bg: h(0xF4E04D), fg: h(0x121110), accent: h(0xE5322D))
        case .csendesZseni: return .init(bg: h(0x0E2233), fg: h(0x3DDC97), accent: h(0xF2EDE3))
        case .kaoszmagus: return .init(bg: h(0xF15BB5), fg: h(0x121110), accent: h(0xB6F23D))
        case .tulelo: return .init(bg: h(0x2A0F0E), fg: h(0xFF8FA3), accent: h(0xF2EDE3))
        }
    }
}

/// One slide, full bleed. Layout is editorial: kicker in the margin, hero oversized and bleeding,
/// headline lines left-aligned, punchline at the bottom.
struct SlideView: View {
    let slide: WrappedSlide
    let report: WrappedReport
    let palette: SlidePalette
    var ns: Namespace.ID?

    var body: some View {
        ZStack(alignment: .topLeading) {
            SlideMesh(palette: palette)
            GridPaper(spacing: 22, color: palette.fg.opacity(0.07), margin: false).ignoresSafeArea()
            content
                .padding(.horizontal, 28)
                .padding(.top, 70)
                .padding(.bottom, 40)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        }
    }

    @ViewBuilder private var content: some View {
        switch slide.kind {
        case .intro: IntroSlide(slide: slide, p: palette)
        case .lessons: LessonsSlide(slide: slide, report: report, p: palette)
        case .grades: GradesSlide(slide: slide, report: report, p: palette)
        case .mainCharacter: MainCharacterSlide(slide: slide, report: report, p: palette)
        case .comeback: ComebackSlide(slide: slide, report: report, p: palette)
        case .bossFight: BossSlide(slide: slide, report: report, p: palette)
        case .streak: StreakSlide(slide: slide, report: report, p: palette)
        case .hellWeek: HellWeekSlide(slide: slide, report: report, p: palette)
        case .teacher: TeacherSlide(slide: slide, report: report, p: palette)
        case .earlyBird: EarlyBirdSlide(slide: slide, report: report, p: palette)
        case .absences: AbsenceSlide(slide: slide, report: report, p: palette)
        case .personality: PersonalitySlide(slide: slide, report: report, p: palette)
        case .summary: SummarySlide(slide: slide, report: report, p: palette)
        }
    }
}

// MARK: Shared pieces

struct Kicker: View {
    var text: String
    var p: SlidePalette
    var body: some View {
        Text(text)
            .font(KFont.note(13)).tracking(1.4).textCase(.uppercase)
            .foregroundStyle(p.bg)
            .padding(.horizontal, 8).padding(.vertical, 4)
            .background(p.fg)
            .rotationEffect(.degrees(-2))
    }
}

struct Punchline: View {
    var text: String
    var p: SlidePalette
    var delay: Double = 1.4
    var body: some View {
        Appear(delay: delay) { on in
            Text(text)
                .font(.system(size: 19, weight: .semibold))
                .foregroundStyle(p.fg)
                .fixedSize(horizontal: false, vertical: true)
                .opacity(on ? 1 : 0)
                .offset(y: on ? 0 : 12)
        }
    }
}

struct Footnotes: View {
    var notes: [String]
    var p: SlidePalette
    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            ForEach(notes, id: \.self) { n in Text(n).font(KFont.note(13)).tracking(0.8).foregroundStyle(p.fg.opacity(0.75)) }
        }
    }
}

// MARK: Slides

struct IntroSlide: View {
    let slide: WrappedSlide; let p: SlidePalette
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Kicker(text: slide.kicker, p: p)
            Spacer(minLength: 20)
            KineticText(text: slide.lines.joined(separator: "\n"), font: KFont.condensed(92), color: p.fg, perGlyph: true, duration: 1.3)
                .lineSpacing(-18)
                .fixedSize(horizontal: false, vertical: true)
            ZStack(alignment: .leading) {
                Text(slide.hero).font(KFont.condensed(170)).foregroundStyle(p.accent)
                    .lineLimit(1).minimumScaleFactor(0.4)
                    .offset(x: -6)
            }
            .padding(.top, -10)
            Spacer(minLength: 16)
            Punchline(text: slide.punchline, p: p, delay: 1.6)
            Footnotes(notes: slide.footnotes, p: p).padding(.top, 8)
        }
    }
}

struct LessonsSlide: View {
    let slide: WrappedSlide; let report: WrappedReport; let p: SlidePalette
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Kicker(text: slide.kicker, p: p)
            Spacer()
            CountUp(target: report.lessonsAttended, font: KFont.condensed(210), color: p.fg)
                .offset(x: -8)
                .frame(maxWidth: .infinity, alignment: .leading)
            KineticText(text: slide.lines.joined(separator: "\n"), font: KFont.display(40), color: p.fg, delay: 0.9)
            Appear(delay: 2.1) { on in
                Text(slide.footnotes.first ?? "")
                    .font(KFont.note(14)).tracking(1).textCase(.uppercase)
                    .foregroundStyle(p.accent)
                    .padding(.horizontal, 8).padding(.vertical, 4)
                    .background(p.fg)
                    .rotationEffect(.degrees(on ? 3 : 14))
                    .scaleEffect(on ? 1 : 1.5)
                    .opacity(on ? 1 : 0)
            }
            .padding(.top, 14)
            Spacer()
            Punchline(text: slide.punchline, p: p, delay: 2.0)
        }
    }
}

struct GradesSlide: View {
    let slide: WrappedSlide; let report: WrappedReport; let p: SlidePalette
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Kicker(text: slide.kicker, p: p)
            HStack(alignment: .firstTextBaseline, spacing: 8) {
                CountUp(target: report.gradeCount, font: KFont.condensed(150), color: p.fg, duration: 1.2)
                KineticText(text: "jegy", font: KFont.display(36), color: p.fg, delay: 0.6)
            }
            .padding(.top, 16)
            KineticText(text: "A kedvenced:", font: KFont.display(30), color: p.fg, delay: 1.2)
            HStack(alignment: .center, spacing: 22) {
                Appear(delay: 1.9, haptic: { Haptics.shared.pen() }) { on in
                    ZStack {
                        Text("\(report.mostCommonGrade ?? 0)").font(KFont.condensed(200)).foregroundStyle(p.accent)
                        PenCircle(seed: 5).trim(from: 0, to: on ? 1 : 0)
                            .stroke(p.accent, style: StrokeStyle(lineWidth: 7, lineCap: .round))
                            .frame(width: 200, height: 210)
                            .animation(.timingCurve(0.65, 0, 0.35, 1, duration: 0.6), value: on)
                    }
                }
                // tally per grade
                VStack(alignment: .leading, spacing: 6) {
                    ForEach((1...5).reversed(), id: \.self) { v in
                        let c = report.distribution[v] ?? 0
                        let maxC = max(1, report.distribution.values.max() ?? 1)
                        Appear(delay: 1.4 + Double(5 - v) * 0.08) { on in
                            HStack(spacing: 6) {
                                Text("\(v)").font(KFont.condensed(20)).foregroundStyle(p.fg).frame(width: 14)
                                Rectangle().fill(v == report.mostCommonGrade ? p.accent : p.fg.opacity(0.75))
                                    .frame(width: on ? max(3, 62 * CGFloat(c) / CGFloat(maxC)) : 0, height: 12)
                                Text("\(c)").font(.caption.monospacedDigit().weight(.semibold)).foregroundStyle(p.fg.opacity(0.7))
                                    .fixedSize()
                            }
                        }
                    }
                }
            }
            Spacer()
            Punchline(text: slide.punchline, p: p, delay: 2.4)
            Footnotes(notes: Array(slide.footnotes.suffix(1)), p: p).padding(.top, 6)
        }
    }
}

struct MainCharacterSlide: View {
    let slide: WrappedSlide; let report: WrappedReport; let p: SlidePalette
    var body: some View {
        let subject = report.mainCharacter?.subject
        VStack(alignment: .leading, spacing: 0) {
            Kicker(text: slide.kicker, p: p)
            Spacer()
            Appear(delay: 0.5, haptic: { Haptics.shared.thud() }) { on in
                Text(subject?.name ?? "")
                    .font(KFont.condensed(84))
                    .foregroundStyle(subject.map { SubjectPalette.onColor($0.key) } ?? p.bg)
                    .lineLimit(2).minimumScaleFactor(0.5)
                    .padding(.horizontal, 12).padding(.vertical, 6)
                    .background(subject.map { SubjectPalette.color($0.key) } ?? p.fg)
                    .rotationEffect(.degrees(on ? -4 : -12))
                    .scaleEffect(on ? 1 : 1.6)
                    .opacity(on ? 1 : 0)
                    .shadow(color: .black.opacity(0.45), radius: 0, x: 3, y: 5)
            }
            KineticText(text: "volt a te\nsorozatod.", font: KFont.display(40), color: p.fg, delay: 1.0)
                .padding(.top, 18)
            HStack(alignment: .firstTextBaseline) {
                Spacer()
                ZStack(alignment: .topLeading) {
                    // Halftone print ghost (static) behind the live count-up.
                    Text(slide.hero).font(KFont.condensed(150)).foregroundStyle(p.accent.opacity(0.55))
                        .halftone(3)
                        .offset(x: 7, y: 7)
                    CountUp(target: Int(((report.mainCharacter?.average ?? 0) * 100).rounded()), font: KFont.condensed(150), color: p.fg,
                            duration: 1.0, delay: 1.3, format: { String(format: "%.2f", Double($0) / 100).replacingOccurrences(of: ".", with: ",") })
                }
            }
            Spacer()
            Punchline(text: slide.punchline, p: p, delay: 2.4)
        }
    }
}

struct ComebackSlide: View {
    let slide: WrappedSlide; let report: WrappedReport; let p: SlidePalette
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Kicker(text: slide.kicker, p: p)
            Spacer()
            if let c = report.comeback {
                Text(c.subject.name).font(KFont.display(44)).foregroundStyle(p.fg).lineLimit(2).minimumScaleFactor(0.5)
                ZStack(alignment: .topLeading) {
                    VStack(alignment: .leading, spacing: 0) {
                        Text(c.from.hu()).font(KFont.condensed(64)).foregroundStyle(p.fg.opacity(0.45))
                            .overlay { DrawOn(shape: PenLine(seed: 2), color: p.accent, lineWidth: 5, duration: 0.4, delay: 0.5) }
                        Spacer().frame(height: 70)
                        HStack {
                            Spacer()
                            Text(c.to.hu()).font(KFont.condensed(150)).foregroundStyle(p.fg)
                        }
                    }
                    DrawOn(shape: PenArrow(), color: p.accent, lineWidth: 7, duration: 0.9, delay: 0.8)
                        .frame(width: 170, height: 120)
                        .offset(x: 70, y: 40)
                }
                Appear(delay: 1.8, haptic: { Haptics.shared.thud() }) { on in
                    Text(slide.hero).font(KFont.condensed(46)).foregroundStyle(p.bg)
                        .padding(.horizontal, 10).background(p.accent)
                        .rotationEffect(.degrees(on ? -3 : 10)).scaleEffect(on ? 1 : 2).opacity(on ? 1 : 0)
                }
            } else {
                KineticText(text: slide.lines.joined(separator: "\n"), font: KFont.condensed(72), color: p.fg, perGlyph: true)
            }
            Spacer()
            Punchline(text: slide.punchline, p: p, delay: 2.2)
        }
    }
}

struct BossSlide: View {
    let slide: WrappedSlide; let report: WrappedReport; let p: SlidePalette
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Kicker(text: slide.kicker, p: p)
            Spacer()
            Text("LEVEL 99").font(KFont.note(14)).tracking(4).foregroundStyle(p.accent)
            Appear(delay: 0.4, haptic: { Haptics.shared.thud() }) { on in
                Text(report.bossFight?.subject.name ?? "")
                    .font(KFont.condensed(96)).foregroundStyle(p.fg)
                    .lineLimit(2).minimumScaleFactor(0.45)
                    .offset(x: on ? 0 : -400)
                    .rotationEffect(.degrees(on ? 0 : -8))
            }
            // HP bar = average out of 5
            let avg = report.bossFight?.average ?? 0
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text("HP").font(KFont.note(13)).foregroundStyle(p.fg)
                    Spacer()
                    Text("\(avg.hu()) / 5").font(KFont.condensed(26)).foregroundStyle(p.fg)
                }
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Rectangle().stroke(p.fg, lineWidth: 2)
                        Appear(delay: 1.0, animation: .easeOut(duration: 1.0)) { on in
                            Rectangle().fill(p.accent).frame(width: on ? geo.size.width * CGFloat(avg / 5) : geo.size.width).padding(3)
                        }
                    }
                }
                .frame(height: 26)
            }
            .padding(.top, 18)
            Spacer()
            Punchline(text: slide.punchline, p: p, delay: 2.0)
            Footnotes(notes: slide.footnotes, p: p).padding(.top, 6)
        }
    }
}

struct StreakSlide: View {
    let slide: WrappedSlide; let report: WrappedReport; let p: SlidePalette
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Kicker(text: slide.kicker, p: p)
            CountUp(target: report.longestFiveStreak, font: KFont.condensed(220), color: p.accent, duration: 0.8, delay: 0.3)
                .offset(x: -6)
                .padding(.top, 10)
            KineticText(text: slide.lines.joined(separator: "\n"), font: KFont.display(34), color: p.fg, delay: 0.7)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.top, -14)
            // a row of circled fives
            let n = min(report.longestFiveStreak, 18)
            LazyVGrid(columns: Array(repeating: GridItem(.fixed(48), spacing: 6), count: 6), alignment: .leading, spacing: 6) {
                ForEach(0..<n, id: \.self) { i in
                    Appear(delay: 1.0 + Double(i) * 0.08, haptic: i < 12 ? tickHaptic : nil) { on in
                        ZStack {
                            Text("5").font(KFont.condensed(34)).foregroundStyle(p.fg)
                            PenCircle(seed: i).stroke(p.accent, lineWidth: 2.5).frame(width: 40, height: 42)
                        }
                        .rotationEffect(.degrees(Double((i * 37) % 17) - 8))
                        .scaleEffect(on ? 1 : 0.2)
                        .opacity(on ? 1 : 0)
                    }
                }
            }
            .padding(.top, 14)
            Spacer()
            Footnotes(notes: slide.footnotes, p: p)
            Punchline(text: slide.punchline, p: p, delay: 2.4).padding(.top, 8)
        }
    }
}

struct HellWeekSlide: View {
    let slide: WrappedSlide; let report: WrappedReport; let p: SlidePalette
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Kicker(text: slide.kicker, p: p)
            HStack(alignment: .lastTextBaseline, spacing: 12) {
                CountUp(target: report.hellWeekTests.count, font: KFont.condensed(200), color: p.fg, duration: 0.7)
                KineticText(text: slide.lines.joined(separator: "\n"), font: KFont.display(28), color: p.fg, delay: 0.6)
            }
            // mini calendar heatmap: 5 weeks × 7 days
            VStack(alignment: .leading, spacing: 5) {
                HStack(spacing: 5) {
                    ForEach(KretaDate.weekdayShort, id: \.self) { d in Text(d).font(KFont.note(11)).foregroundStyle(p.fg.opacity(0.6)).frame(width: 38) }
                }
                ForEach(0..<5, id: \.self) { w in
                    HStack(spacing: 5) {
                        ForEach(0..<7, id: \.self) { d in
                            let i = w * 7 + d
                            if i < report.heatmap.count {
                                let cell = report.heatmap[i]
                                Appear(delay: 0.9 + Double(i) * 0.03, animation: .snappy(duration: 0.25),
                                       haptic: (cell.isHellWeek && d == 0) ? thudHaptic : nil) { on in
                                    ZStack {
                                        Rectangle().fill(cell.count == 0 ? p.fg.opacity(0.08) : p.fg.opacity(min(1, 0.35 + Double(cell.count) * 0.3)))
                                        Text("\(KretaDate.components(cell.day).day ?? 0)").font(.caption2.monospacedDigit())
                                            .foregroundStyle(cell.count > 0 ? p.bg : p.fg.opacity(0.4))
                                    }
                                    .frame(width: 38, height: 34)
                                    .overlay { if cell.isHellWeek && cell.count > 0 { Rectangle().stroke(p.accent, lineWidth: 3) } }
                                    .scaleEffect(on ? 1 : 0.6).opacity(on ? 1 : 0)
                                }
                            }
                        }
                    }
                }
            }
            .padding(.top, 16)
            Spacer()
            Footnotes(notes: slide.footnotes, p: p)
            Punchline(text: slide.punchline, p: p, delay: 2.4).padding(.top, 8)
        }
    }
}

struct TeacherSlide: View {
    let slide: WrappedSlide; let report: WrappedReport; let p: SlidePalette
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Kicker(text: slide.kicker, p: p)
            Spacer()
            Appear(delay: 0.3) { on in
                Text(report.topTeacher ?? "")
                    .font(KFont.condensed(92))
                    .foregroundStyle(p.fg)
                    .lineLimit(3).minimumScaleFactor(0.5)
                    .mask(alignment: .leading) {
                        GeometryReader { geo in Rectangle().frame(width: on ? geo.size.width : 0) }
                    }
                    .animation(.timingCurve(0.65, 0, 0.35, 1, duration: 0.8), value: on)
            }
            DrawOn(shape: PenLine(seed: 6, amplitude: 3), color: SlidePalette.h(0xE5322D), lineWidth: 6, duration: 0.6, delay: 1.1)
                .frame(height: 16).padding(.trailing, 40)
            HStack(alignment: .lastTextBaseline, spacing: 10) {
                CountUp(target: report.topTeacherCount, font: KFont.condensed(120), color: p.fg, duration: 0.9, delay: 1.2)
                Text("jegyet\nadott neked").font(KFont.display(26)).foregroundStyle(p.fg)
            }
            Spacer()
            Punchline(text: slide.punchline, p: p, delay: 2.2)
        }
    }
}

struct EarlyBirdSlide: View {
    let slide: WrappedSlide; let report: WrappedReport; let p: SlidePalette
    var body: some View {
        let comps = report.earliestStart.map { KretaDate.components($0) }
        let minutes = Double((comps?.hour ?? 7) * 60 + (comps?.minute ?? 10))
        VStack(alignment: .leading, spacing: 0) {
            Kicker(text: slide.kicker, p: p)
            HStack(alignment: .top) {
                CountUp(target: report.earlyLessons, font: KFont.condensed(190), color: p.fg, duration: 1.0)
                Spacer()
                // clock doodle
                Appear(delay: 0.4, animation: .spring(response: 1.2, dampingFraction: 0.6)) { on in
                    ZStack {
                        Circle().stroke(p.accent, lineWidth: 4)
                        ForEach(0..<12, id: \.self) { i in
                            Rectangle().fill(p.accent).frame(width: 3, height: 9).offset(y: -44).rotationEffect(.degrees(Double(i) * 30))
                        }
                        Rectangle().fill(p.fg).frame(width: 5, height: 28).offset(y: -14)
                            .rotationEffect(.degrees(on ? minutes / 720 * 360 : 0))
                        Rectangle().fill(p.fg).frame(width: 3, height: 40).offset(y: -20)
                            .rotationEffect(.degrees(on ? minutes.truncatingRemainder(dividingBy: 60) * 6 : 0))
                        Circle().fill(p.fg).frame(width: 9)
                    }
                    .frame(width: 106, height: 106)
                    .padding(.top, 40)
                }
            }
            KineticText(text: slide.lines.joined(separator: "\n"), font: KFont.display(40), color: p.fg, delay: 0.7)
            if !slide.footnotes.isEmpty {
                Text(slide.footnotes[0]).font(KFont.note(15)).tracking(1).textCase(.uppercase).foregroundStyle(p.accent).padding(.top, 14)
            }
            Spacer()
            Punchline(text: slide.punchline, p: p, delay: 2.0)
        }
    }
}

struct AbsenceSlide: View {
    let slide: WrappedSlide; let report: WrappedReport; let p: SlidePalette
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Kicker(text: slide.kicker, p: p)
            CountUp(target: report.absenceLessons, font: KFont.condensed(200), color: p.fg, duration: 1.0)
                .padding(.top, 10)
            KineticText(text: slide.lines.joined(separator: "\n"), font: KFont.display(36), color: p.fg, delay: 0.7)
            Appear(delay: 1.5, animation: .snappy(duration: 0.25), haptic: { Haptics.shared.thud() }) { on in
                VStack(spacing: 0) {
                    Text("\(Int((report.justifiedShare * 100).rounded()))%").font(KFont.condensed(54))
                    Text("IGAZOLT").font(KFont.note(16)).tracking(4)
                }
                .foregroundStyle(p.accent)
                .padding(.horizontal, 16).padding(.vertical, 8)
                .overlay(RoundedRectangle(cornerRadius: 6).stroke(p.accent, lineWidth: 4))
                .rotationEffect(.degrees(-11))
                .scaleEffect(on ? 1 : 2.2)
                .opacity(on ? 0.92 : 0)
                .frame(maxWidth: .infinity, alignment: .trailing)
                .padding(.top, 18)
            }
            Spacer()
            Footnotes(notes: slide.footnotes, p: p)
            Punchline(text: slide.punchline, p: p, delay: 2.0).padding(.top, 8)
        }
    }
}

struct PersonalitySlide: View {
    let slide: WrappedSlide; let report: WrappedReport; let p: SlidePalette
    var body: some View {
        ZStack {
            ConfettiBurst(colors: [p.fg, p.accent, SlidePalette.h(0xF4E04D), SlidePalette.h(0x3DDC97)])
            VStack(alignment: .leading, spacing: 0) {
                Kicker(text: slide.kicker, p: p)
                Spacer(minLength: 10)
                ArchetypeArt(archetype: report.archetype, p: p)
                    .frame(height: 230)
                    .frame(maxWidth: .infinity)
                KineticText(text: report.archetype.title, font: KFont.condensed(76), color: p.fg, perGlyph: true, duration: 1.0, delay: 0.9)
                    .lineLimit(2).minimumScaleFactor(0.5)
                    .padding(.top, 8)
                Spacer(minLength: 10)
                Punchline(text: slide.punchline, p: p, delay: 2.0)
                Footnotes(notes: slide.footnotes, p: p).padding(.top, 8)
            }
        }
        .onAppear { Haptics.shared.drumroll() }
    }
}

/// Hand-drawn artwork per archetype, drawn on with trim and printed with halftone.
struct ArchetypeArt: View {
    let archetype: Archetype
    let p: SlidePalette
    var body: some View {
        ZStack {
            Circle().fill(p.accent.opacity(0.9)).frame(width: 200, height: 200).halftone(5).offset(x: 30, y: 6)
            switch archetype {
            case .hajrazo: DrawOn(shape: BoltShape(), color: p.fg, lineWidth: 9, duration: 1.0, delay: 0.2).frame(width: 130, height: 200)
            case .stabilOtos:
                ZStack {
                    Text("5").font(KFont.condensed(170)).foregroundStyle(p.fg)
                    DrawOn(shape: PenCircle(seed: 3), color: p.fg, lineWidth: 8, duration: 0.8, delay: 0.3).frame(width: 170, height: 190)
                }
            case .comebackKid: DrawOn(shape: PenArrow(), color: p.fg, lineWidth: 10, duration: 1.0, delay: 0.2).frame(width: 220, height: 170)
            case .csendesZseni: DrawOn(shape: BulbShape(), color: p.fg, lineWidth: 8, duration: 1.2, delay: 0.2).frame(width: 140, height: 200)
            case .kaoszmagus: DrawOn(shape: SpiralShape(), color: p.fg, lineWidth: 8, duration: 1.4, delay: 0.2).frame(width: 200, height: 200)
            case .tulelo: DrawOn(shape: BandAidShape(), color: p.fg, lineWidth: 8, duration: 1.0, delay: 0.2).frame(width: 220, height: 110).rotationEffect(.degrees(-24))
            }
        }
        .accessibilityHidden(true)
    }
}

struct BoltShape: Shape {
    func path(in r: CGRect) -> Path {
        var p = Path()
        p.move(to: .init(x: r.minX + r.width * 0.62, y: r.minY))
        p.addLine(to: .init(x: r.minX + r.width * 0.12, y: r.minY + r.height * 0.56))
        p.addLine(to: .init(x: r.minX + r.width * 0.5, y: r.minY + r.height * 0.54))
        p.addLine(to: .init(x: r.minX + r.width * 0.34, y: r.maxY))
        p.addLine(to: .init(x: r.minX + r.width * 0.9, y: r.minY + r.height * 0.4))
        p.addLine(to: .init(x: r.minX + r.width * 0.52, y: r.minY + r.height * 0.42))
        p.closeSubpath()
        return p
    }
}

struct BulbShape: Shape {
    func path(in r: CGRect) -> Path {
        var p = Path()
        let c = CGPoint(x: r.midX, y: r.minY + r.width * 0.5)
        p.addArc(center: c, radius: r.width * 0.48, startAngle: .degrees(130), endAngle: .degrees(50), clockwise: false)
        p.addLine(to: .init(x: r.minX + r.width * 0.68, y: r.minY + r.height * 0.72))
        p.addLine(to: .init(x: r.minX + r.width * 0.32, y: r.minY + r.height * 0.72))
        p.closeSubpath()
        for i in 0..<3 {
            let y = r.minY + r.height * (0.8 + Double(i) * 0.07)
            p.move(to: .init(x: r.minX + r.width * 0.34, y: y)); p.addLine(to: .init(x: r.minX + r.width * 0.66, y: y))
        }
        return p
    }
}

struct SpiralShape: Shape {
    func path(in r: CGRect) -> Path {
        var p = Path()
        let c = CGPoint(x: r.midX, y: r.midY)
        let turns = 3.4
        let n = 160
        for i in 0...n {
            let t = Double(i) / Double(n)
            let a = t * turns * 2 * .pi
            let rad = t * min(r.width, r.height) / 2 * (1 + 0.08 * sin(a * 3))
            let pt = CGPoint(x: c.x + rad * cos(a), y: c.y + rad * sin(a))
            if i == 0 { p.move(to: pt) } else { p.addLine(to: pt) }
        }
        return p
    }
}

struct BandAidShape: Shape {
    func path(in r: CGRect) -> Path {
        var p = Path(roundedRect: r, cornerRadius: r.height / 2)
        let pad = r.insetBy(dx: r.width * 0.32, dy: r.height * 0.18)
        p.addRect(pad)
        for i in 0..<3 { for j in 0..<2 {
            let x = pad.minX + pad.width * (0.25 + Double(i) * 0.25), y = pad.minY + pad.height * (0.33 + Double(j) * 0.34)
            p.addEllipse(in: CGRect(x: x - 2, y: y - 2, width: 4, height: 4))
        } }
        return p
    }
}

struct SummarySlide: View {
    let slide: WrappedSlide; let report: WrappedReport; let p: SlidePalette
    @State private var revealed = false
    @Environment(\.slideStatic) private var isStatic
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Kicker(text: slide.kicker, p: p)
            Text("Az éved\negy lapon.").font(KFont.condensed(64)).foregroundStyle(p.fg).padding(.top, 12)
                .lineSpacing(-10)
            // Top stat: scratch to reveal
            HStack(alignment: .center, spacing: 14) {
                VStack(alignment: .leading, spacing: 0) {
                    Text("átlag").font(KFont.note(13)).tracking(1.2).textCase(.uppercase).foregroundStyle(p.fg.opacity(0.7))
                    ZStack {
                        if isStatic || revealed {
                            Text(slide.hero).font(KFont.condensed(110)).foregroundStyle(p.accent)
                        } else {
                            ScratchReveal(lineWidth: 46, onReveal: { revealed = true }) {
                                Text(slide.hero).font(KFont.condensed(110)).foregroundStyle(p.accent)
                            } cover: {
                                FoilCover(hint: "kaparj ide", color: SlidePalette.h(0x8C877D))
                            }
                            .accessibilityIdentifier("scratchSummary")
                        }
                    }
                    .frame(width: 210, height: 120, alignment: .leading)
                }
                Spacer()
            }
            .padding(.top, 10)
            VStack(alignment: .leading, spacing: 0) {
                row("órák", report.lessonsAttended.huGroupedApp)
                row("jegyek", "\(report.gradeCount)")
                row("kedvenc jegy", "\(report.mostCommonGrade ?? 0)")
                row("főszereplő", report.mainCharacter?.subject.name ?? "–")
                row("boss fight", report.bossFight?.subject.name ?? "–")
                row("ötös-sorozat", "\(report.longestFiveStreak)")
                row("személyiség", report.archetype.title)
            }
            .padding(.top, 8)
            Spacer(minLength: 8)
            Text(slide.punchline).font(.system(size: 16, weight: .semibold)).foregroundStyle(p.fg.opacity(0.8))
        }
    }

    func row(_ k: String, _ v: String) -> some View {
        HStack(alignment: .firstTextBaseline) {
            Text(k).font(KFont.note(14)).tracking(1).textCase(.uppercase).foregroundStyle(p.fg.opacity(0.6))
            Spacer()
            Text(v).font(KFont.semi(20)).foregroundStyle(p.fg).lineLimit(1).minimumScaleFactor(0.6)
        }
        .padding(.vertical, 6)
        .overlay(alignment: .bottom) { Rectangle().fill(p.fg.opacity(0.2)).frame(height: 1) }
    }
}

let tickHaptic: () -> Void = { Haptics.shared.tick() }
let thudHaptic: () -> Void = { Haptics.shared.thud() }
