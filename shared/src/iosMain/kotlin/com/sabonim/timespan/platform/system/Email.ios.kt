package com.sabonim.timespan.platform.system

import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice

/**
 * UIApplication.open(_:options:completionHandler:): «если ни одно приложение не умеет такую
 * схему, completion вызывается с false», вызывается на главном потоке; mailto в списке схем
 * UIKit, LSApplicationQueriesSchemes этому методу не нужен (в отличие от canOpenURL, который
 * к тому же устаревает с iOS 27: «пробуйте открыть и обрабатывайте неудачу»).
 * developer.apple.com/documentation/uikit/uiapplication/open(_:options:completionhandler:),
 * …/canopenurl(_:), прочитано 19.12.2026.
 */
actual fun openEmail(email: FeedbackEmail, onFailed: () -> Unit) {
    openUrl(mailtoUrl(email)) { mailOpened ->
        if (!mailOpened) openUrl(email.fallbackUrl) { pageOpened -> if (!pageOpened) onFailed() }
    }
}

private fun openUrl(url: String, done: (Boolean) -> Unit) {
    val nsUrl = NSURL.URLWithString(url) ?: return done(false)
    UIApplication.sharedApplication.openURL(nsUrl, options = emptyMap<Any?, Any>(), completionHandler = { ok -> done(ok) })
}

/** UIDevice.model («iPhone») и systemVersion (developer.apple.com/documentation/uikit/uidevice, прочитано 19.12.2026). */
actual fun deviceInfo(): Pair<String, String> {
    val device = UIDevice.currentDevice
    return device.model to device.systemVersion
}
