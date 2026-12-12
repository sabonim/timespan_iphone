package com.sabonim.timespan.feature.tracker

import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.ui.AppForeground
import com.sabonim.timespan.core.ui.FreedomName
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.domain.tracking.TrackingService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * Вход в приложение: забытый сон (сон дольше суток) становится «Свободой»
 * (TrackingService.trimForgottenSleep; решение пользователя 2026-11-24 — при открытии
 * приложения). Окна «С возвращением!» больше нет (решение пользователя 2026-11-25: обе его
 * кнопки только закрывали окно).
 *
 * Слушает [AppForeground], а не Activity: смена языка, поворот и переходы
 * между экранами — не вход в приложение.
 */
class AppOpenController constructor(
    private val tracking: TrackingService,
    private val messages: UserMessages,
    private val foreground: AppForeground,
    private val freedomName: FreedomName,
    private val scope: CoroutineScope,
) {
    /** Вызывается один раз при запуске (AppContainer.start), после [AppForeground.start]. */
    fun start() {
        scope.launch {
            // StateFlow отдаёт только смены значения: каждое «видно» — вход в приложение
            foreground.visible.filter { it }.collect { trimForgottenSleep() }
        }
    }

    private suspend fun trimForgottenSleep() {
        try {
            tracking.trimForgottenSleep()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Беда с данными видна человеку; попробуем при следующем входе
            messages.reportError(Res.string.error_sleep_trim_failed, e, freedomName.get())
        }
    }
}
