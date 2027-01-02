import ActivityKit
import WidgetKit
import SwiftUI

@main struct PTWidget: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: PTAttributes.self) { context in
            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text("🦀 " + context.state.title).font(.headline).lineLimit(1)
                    Spacer()
                    Text(context.state.locked ? "確定" : "未確定").font(.caption)
                }
                ForEach(Array(context.state.rows.enumerated()), id: \.offset) { _, row in
                    HStack {
                        Text(row.name).lineLimit(1)
                        Spacer()
                        if !row.character.isEmpty { Text(row.character).font(.caption).lineLimit(1) }
                    }.font(.subheadline)
                }
                if context.isStale { Text("更新が必要です").font(.caption2).foregroundStyle(.orange) }
            }.padding(12).activityBackgroundTint(Color(red: 0.10, green: 0.13, blue: 0.18)).activitySystemActionForegroundColor(.white)
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Text("🦀 " + context.state.title).font(.caption).lineLimit(1)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    Text(context.state.round < 0 ? "PT" : "\(context.state.round + 1)戦").font(.caption)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack(alignment: .leading, spacing: 2) {
                        ForEach(Array(context.state.rows.enumerated()), id: \.offset) { _, row in
                            HStack {
                                Text(row.name).lineLimit(1)
                                Spacer(minLength: 4)
                                if !row.character.isEmpty { Text(row.character).lineLimit(1).foregroundStyle(.secondary) }
                            }.font(.caption)
                        }
                        if context.isStale { Text("更新が必要です").font(.caption2).foregroundStyle(.orange) }
                    }
                }
            } compactLeading: {
                Text("🦀").accessibilityLabel("かにばる")
            } compactTrailing: {
                Text("\(context.state.rows.count)/4").font(.caption2).monospacedDigit()
            } minimal: {
                Text("🦀").accessibilityLabel("かにばるPT")
            }
        }
    }
}
