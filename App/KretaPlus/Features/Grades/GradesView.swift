import SwiftUI
import Charts
import KretaKit

struct GradesView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        NavigationStack {
            NotebookPage(kind: .grid) {
                ScrollView {
                    if let s = model.snapshot {
                        let year = BreakCountdown.schoolYear(containing: model.now)
                        let grades = s.grades.filter { year.contains($0.date) }
                        let summaries = Averages.summaries(grades: grades, classAverages: s.classAverages)
                        VStack(alignment: .leading, spacing: 0) {
                            OverallHeader(summaries: summaries, grades: grades)
                            ForEach(summaries) { sum in
                                NavigationLink(value: sum.subject.key) {
                                    SubjectRow(summary: sum)
                                }
                                .buttonStyle(.plain)
                                .accessibilityIdentifier("subjectRow")
                            }
                            if summaries.isEmpty { EmptyNote(text: "Idén még nincs jegy. Élvezd, amíg tart.") }
                            Color.clear.frame(height: 40)
                        }
                        .navigationDestination(for: String.self) { key in
                            if let sum = summaries.first(where: { $0.subject.key == key }) { SubjectDetailView(summary: sum) }
                        }
                    }
                }
                .refreshable { await model.sync(reason: "lehúzás") }
            }
            .toolbar(.hidden, for: .navigationBar)
        }
    }
}

private struct OverallHeader: View {
    let summaries: [SubjectSummary]
    let grades: [Grade]
    var body: some View {
        let overall = Averages.overall(summaries)
        let dist = Dictionary(grouping: grades.compactMap(\.value), by: { $0 }).mapValues(\.count)
        VStack(alignment: .leading, spacing: 0) {
            Text("tanév eddig · \(grades.count) jegy").marginNote(Theme.redPen)
            HStack(alignment: .lastTextBaseline, spacing: 12) {
                Text("Jegyek").font(KFont.condensed(64)).foregroundStyle(Theme.paper)
                Spacer()
                Text(overall?.hu() ?? "–")
                    .font(KFont.condensed(92))
                    .foregroundStyle(Theme.highlighter)
                    .contentTransition(.numericText())
                    .lineLimit(1).minimumScaleFactor(0.7)
                    .accessibilityLabel("Átlag: \(overall?.hu() ?? "nincs")")
            }
            // Distribution as tally bars
            HStack(alignment: .bottom, spacing: 10) {
                ForEach(1...5, id: \.self) { v in
                    let c = dist[v] ?? 0
                    let maxC = max(1, dist.values.max() ?? 1)
                    VStack(spacing: 4) {
                        Text("\(c)").font(.caption2.monospacedDigit()).foregroundStyle(Theme.pencil)
                        Rectangle().fill(v == 5 ? Theme.highlighter : Theme.paper.opacity(0.25 + 0.15 * Double(v)))
                            .frame(width: 30, height: max(3, 56 * CGFloat(c) / CGFloat(maxC)))
                        Text("\(v)").font(KFont.condensed(20)).foregroundStyle(Theme.paper)
                    }
                }
                Spacer()
            }
            .padding(.top, 6)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel((1...5).map { "\($0)-es: \(dist[$0] ?? 0)" }.joined(separator: ", "))
        }
        .padding(.leading, Theme.contentX).padding(.trailing, 18).padding(.top, 8).padding(.bottom, 16)
    }
}

private struct SubjectRow: View {
    let summary: SubjectSummary
    var body: some View {
        let color = SubjectPalette.color(summary.subject.key)
        HStack(alignment: .center, spacing: 0) {
            Rectangle().fill(color).frame(width: 6).padding(.trailing, Theme.contentX - Theme.marginX - 6)
                .frame(maxHeight: .infinity)
                .padding(.leading, Theme.marginX)
            VStack(alignment: .leading, spacing: 6) {
                Text(summary.subject.name).font(KFont.semi(20)).foregroundStyle(Theme.paper).lineLimit(1)
                HStack(spacing: 4) {
                    ForEach(summary.grades.prefix(7)) { g in
                        Text(gradeText(g))
                            .font(KFont.condensed(g.weightPercent > 100 ? 22 : 18))
                            .foregroundStyle(g.weightPercent > 100 ? Theme.redPen : Theme.paper.opacity(0.75))
                            .frame(minWidth: 16)
                    }
                    if summary.grades.count > 7 { Text("+\(summary.grades.count - 7)").font(.caption2).foregroundStyle(Theme.pencil) }
                }
                if let c = summary.classAverage {
                    Text("osztály: \(c.hu())").marginNote(size: 10)
                }
            }
            Spacer(minLength: 8)
            VStack(alignment: .trailing, spacing: 0) {
                Text(summary.average?.hu() ?? "–")
                    .font(KFont.condensed(44))
                    .foregroundStyle(averageColor(summary.average))
                Sparkline(points: summary.trend, color: color).frame(width: 74, height: 20)
            }
            .padding(.trailing, 18)
        }
        .padding(.vertical, 12)
        .overlay(alignment: .bottom) { Rectangle().fill(Theme.pencil.opacity(0.2)).frame(height: 0.6) }
        .contentShape(Rectangle())
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(summary.subject.name), átlag \(summary.average?.hu() ?? "nincs"), \(summary.grades.count) jegy")
    }
}

