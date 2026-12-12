// Запуск приложения и экран Compose — по github.com/Kotlin/KMP-App-Template (прочитан 12.12.2026).
// Делегат уведомлений ставится до конца запуска —
// developer.apple.com/documentation/usernotifications/unusernotificationcenterdelegate
import Shared
import SwiftUI
import UIKit

final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        NotificationProbe.shared.register()
        return true
    }
}

@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) var appDelegate

    var body: some Scene {
        WindowGroup {
            ComposeView().ignoresSafeArea()
        }
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController(probes: SwiftProbes.shared)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

/// Показать строку состояния на экране Compose.
func report(_ text: String) {
    DispatchQueue.main.async {
        ProbeActionsKt.reportProbe(text: text)
    }
}
