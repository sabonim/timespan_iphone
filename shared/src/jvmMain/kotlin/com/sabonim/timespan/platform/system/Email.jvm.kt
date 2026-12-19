package com.sabonim.timespan.platform.system

/** На компьютере — только тесты: почтовой программы нет. */
actual fun openEmail(email: FeedbackEmail, onFailed: () -> Unit) = onFailed()

actual fun deviceInfo(): Pair<String, String> = "JVM" to "0"