func averageColor(_ a: Double?) -> Color {
    guard let a else { return Theme.pencil }
    if a < 2 { return Theme.redPen }
    if a >= 4.5 { return Theme.highlighter }
    return Theme.paper
}

struct Sparkline: View {
    let points: [TrendPoint]
    let color: Color
    var body: some View {
        Canvas { ctx, size in
            guard points.count > 1 else { return }
            let minV = 1.0, maxV = 5.0
            let t0 = points.first!.date.timeIntervalSince1970, t1 = max(t0 + 1, points.last!.date.timeIntervalSince1970)
            var p = Path()
            for (i, pt) in points.enumerated() {
                let x = (pt.date.timeIntervalSince1970 - t0) / (t1 - t0) * size.width
                let y = size.height - (pt.value - minV) / (maxV - minV) * size.height
                if i == 0 { p.move(to: .init(x: x, y: y)) } else { p.addLine(to: .init(x: x, y: y)) }
            }
            ctx.stroke(p, with: .color(color), style: StrokeStyle(lineWidth: 2, lineCap: .round, lineJoin: .round))
        }
        .accessibilityHidden(true)
    }
}

struct SubjectDetailView: View {
    let summary: SubjectSummary
    @State private var whatIf: Int = 5
    @State private var heavy = false
    @State private var chartDrawn: CGFloat = 0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        let color = SubjectPalette.color(summary.subject.key)
        NotebookPage(kind: .grid) {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    VStack(alignment: .leading, spacing: 0) {
                        Text("\(summary.grades.count) jegy").marginNote(Theme.redPen)
                        Text(summary.subject.name).font(KFont.condensed(52)).foregroundStyle(Theme.paper)
                            .lineLimit(2).minimumScaleFactor(0.6)
                        HStack(alignment: .firstTextBaseline, spacing: 14) {
                            Text(summary.average?.hu() ?? "–").font(KFont.condensed(96)).foregroundStyle(color)
                                .contentTransition(.numericText())
                            if let c = summary.classAverage {
                                VStack(alignment: .leading) {
                                    Text("osztályátlag").marginNote(size: 10)
                                    Text(c.hu()).font(KFont.condensed(30)).foregroundStyle(Theme.paper.opacity(0.7))
                                }
                            }
                        }
                    }
                    .padding(.leading, Theme.contentX).padding(.trailing, 18).padding(.top, 8)

                    SectionHeader(title: "Alakulás")
                    Chart {
                        ForEach(summary.trend) { p in
                            LineMark(x: .value("Dátum", p.date), y: .value("Átlag", p.value))
                                .interpolationMethod(.monotone)
                                .foregroundStyle(color)
                                .lineStyle(StrokeStyle(lineWidth: 3, lineCap: .round))
                        }
                        ForEach(summary.grades.filter(\.countsInAverage)) { g in
                            PointMark(x: .value("Dátum", g.date), y: .value("Jegy", Double(g.value ?? 0)))
                                .symbolSize(g.weightPercent > 100 ? 90 : 40)
                                .foregroundStyle(g.weightPercent > 100 ? Theme.redPen : Theme.paper.opacity(0.6))
                        }
                        if let c = summary.classAverage {
                            RuleMark(y: .value("Osztály", c))
                                .lineStyle(StrokeStyle(lineWidth: 1, dash: [4, 4]))
                                .foregroundStyle(Theme.pencil)
                                .annotation(position: c > 4.4 ? .bottom : .top, alignment: .trailing) { Text("osztály \(c.hu())").marginNote(size: 9) }
                        }
                    }
                    .chartYScale(domain: 0.6...5.4)
                    .chartYAxis { AxisMarks(values: [1, 2, 3, 4, 5]) { _ in AxisGridLine().foregroundStyle(Theme.pencil.opacity(0.25)); AxisValueLabel().foregroundStyle(Theme.pencil) } }
                    .chartXAxis { AxisMarks(values: .stride(by: .month)) { _ in AxisValueLabel(format: .dateTime.month(.abbreviated)).foregroundStyle(Theme.pencil) } }
                    .frame(height: 200)
                    .mask(alignment: .leading) {
                        GeometryReader { geo in Rectangle().frame(width: geo.size.width * chartDrawn) }
                    }
                    .padding(.leading, Theme.contentX - 8).padding(.trailing, 18)
                    .onAppear {
                        if reduceMotion { chartDrawn = 1 } else { withAnimation(.timingCurve(0.65, 0, 0.35, 1, duration: 0.8)) { chartDrawn = 1 } }
                    }
                    .accessibilityLabel("Átlag alakulása")

                    SectionHeader(title: "Mi lenne, ha…")
                    VStack(alignment: .leading, spacing: 10) {
                        HStack(spacing: 10) {
                            ForEach(1...5, id: \.self) { v in
                                Button { whatIf = v } label: {
                                    Text("\(v)").font(KFont.condensed(30))
                                        .foregroundStyle(whatIf == v ? Theme.redPen : Theme.ink)
                                        .frame(width: 44, height: 44)
                                        .overlay { if whatIf == v { PenCircle(seed: v).stroke(Theme.redPen, lineWidth: 2.5) } }
                                }
                                .buttonStyle(.plain)
                                .accessibilityLabel("\(v)-es")
                            }
                        }
                        Toggle("Témazáró (200%)", isOn: $heavy).font(.subheadline).foregroundStyle(Theme.ink).tint(Theme.redPen)
                        let next = Averages.whatIf(summary.grades, adding: whatIf, weightPercent: heavy ? 200 : 100)
                        HStack(alignment: .firstTextBaseline) {
                            Text("új átlag:").font(.subheadline).foregroundStyle(Theme.ink.opacity(0.7))
                            Text(next?.hu() ?? "–").font(KFont.condensed(40)).foregroundStyle(Theme.ink)
                                .contentTransition(.numericText()).animation(.snappy, value: next)
                            if let n = next, let a = summary.average {
                                Text(n >= a ? "+\((n - a).hu())" : (n - a).hu()).font(.subheadline.weight(.bold))
                                    .foregroundStyle(n >= a ? SubjectPalette.hex(0x2FA84F) : Theme.redPen)
                            }
                        }
                    }
                    .paperSlip(id: "whatif-\(summary.subject.key)", tape: color)
                    .padding(.leading, Theme.contentX).padding(.trailing, 28)

                    SectionHeader(title: "Összes jegy")
                    ForEach(summary.grades) { g in GradeLine(grade: g) }
                    Color.clear.frame(height: 40)
                }
            }
        }
        .navigationBarTitleDisplayMode(.inline)
    }
}

