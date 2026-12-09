import WidgetKit
import SwiftUI
import ActivityKit
import KretaKit

struct LessonLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: LessonActivityAttributes.self) { context in
            LockScreenLessonView(state: context.state)
                .activityBackgroundTint(inkW)
                .activitySystemActionForegroundColor(paperW)
        } dynamicIsland: { context in
            let s = context.state
            return DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    VStack(alignment: .leading, spacing: 0) {
                        Text(s.isBreak ? "SZÜNET" : "MOST").font(.caption2.weight(.heavy)).foregroundStyle(yellowW)
                        Text(s.title).font(.headline).foregroundStyle(paperW).lineLimit(1)
                        if !s.room.isEmpty { Text(s.room).font(.caption).foregroundStyle(paperW.opacity(0.7)) }
                    }
                }
                DynamicIslandExpandedRegion(.trailing) {
                    Text(timerInterval: s.start...s.end, countsDown: true)
                        .font(displayFont(34)).monospacedDigit().foregroundStyle(SubjectPalette.color(s.colorKey))
                        .multilineTextAlignment(.trailing).frame(maxWidth: 110)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    if let n = s.nextTitle, let t = s.nextStart {
                        HStack {
                            Text("utána").font(.caption2.weight(.heavy)).foregroundStyle(paperW.opacity(0.6))
                            Text(n).font(.subheadline.weight(.bold)).foregroundStyle(paperW)
                            Spacer()
                            Text("\(s.nextRoom ?? "") · \(KretaDate.time(t))").font(.caption).foregroundStyle(paperW.opacity(0.7))
                        }
                    }
                }
            } compactLeading: {
                RoundedRectangle(cornerRadius: 2).fill(SubjectPalette.color(s.colorKey)).frame(width: 6, height: 16)
                    .overlay(alignment: .leading) { Text(String(s.title.prefix(1))).font(.caption2.weight(.heavy)).foregroundStyle(paperW).offset(x: 9) }
            } compactTrailing: {
                Text(timerInterval: s.start...s.end, countsDown: true).monospacedDigit().font(.caption.weight(.bold))
                    .foregroundStyle(SubjectPalette.color(s.colorKey)).frame(maxWidth: 46)
            } minimal: {
                Text(timerInterval: s.start...s.end, countsDown: true).monospacedDigit().font(.caption2.weight(.bold))
                    .foregroundStyle(SubjectPalette.color(s.colorKey))
            }
        }
    }
}

struct LockScreenLessonView: View {
    let state: LessonActivityAttributes.ContentState
    var body: some View {
        HStack(alignment: .center, spacing: 14) {
            VStack(alignment: .leading, spacing: 2) {
                Text(state.isBreak ? "SZÜNET · KÖVETKEZIK" : "MOST · \(state.room)").font(.caption2.weight(.heavy)).foregroundStyle(yellowW)
                Text(state.isBreak ? (state.nextTitle ?? "") : state.title)
                    .font(.headline.weight(.heavy)).foregroundStyle(inkW)
                    .padding(.horizontal, 5).background(SubjectPalette.color(state.colorKey))
                if !state.isBreak, let n = state.nextTitle {
                    Text("utána: \(n)\(state.nextRoom.map { " · \($0)" } ?? "")").font(.caption).foregroundStyle(paperW.opacity(0.75))
                }
            }
            Spacer()
            Text(timerInterval: state.start...state.end, countsDown: true)
                .font(displayFont(44)).monospacedDigit().foregroundStyle(paperW)
                .multilineTextAlignment(.trailing).frame(maxWidth: 130)
        }
        .padding(16)
    }
}
