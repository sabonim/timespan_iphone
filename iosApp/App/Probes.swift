// Четыре пробы блока 0. Источники (прочитаны 12.12.2026):
// 1. developer.apple.com/documentation/usernotifications/declaring-your-actionable-notification-types
// 2. developer.apple.com/documentation/activitykit/displaying-live-data-with-live-activities
//    (pushType: nil — обновления только из приложения, push не нужен)
// 3. developer.apple.com/documentation/alarmkit/scheduling-an-alarm-with-alarmkit,
//    developer.apple.com/documentation/alarmkit/alarmpresentation/alert-swift.struct
//    (с iOS 26.1 кнопку «Стоп» даёт система, старый init — только для 26.0)
// 4. developer.apple.com/documentation/avfoundation/configuring-your-app-for-media-playback,
//    developer.apple.com/documentation/avfaudio/avaudiosourcenode
import ActivityKit
import AVFAudio
import Foundation
import Shared
import SwiftUI
import UserNotifications

#if canImport(AlarmKit)
import AlarmKit
#endif

final class SwiftProbes: NSObject, ProbeActions {
    static let shared = SwiftProbes()
    private let noise = NoisePlayer()

    func scheduleNotification() {
        NotificationProbe.shared.scheduleIn10Seconds()
    }

    func startLiveActivity() {
        guard ActivityAuthorizationInfo().areActivitiesEnabled else {
            report("Проба 2: живые активности выключены в Настройках")
            return
        }
        let attributes = ProbeActivityAttributes(name: "Проба")
        let state = ProbeActivityAttributes.ContentState(title: "Работа", startedAt: Date())
        do {
            _ = try Activity.request(
                attributes: attributes,
                content: ActivityContent(state: state, staleDate: nil),
                pushType: nil
            )
            report("Проба 2: таймер запущен — заблокируйте экран и нажмите «Сменить»")
        } catch {
            report("Проба 2: ошибка — \(error.localizedDescription)")
        }
    }

    func scheduleAlarm() {
        if #available(iOS 26.0, *) {
            Task { await AlarmProbe.scheduleInOneMinute() }
        } else {
            report("Проба 3: нужен iOS 26")
        }
    }

    func toggleNoise() {
        noise.toggle()
    }
}

// MARK: - 1. Уведомление с кнопками

final class NotificationProbe: NSObject, UNUserNotificationCenterDelegate {
    static let shared = NotificationProbe()
    static let categoryID = "PROBE_CATEGORY"
    static let yesActionID = "PROBE_YES"
    static let changeActionID = "PROBE_CHANGE"

    func register() {
        let center = UNUserNotificationCenter.current()
        center.delegate = self
        let yes = UNNotificationAction(identifier: Self.yesActionID, title: "Да", options: [])
        let change = UNNotificationAction(identifier: Self.changeActionID, title: "Сменить", options: [.foreground])
        let category = UNNotificationCategory(
            identifier: Self.categoryID,
            actions: [yes, change],
            intentIdentifiers: [],
            options: []
        )
        center.setNotificationCategories([category])
    }

    func scheduleIn10Seconds() {
        let center = UNUserNotificationCenter.current()
        center.requestAuthorization(options: [.alert, .sound, .badge]) { granted, _ in
            guard granted else {
                report("Проба 1: уведомления не разрешены")
                return
            }
            let content = UNMutableNotificationContent()
            content.title = "Timespan"
            content.body = "Вы всё ещё заняты пробой?"
            content.sound = .default
            content.categoryIdentifier = Self.categoryID
            let trigger = UNTimeIntervalNotificationTrigger(timeInterval: 10, repeats: false)
            let request = UNNotificationRequest(identifier: UUID().uuidString, content: content, trigger: trigger)
            center.add(request) { error in
                if let error {
                    report("Проба 1: ошибка — \(error.localizedDescription)")
                } else {
                    report("Проба 1: уведомление придёт через 10 с — заблокируйте экран")
                }
            }
        }
    }

