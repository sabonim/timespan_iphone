package com.sabonim.timespan.platform.notifications

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Включены ли уведомления — для экранов (плашка на главном, шаг онбординга).
 * Уведомления на iPhone — блок 5 (PLAN.md). До него разрешение не спрашивается и плашки нет:
 * считаем «включены», чтобы не звать человека туда, где ещё нечего включать.
 */
class NotificationAccess {
    val enabled: Flow<Boolean> = flowOf(true)

    fun isEnabled(): Boolean = true

    /** Можно ли показать системный запрос разрешения (шаг онбординга) — с блока 5. */
    fun needsRuntimePermission(): Boolean = false

    fun refresh() = Unit
}
