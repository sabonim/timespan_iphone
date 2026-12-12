// Пристройка-виджет: вид живой активности на экране блокировки и в «островке».
// developer.apple.com/documentation/activitykit/displaying-live-data-with-live-activities
// Text(timerInterval:) растягивается на всю ширину — отсюда .frame(width:)
// (developer.apple.com/documentation/swiftui/text/init(timerinterval:pausetime:countsdown:showshours:))
import ActivityKit
import AppIntents
import SwiftUI
import WidgetKit

struct ProbeLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: ProbeActivityAttributes.self) { context in
            HStack {
                VStack(alignment: .leading) {
                    Text(context.state.title).font(.headline)
                    Text(timerInterval: context.state.startedAt...Date.distantFuture, countsDown: false)
                        .monospacedDigit()
                        .font(.title2)
                }
                Spacer()
                Button(intent: SwitchActivityIntent()) {
                    Text("Сменить")
                }
            }
            .padding()
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Text(context.state.title)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    Text(timerInterval: context.state.startedAt...Date.distantFuture, countsDown: false)
                        .monospacedDigit()
                        .frame(width: 70)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    Button(intent: SwitchActivityIntent()) {
                        Text("Сменить")
                    }
                }
            } compactLeading: {
                Image(systemName: "timer")
            } compactTrailing: {
                Text(timerInterval: context.state.startedAt...Date.distantFuture, countsDown: false)
                    .monospacedDigit()
                    .frame(width: 44)
            } minimal: {
                Image(systemName: "timer")
            }
        }
    }
}

@main
struct ProbeWidgetBundle: WidgetBundle {
    var body: some Widget {
        ProbeLiveActivity()
    }
}
