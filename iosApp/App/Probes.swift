// Пробы блока 0, что ещё не стали частью приложения (будильник и шум — блок 6; уведомление и живой
// таймер стали ей в блоке 5). Источники (прочитаны 12.12.2026):
// 3. developer.apple.com/documentation/alarmkit/scheduling-an-alarm-with-alarmkit,
//    developer.apple.com/documentation/alarmkit/alarmpresentation/alert-swift.struct
//    (с iOS 26.1 кнопку «Стоп» даёт система, старый init — только для 26.0)
// 4. developer.apple.com/documentation/avfoundation/configuring-your-app-for-media-playback,
//    developer.apple.com/documentation/avfaudio/avaudiosourcenode
import AVFAudio
import Foundation
import Shared
import SwiftUI

#if canImport(AlarmKit)
import AlarmKit
#endif

final class SwiftProbes: NSObject, ProbeActions {
    static let shared = SwiftProbes()
    private let noise = NoisePlayer()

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
