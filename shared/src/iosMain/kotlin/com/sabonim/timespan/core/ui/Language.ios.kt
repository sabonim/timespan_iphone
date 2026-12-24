package com.sabonim.timespan.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import platform.Foundation.NSLocale
import platform.Foundation.NSUserDefaults
import platform.Foundation.preferredLanguages

private const val LANG_KEY = "AppleLanguages"
private const val CHOICE_KEY = "timespan.language"

actual object LanguageStore {
    actual fun load(): String? = NSUserDefaults.standardUserDefaults.stringForKey(CHOICE_KEY)

    actual fun save(tag: String?) {
        val defaults = NSUserDefaults.standardUserDefaults
        if (tag == null) {
            defaults.removeObjectForKey(CHOICE_KEY)
            // «Как в системе» выбран явно — снимаем и язык ресурсов: iOS вернёт языки телефона
            defaults.removeObjectForKey(LANG_KEY)
        } else {
            defaults.setObject(tag, CHOICE_KEY)
            // Сразу, а не при перерисовке экрана ([LocalAppLocale.Provider]): уведомления берут тексты раньше,
            // а в фоне экран не перерисовывается вовсе
            defaults.setObject(arrayListOf(tag), LANG_KEY)
        }
    }
}

/**
 * По kotlinlang.org/docs/multiplatform/compose-resource-environment.html, раздел «iOS» (прочитано 12.12.2026).
 * Отличие: при `null` язык не снимается — его мог выбрать сам человек в «Настройках» iPhone
 * (язык приложения); снимается только явным «как в системе» ([LanguageStore.save]).
 */
actual object LocalAppLocale {
    private val LocalAppLocale = staticCompositionLocalOf { NSLocale.preferredLanguages.first() as String }

    actual val current: String
        @Composable get() = LocalAppLocale.current

    @Composable
    actual fun Provider(value: String?, content: @Composable () -> Unit) {
        // Меняет языки, которые iOS отдаёт в `NSLocale.preferredLanguages`
        if (value != null) NSUserDefaults.standardUserDefaults.setObject(arrayListOf(value), LANG_KEY)
        val new = NSLocale.preferredLanguages.first() as String
        CompositionLocalProvider(LocalAppLocale provides new) {
            content()
        }
    }
}

actual fun resourceLanguageTag(): String = NSLocale.preferredLanguages.first() as String
