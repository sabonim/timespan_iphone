package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.domain.model.CurrentSession
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.tracking.DayChange
import kotlinx.datetime.LocalDate
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Вечерняя сводка (SPEC.md, «Похвала»): легли спать — уведомление с итогами
 * дня, как в «Дне» под диаграммой. Чистые правила; показывает SystemSync.
 *
 * Какой день закончился, решает не своё правило, а DayAssigner (docs/code-rules.md,
 * «Логический день»): сводка нужна, только если сон начинает новый логический
 * день. Дневной сон день не делит, а ночью встали и легли снова — это тот же
 * новый день: сводки нет ни там, ни там.
 */
object EveningSummary {

    /**
     * Сон должен продлиться столько, прежде чем подводить день: передумали сразу —
     * сводки нет. 10 секунд (решение пользователя: ждать 10 минут не хочется).
     */
    val SETTLE: Duration = 10.seconds

    /** Позже этого после начала сна сводка уже некстати (телефон был выключен, проснулись). */
    val WINDOW: Duration = 2.hours

    /** Что делать: подвести день [day] за сон [sleepId]; проверить снова в [checkAt]. */
    data class Decision(val day: LocalDate? = null, val sleepId: Long? = null, val checkAt: Instant? = null)

    /**
     * [current] — идущая сессия; [entries] — сессии дня сна и дня до него;
     * [summedSleep] — сон, за который сводка уже была. Задремали вечером и легли
     * позже — у нового сна своя сводка, она заменит прежнюю (день стал полнее).
     */
    fun decide(current: CurrentSession?, entries: List<SessionEntry>, summedSleep: Long?, now: Instant): Decision {
        if (current == null || !current.activity.isSleep || current.session.id == summedSleep) return Decision()
        val start = current.session.start
        val before = entries.lastOrNull { it.session.end == start } ?: return Decision()
        if (!DayChange(before.session.logicalDay, current.session.logicalDay).newDay) return Decision()
        val slept = now - start
        return when {
            slept > WINDOW -> Decision()
            slept < SETTLE -> Decision(checkAt = start + SETTLE)
            else -> Decision(day = before.session.logicalDay, sleepId = current.session.id)
        }
    }

    /** Итоги дня [day] — только закрытые сессии: идущий сон уже про ночь. */
    fun stats(day: LocalDate, entries: List<SessionEntry>, now: Instant): DayStats =
        DayStatsCalculator.compute(day, entries.filter { it.day == day && it.session.end != null }, now)
}
