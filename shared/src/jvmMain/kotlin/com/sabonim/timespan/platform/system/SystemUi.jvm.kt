package com.sabonim.timespan.platform.system

import com.sabonim.timespan.data.settings.ThemeMode

/** На компьютере — только тесты: окна телефона нет. */
actual fun applyWindowTheme(mode: ThemeMode) = Unit

actual fun appVersion(): Pair<String, String> = "dev" to "0"

actual fun demoScreen(): String? = null