    /// Сразу показать короткое уведомление — так видно, что кнопка сработала без открытия приложения.
    private func confirm(_ text: String) {
        let content = UNMutableNotificationContent()
        content.title = "Timespan"
        content.body = text
        let request = UNNotificationRequest(identifier: UUID().uuidString, content: content, trigger: nil)
        UNUserNotificationCenter.current().add(request)
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        completionHandler([.banner, .list, .sound])
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        switch response.actionIdentifier {
        case Self.yesActionID:
            report("Проба 1: нажато «Да»")
            confirm("Проба 1: кнопка «Да» сработала")
        case Self.changeActionID:
            report("Проба 1: нажато «Сменить» — приложение открылось")
        case UNNotificationDefaultActionIdentifier:
            report("Проба 1: нажато само уведомление")
        default:
            break
        }
        completionHandler()
    }
}

// MARK: - 3. Системный будильник iOS 26

#if canImport(AlarmKit)
@available(iOS 26.0, *)
struct ProbeAlarmMetadata: AlarmMetadata {}

@available(iOS 26.0, *)
enum AlarmProbe {
    static func scheduleInOneMinute() async {
        do {
            let manager = AlarmManager.shared
            let auth = try await manager.requestAuthorization()
            guard auth == .authorized else {
                report("Проба 3: будильник не разрешён")
                return
            }
            let alert: AlarmPresentation.Alert
            if #available(iOS 26.1, *) {
                alert = AlarmPresentation.Alert(title: "Проба будильника")
            } else {
                alert = AlarmPresentation.Alert(
                    title: "Проба будильника",
                    stopButton: AlarmButton(text: "Стоп", textColor: .white, systemImageName: "stop.circle")
                )
            }
            let attributes = AlarmAttributes<ProbeAlarmMetadata>(
                presentation: AlarmPresentation(alert: alert),
                metadata: ProbeAlarmMetadata(),
                tintColor: .blue
            )
            let config = AlarmManager.AlarmConfiguration<ProbeAlarmMetadata>.alarm(
                schedule: .fixed(Date().addingTimeInterval(60)),
                attributes: attributes
            )
            _ = try await manager.schedule(id: UUID(), configuration: config)
            report("Проба 3: будильник зазвонит через 1 мин — выключите звук и заблокируйте экран")
        } catch {
            report("Проба 3: ошибка — \(error.localizedDescription)")
        }
    }
}
#endif

// MARK: - 4. Шум при выключенном экране

final class NoisePlayer {
    private let engine = AVAudioEngine()
    private var source: AVAudioSourceNode?

    func toggle() {
        if engine.isRunning {
            engine.stop()
            try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
            report("Проба 4: шум выключен")
            return
        }
        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.playback, mode: .default, options: [])
            try session.setActive(true)
            if source == nil {
                let sampleRate = engine.outputNode.inputFormat(forBus: 0).sampleRate
                guard let mono = AVAudioFormat(standardFormatWithSampleRate: sampleRate, channels: 1) else { return }
                let node = Self.makeBrownNoiseNode()
                engine.attach(node)
                engine.connect(node, to: engine.mainMixerNode, format: mono)
                engine.mainMixerNode.outputVolume = 0.5
                source = node
            }
            try engine.start()
            report("Проба 4: шум играет — выключите экран кнопкой сбоку")
        } catch {
            report("Проба 4: ошибка — \(error.localizedDescription)")
        }
    }

    /// Коричневый шум. Работает на звуковом потоке, поэтому без выделения памяти и блокировок.
    private static func makeBrownNoiseNode() -> AVAudioSourceNode {
        var last: Float = 0
        var seed: UInt32 = 0x1234_5678
        return AVAudioSourceNode { isSilence, _, frameCount, audioBufferList -> OSStatus in
            let buffers = UnsafeMutableAudioBufferListPointer(audioBufferList)
            for frame in 0..<Int(frameCount) {
                seed = seed &* 1_664_525 &+ 1_013_904_223
                let white = Float(seed >> 8) / Float(1 << 24) * 2 - 1
                last = (last + 0.02 * white) / 1.02
                let sample = last * 3.5
                for buffer in buffers {
                    UnsafeMutableBufferPointer<Float>(buffer)[frame] = sample
                }
            }
            isSilence.pointee = false
            return noErr
        }
    }
}
