package com.sabonim.timespan.platform.notifications

import com.sabonim.timespan.core.ui.AppForeground
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Включены ли уведомления — для экранов (плашка, онбординг, настройки) и для SystemSync.
 * iOS не сообщает о смене разрешения, поэтому проверяем заново, когда приложение возвращается
 * на экран (человек был в «Настройках») и после ответа на системный запрос ([refresh]).
 */
class NotificationAccess(
    private val system: NotificationSystem,
    foreground: AppForeground,
) {
    private val refreshes = MutableStateFlow(0)

    /** Последний известный ответ; null — ещё не спрашивали систему. */
    private val known = MutableStateFlow<NotificationAuth?>(null)

    val enabled: Flow<Boolean> = combine(foreground.visible, refreshes) { _, _ -> Unit }
        .map { system.authorization().also { known.value = it } == NotificationAuth.AUTHORIZED }
        .distinctUntilChanged()

    fun isEnabled(): Boolean = known.value == NotificationAuth.AUTHORIZED

    /**
     * Можно ли показать системный запрос (шаг онбординга). Пока ответа системы нет — считаем, что
     * можно: онбординг идёт при первом запуске, когда разрешение ещё не спрашивали.
     */
    fun needsRuntimePermission(): Boolean = known.value.let { it == null || it == NotificationAuth.NOT_DETERMINED }

    fun refresh() = refreshes.update { it + 1 }

    /**
     * «Включить уведомления»: пока iOS может спросить — системный запрос; спросить больше нельзя
     * («повторный запрос не показывается», developer.apple.com/documentation/usernotifications/
     * asking-permission-to-use-notifications, прочитано 21.12.2026) — «Настройки» приложения.
     * [leaving] — приложение открывает чужой экран (для строгого режима это не уход).
     */
    suspend fun enable(leaving: () -> Unit, stayed: () -> Unit) {
        if (system.authorization() == NotificationAuth.NOT_DETERMINED) {
            system.requestAuthorization()
        } else {
            leaving()
            if (!system.openSettings()) stayed()
        }
        refresh()
    }
}
