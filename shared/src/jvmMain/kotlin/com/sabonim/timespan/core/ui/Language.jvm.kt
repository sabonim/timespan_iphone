package com.sabonim.timespan.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

/** На Windows приложение не запускается — только тесты; выбор живёт в памяти. */
actual object LanguageStore {
    private var tag: String? = null

    actual fun load(): String? = tag

    actual fun save(tag: String?) {
        this.tag = tag
    }
}

actual object LocalAppLocale {
    private val LocalAppLocale = staticCompositionLocalOf { Locale.getDefault().toLanguageTag() }

    actual val current: String
        @Composable get() = LocalAppLocale.current

    @Composable
    actual fun Provider(value: String?, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalAppLocale provides (value ?: Locale.getDefault().toLanguageTag()), content = content)
    }
}

actual fun resourceLanguageTag(): String = LanguageStore.load() ?: Locale.getDefault().toLanguageTag()
