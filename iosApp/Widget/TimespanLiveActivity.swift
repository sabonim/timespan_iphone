// Пристройка-виджет: вид живого таймера на экране блокировки и в «островке».
// developer.apple.com/documentation/activitykit/displaying-live-data-with-live-activities
// Text(timerInterval:) растягивается на всю ширину — отсюда .frame(width:)
// (developer.apple.com/documentation/swiftui/text/init(timerinterval:pausetime:countsdown:showshours:))
// Кнопки на заблокированном телефоне срабатывают после разблокировки
// (developer.apple.com/documentation/widgetkit/adding-interactivity-to-widgets-and-live-activities).
import ActivityKit
import AppIntents
import SwiftUI
import WidgetKit

struct TimespanLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: TimespanActivityAttributes.self) { context in
            LockScreenView(state: context.state)
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Text(context.state.title)
                        .font(.headline)
                        .lineLimit(1)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    if let start = context.state.timerStart {
                        TimerText(start: start)
                            .font(.headline)
                            .frame(width: 80, alignment: .trailing)
                    }
                }
                DynamicIslandExpandedRegion(.bottom) {
                    ButtonsRow(buttons: context.state.buttons)
                }
            } compactLeading: {
                // Первый знак названия: эмодзи дела или первая буква
                Text(String(context.state.title.prefix(1)))
            } compactTrailing: {
                if let start = context.state.timerStart {
                    TimerText(start: start)
                        .frame(width: 52)
                }
            } minimal: {
                Text(String(context.state.title.prefix(1)))
            }
        }
    }
}

private struct LockScreenView: View {
    let state: TimespanActivityAttributes.ContentState

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(state.title)
                        .font(.headline)
                        .lineLimit(1)
                    Text(state.text)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(2)
                }
                Spacer()
                if let start = state.timerStart {
                    TimerText(start: start)
                        .font(.title2.weight(.semibold))
                        .frame(width: 110, alignment: .trailing)
                }
            }
            ButtonsRow(buttons: state.buttons)
        }
        .padding()
    }
}

private struct TimerText: View {
    let start: Date

    var body: some View {
        Text(timerInterval: start...Date.distantFuture, countsDown: false)
            .monospacedDigit()
            .multilineTextAlignment(.trailing)
    }
}

private struct ButtonsRow: View {
    let buttons: [LiveButtonState]

    var body: some View {
        HStack(spacing: 6) {
            ForEach(buttons, id: \.id) { button in
                Button(intent: SwitchActivityIntent(activityId: button.id)) {
                    Text(button.title)
                        .font(.caption)
                        .lineLimit(1)
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
            }
        }
    }
}

@main
struct TimespanWidgetBundle: WidgetBundle {
    var body: some Widget {
        TimespanLiveActivity()
    }
}
