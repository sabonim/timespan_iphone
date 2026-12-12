package com.sabonim.timespan.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import com.sabonim.timespan.core.time.AppClock
import com.sabonim.timespan.core.time.AppLocale
import kotlinx.coroutines.delay
import kotlin.time.Instant

/** Часы для экранов — те же [AppClock], что в логике (из AppContainer через корень приложения). */
val LocalClock = staticCompositionLocalOf<AppClock> { error("LocalClock not provided") }

/** Тёмная ли сейчас тема приложения (может отличаться от системной). */
val LocalDarkTheme = staticCompositionLocalOf { false }

/** Язык интерфейса — для форматирования дат и времени (язык, на котором приложение говорит). */
@Composable
fun currentLocale(): AppLocale = spokenLocale(LocalAppLocale.current)

/** Текущее время, обновляется ровно на границе каждой секунды. */
@Composable
fun rememberNow(): State<Instant> {
    val clock = LocalClock.current
    return produceState(clock.instant(), clock) {
        while (true) {
            delay(1000 - clock.millis() % 1000)
            value = clock.instant()
        }
    }
}
