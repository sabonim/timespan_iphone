package com.sabonim.timespan.platform.system

import com.sabonim.timespan.data.settings.ThemeMode
import platform.Foundation.NSBundle
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

/**
 * Свой стиль окна: «если это окно, стиль действует на всё в нём, включая показанное поверх»
 * (developer.apple.com/documentation/uikit/uiview/overrideuserinterfacestyle, прочитано
 * 18.12.2026). Значки строки состояния iOS красит по нему же. «Как в системе» —
 * Unspecified: окно снова следует за телефоном.
 */
actual fun applyWindowTheme(mode: ThemeMode): Boolean {
    val window = appWindow() ?: return false
    window.overrideUserInterfaceStyle = when (mode) {
        ThemeMode.SYSTEM -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
        ThemeMode.LIGHT -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
        ThemeMode.DARK -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
    }
    return true
}

/** CFBundleShortVersionString и CFBundleVersion из Info.plist (в project.yml — MARKETING_VERSION и CURRENT_PROJECT_VERSION). */
actual fun appVersion(): Pair<String, String> {
    val bundle = NSBundle.mainBundle
    val name = bundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: "?"
    val code = bundle.objectForInfoDictionaryKey("CFBundleVersion") as? String ?: "?"
    return name to code
}

/**
 * Окно приложения: ключевое окно сцены (developer.apple.com/documentation/uikit/uiwindowscene/keywindow),
 * а пока его нет — первое окно сцены. Сцена у нас одна (UIApplicationSupportsMultipleScenes: false).
 */
internal fun appWindow(): UIWindow? {
    for (scene in UIApplication.sharedApplication.connectedScenes) {
        val windowScene = scene as? UIWindowScene ?: continue
        windowScene.keyWindow?.let { return it }
        (windowScene.windows.firstOrNull() as? UIWindow)?.let { return it }
    }
    return null
}

/** Верхний экран окна — с него показывают системные окна (выбор фото). */
internal fun topViewController(): UIViewController? {
    var top = appWindow()?.rootViewController ?: return null
    while (true) top = top.presentedViewController ?: return top
}

/** Параметры запуска — NSProcessInfo.arguments (developer.apple.com/documentation/foundation/processinfo/arguments). */
actual fun demoScreen(): String? {
    val args = NSProcessInfo.processInfo.arguments
    val i = args.indexOf(DEMO_ARG)
    return if (i >= 0) args.getOrNull(i + 1) as? String else null
}

private const val DEMO_ARG = "-timespanDemo"

/**
 * «Если true, экран не гаснет сам; выключайте, только когда нужно, и верните false» —
 * developer.apple.com/documentation/uikit/uiapplication/isidletimerdisabled (прочитано 22.12.2026).
 */
actual fun setKeepScreenOn(on: Boolean) {
    UIApplication.sharedApplication.idleTimerDisabled = on
}
