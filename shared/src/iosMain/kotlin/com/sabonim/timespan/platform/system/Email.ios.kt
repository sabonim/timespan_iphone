package com.sabonim.timespan.platform.system

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.posix.uname
import platform.posix.utsname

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

/**
 * Модель — код вида «iPhone15,2», как Build.MODEL в Android-версии (AboutSection.kt там):
 * поле machine из uname(3), «Machine hardware platform» (developer.apple.com/library/archive/
 * documentation/System/Conceptual/ManPages_iPhoneOS/man3/uname.3.html, прочитано 19.12.2026).
 * Не вышло — UIDevice.model («iPhone»). Перед кодом — название модели, если оно есть в
 * таблице (DeviceModel.kt; решение пользователя 21.12.2026). Версия — UIDevice.systemVersion
 * (developer.apple.com/documentation/uikit/uidevice, прочитано 19.12.2026).
 */
@OptIn(ExperimentalForeignApi::class)
actual fun deviceInfo(): Pair<String, String> {
    val device = UIDevice.currentDevice
    val machine = memScoped {
        val info = alloc<utsname>()
        if (uname(info.ptr) == 0) info.machine.toKString() else ""
    }
    return deviceModelLabel(machine.ifBlank { device.model }) to device.systemVersion
}
