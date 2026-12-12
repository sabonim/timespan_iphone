// Общий файл: входит и в приложение, и в пристройку-виджет.
// Живая активность и кнопка в ней:
// developer.apple.com/documentation/activitykit/displaying-live-data-with-live-activities
// developer.apple.com/documentation/widgetkit/adding-interactivity-to-widgets-and-live-activities
// «LiveActivityIntent ... the system runs the app intent in the app's process.
//  Make sure to add your custom app intent to your app target.» — поэтому файл в обеих целях.
import ActivityKit
import AppIntents
import Foundation

struct ProbeActivityAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var title: String
        var startedAt: Date
    }
    var name: String
}

struct SwitchActivityIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "Сменить активность"

    init() {}

    func perform() async throws -> some IntentResult {
        let formatter = DateFormatter()
        formatter.dateFormat = "HH:mm:ss"
        let state = ProbeActivityAttributes.ContentState(
            title: "Сменено в \(formatter.string(from: Date()))",
            startedAt: Date()
        )
        for activity in Activity<ProbeActivityAttributes>.activities {
            await activity.update(ActivityContent(state: state, staleDate: nil))
        }
        return .result()
    }
}
