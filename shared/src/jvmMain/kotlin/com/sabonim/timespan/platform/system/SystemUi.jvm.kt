package com.sabonim.timespan.platform.system

import com.sabonim.timespan.data.settings.ThemeMode

/** На компьютере — только тесты: окна телефона нет. */
actual fun applyWindowTheme(mode: ThemeMode): Boolean = true

actual fun appVersion(): Pair<String, String> = "dev" to "0"

actual fun demoScreen(): String? = null

actual fun setKeepScreenOn(on: Boolean) = Unit
