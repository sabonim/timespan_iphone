// Живой таймер со стороны приложения: показать, поменять, погасить (Kotlin решает что — SystemSync.kt).
// developer.apple.com/documentation/activitykit/displaying-live-data-with-live-activities,
// developer.apple.com/documentation/activitykit/activity/request(attributes:content:pushtype:)
// (прочитано 21.12.2026): запустить новую можно только из открытого приложения или из LiveActivityIntent;
// живёт до 8 часов. pushType: nil — обновления только из приложения, push не нужен.
import ActivityKit
import Foundation
import Shared

final class LiveActivityController: NSObject, LiveActivityPort {
    static let shared = LiveActivityController()

    /// Изменения — строго по очереди: иначе два быстрых переключения могли бы запустить два таймера.
    private var last: Task<Void, Never>?

    func show(content: LiveContent?) {
        let state = content.map(Self.state)
        let previous = last
        last = Task { @MainActor in
            await previous?.value
            await Self.apply(state)
        }
    }

    private static func state(_ content: LiveContent) -> TimespanActivityAttributes.ContentState {
        TimespanActivityAttributes.ContentState(
            title: content.title,
            text: content.text,
            timerStart: content.hasTimer ? Date(timeIntervalSince1970: Double(content.timerStartMs) / 1000) : nil,
            buttons: content.buttons.map { LiveButtonState(id: $0.activityId, title: $0.title) },
            pomodoro: content.pomodoro.map {
                PomodoroRowState(
                    label: $0.label,
                    start: $0.counting ? Date(timeIntervalSince1970: Double($0.startMs) / 1000) : nil,
                    end: $0.counting ? Date(timeIntervalSince1970: Double($0.endMs) / 1000) : nil,
                    still: $0.still
                )
            }
        )
    }

    @MainActor
    private static func apply(_ state: TimespanActivityAttributes.ContentState?) async {
        let running = Activity<TimespanActivityAttributes>.activities
        guard let state else {
            for activity in running {
                await activity.end(nil, dismissalPolicy: .immediate)
            }
            return
        }
        // Фаза дошла до нуля, а приложение спит — «в staleDate система помечает содержимое устаревшим»
        // (developer.apple.com/documentation/activitykit/activitycontent/staledate, прочитано 22.12.2026): строка прячется
        let content = ActivityContent(state: state, staleDate: state.pomodoro?.end)
        let alive = running.filter { $0.activityState == .active || $0.activityState == .stale }
        if let current = alive.first {
            await current.update(content)
            for extra in running where extra.id != current.id {
                await extra.end(nil, dismissalPolicy: .immediate)
            }
            return
        }
        // Погас (8 часов) или его не было — новый. Из фона iOS не даст: тогда при следующем открытии
        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        for activity in running {
            await activity.end(nil, dismissalPolicy: .immediate)
        }
        _ = try? Activity.request(attributes: TimespanActivityAttributes(), content: content, pushType: nil)
    }
}