struct GradeLine: View {
    let grade: Grade
    @Environment(AppModel.self) private var model
    var body: some View {
        HStack(alignment: .center, spacing: 12) {
            Text(KretaDate.dayLabel(grade.date, weekday: false)).font(.caption.monospacedDigit()).foregroundStyle(Theme.pencil)
                .frame(width: Theme.marginX - 4, alignment: .trailing)
            if model.isHidden(grade) {
                Button { model.reveal(grade.id) } label: {
                    CircledGrade(text: gradeText(grade), size: 30, seed: grade.id.count).blur(radius: 9)
                }.buttonStyle(.plain).accessibilityLabel("Rejtett új jegy — koppints a felfedéshez")
            } else {
                CircledGrade(text: gradeText(grade), size: 30, seed: grade.id.count, animate: false)
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(grade.topic?.isEmpty == false ? grade.topic! : (grade.mode ?? "Értékelés")).font(.subheadline.weight(.semibold)).foregroundStyle(Theme.paper)
                HStack(spacing: 6) {
                    if grade.topic?.isEmpty == false, let m = grade.mode { Text(m).font(.caption).foregroundStyle(Theme.paper.opacity(0.6)) }
                    Text(grade.teacher).font(.caption).foregroundStyle(Theme.paper.opacity(0.5))
                }
            }
            Spacer()
            if grade.weightPercent != 100 {
                Text("\(grade.weightPercent)%").marginNote(Theme.redPen, size: 11)
            }
        }
        .padding(.vertical, 8).padding(.trailing, 18)
        .overlay(alignment: .bottom) { Rectangle().fill(Theme.pencil.opacity(0.15)).frame(height: 0.5) }
    }
}
