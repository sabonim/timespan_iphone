// Общий файл: входит и в приложение, и в пристройку-виджет.
// Живой таймер и его кнопки (прочитано 21.12.2026):
// developer.apple.com/documentation/activitykit/displaying-live-data-with-live-activities
//   («данные живой активности — не больше 4 КБ»)
// developer.apple.com/documentation/widgetkit/adding-interactivity-to-widgets-and-live-activities
//   («LiveActivityIntent система выполняет в процессе приложения» — поэтому действие есть в обеих целях,
//    а Kotlin зовётся только в приложении: TIMESPAN_APP задан в project.yml только ему)
// developer.apple.com/documentation/appintents/liveactivityintent
import ActivityKit
import AppIntents
import Foundation

#if TIMESPAN_APP
import Shared
#endif

struct TimespanActivityAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        /// «💼 Работа» или «☀️ Новый день!»
        var title: String
        /// «с 14:05 · 🔕 до 15:00»
        var text: String
        /// С какого момента идёт таймер; nil — без таймера («Свобода», утро)
        var timerStart: Date?
        var buttons: [LiveButtonState]
        /// Строка помодоро; nil — не идёт
        var pomodoro: PomodoroRowState?
    }
}

/// «🍅 Фокус» и обратный отсчёт от start до end; без них — still (остаток на паузе или пусто).
struct PomodoroRowState: Codable, Hashable {
    var label: String
    var start: Date?
    var end: Date?
    var still: String
}

/// Кнопка таймера: какое дело включить (-1 — «Свобода», LiveButton.FREEDOM в Kotlin).
struct LiveButtonState: Codable, Hashable {
    var id: Int64
    var title: String
}

struct SwitchActivityIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Switch activity"

    @Parameter(title: "Activity")
    var activityId: Int

    init() {}

    init(activityId: Int64) {
        self.activityId = Int(activityId)
    }

    func perform() async throws -> some IntentResult {
        #if TIMESPAN_APP
        let id = Int64(activityId)
        // Kotlin-функцию с suspend зовут с главного потока; ответ — через completionHandler
        await withCheckedContinuation { (continuation: CheckedContinuation<Void, Never>) in
            DispatchQueue.main.async {
                IosEntryKt.handleLiveButton(activityId: id) { _ in
                    continuation.resume()
                }
            }
        }
        #endif
        return .result()
    }
}
