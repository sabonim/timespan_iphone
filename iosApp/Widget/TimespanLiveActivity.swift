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
    /// Отсчёт кончился, а приложение ещё не обновило таймер — не показывать застывший ноль
    private static func pomodoro(_ context: ActivityViewContext<TimespanActivityAttributes>) -> PomodoroRowState? {
        guard let row = context.state.pomodoro else { return nil }
        return context.isStale && row.end != nil ? nil : row
    }

    var body: some WidgetConfiguration {
        ActivityConfiguration(for: TimespanActivityAttributes.self) { context in
            LockScreenView(state: context.state, pomodoro: Self.pomodoro(context))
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
                    VStack(spacing: 8) {
                        if let row = Self.pomodoro(context) {
                            PomodoroRow(row: row)
                        }
                        ButtonsRow(buttons: context.state.buttons)
                    }
                }
            } compactLeading: {
                // Первый знак: 🍅, пока идёт помодоро, иначе эмодзи дела или первая буква
                Text(String((Self.pomodoro(context)?.label ?? context.state.title).prefix(1)))
            } compactTrailing: {
                if let row = Self.pomodoro(context) {
                    PomodoroTime(row: row)
                        .frame(width: 52)
                } else if let start = context.state.timerStart {
                    TimerText(start: start)
                        .frame(width: 52)
                }
            } minimal: {
                Text(String((Self.pomodoro(context)?.label ?? context.state.title).prefix(1)))
            }
        }
    }
}

private struct LockScreenView: View {
    let state: TimespanActivityAttributes.ContentState
    let pomodoro: PomodoroRowState?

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
            if let pomodoro {
                PomodoroRow(row: pomodoro)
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

private struct PomodoroRow: View {
    let row: PomodoroRowState

    var body: some View {
        HStack {
            Text(row.label)
                .font(.subheadline)
                .lineLimit(1)
            Spacer()
            PomodoroTime(row: row)
                .font(.subheadline.weight(.semibold))
                .frame(width: 80, alignment: .trailing)
        }
    }
}

/// Обратный отсчёт фазы (countsDown: true) или остаток на паузе.
private struct PomodoroTime: View {
    let row: PomodoroRowState

    var body: some View {
        Group {
            if let start = row.start, let end = row.end, start < end {
                Text(timerInterval: start...end, countsDown: true)
            } else {
                Text(row.still)
            }
        }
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
