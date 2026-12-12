package com.sabonim.timespan.domain.model

import kotlin.time.Instant

/** «Не беспокоить» (SPEC.md, «Напоминания и уведомления»). */
sealed interface DoNotDisturb {
    /** 1, 2, 3 ч, до утра — тишина на срок, смена активности её не снимает (только вопрос). */
    data class Until(val end: Instant) : DoNotDisturb

    /** До смены активности: действует, пока идёт сессия [sessionId]. */
    data class UntilSwitch(val sessionId: Long) : DoNotDisturb

    /** Действует ли сейчас для текущей сессии [currentSessionId]. */
    fun isActive(currentSessionId: Long?, now: Instant): Boolean = when (this) {
        is Until -> now < end
        is UntilSwitch -> sessionId == currentSessionId
    }
}

/** Что человек выбирает в меню «Не беспокоить». */
enum class DndOption { HOUR_1, HOUR_2, HOUR_3, UNTIL_SWITCH, UNTIL_MORNING }

/** Состояние напоминаний, которое не выводится из БД: живёт в DataStore. */
data class ReminderState(
    /** Последнее «Да» или последнее напоминание: следующее — через интервал от него. */
    val anchor: Instant? = null,
    val doNotDisturb: DoNotDisturb? = null,
)
