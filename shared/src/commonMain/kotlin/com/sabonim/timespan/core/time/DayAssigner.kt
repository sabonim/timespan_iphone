package com.sabonim.timespan.core.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** Константы правила «граница дня» (SPEC.md, «Граница дня»). */
object DayRules {
    /** Сон, начатый в этом окне, считается ночным. Окно переходит через полночь. */
    val NIGHT_WINDOW_START: LocalTime = LocalTime(18, 0)
    val NIGHT_WINDOW_END: LocalTime = LocalTime(6, 0)

    /** Сон не меньше этой длины — ночной, когда бы ни начался. */
    val NIGHT_MIN_DURATION: Duration = 3.hours

    /** Запасная граница дня по умолчанию, если сон не отмечен. */
    const val DEFAULT_FALLBACK_HOUR = 4

    /**
     * Легли позже полуночи, но до этого часа — всё бодрствование до сна ещё
     * вчерашний день, запасной час его не делит (решение пользователя: легли в 6:06 —
     * дела в 5:10 ещё вчерашние). Не легли и к полудню — день сменил запасной час.
     */
    val LATE_BEDTIME_LIMIT: LocalTime = LocalTime(12, 0)

    /**
     * Версия правила. Правило поменялось (новая версия приложения) — при запуске вся
     * история пересчитывается один раз: иначе старые дни остались бы по-прежнему.
     * 2 — поздний отход ко сну ([LATE_BEDTIME_LIMIT]); 3 — долгие сессии делятся по дням ([DaySplitter]):
     * ночной сон длиннее суток — день, в который легли, а не в который встали.
     */
    const val VERSION = 3

    /** Насколько назад от изменённой сессии пересчитываются дни. */
    val RECOMPUTE_MARGIN: Duration = 3.days
}

/** Сессия глазами [DayAssigner]: только то, что нужно для границы дня. */
data class DaySession(
    val id: Long,
    val start: Instant,
    /** null — сессия идёт сейчас. */
    val end: Instant?,
    val zone: TimeZone,
    val isSleep: Boolean,
)

/**
 * Единственное место, где считается логический день (docs/code-rules.md, «Архитектура»).
 *
 * 1. Подряд идущие сессии сна — один блок. Блок ночной, если начался в
 *    [DayRules.NIGHT_WINDOW_START]–[DayRules.NIGHT_WINDOW_END] или длится не меньше
 *    [DayRules.NIGHT_MIN_DURATION]. Ночной блок относится к дню, в который
 *    человек проснулся (дата окончания блока).
 * 2. Любая другая сессия — дата `start − fallbackHour`. Кроме бодрствования перед
 *    поздним ночным сном: если ночной сон начнётся в тот же календарный день до
 *    [DayRules.LATE_BEDTIME_LIMIT], запасной час день не меняет — это ещё вчера.
 * 3. День никогда не идёт назад: каждая сессия получает не меньше, чем предыдущая.
 *    Долгая сессия, разрезанная по дням ([DaySplitter]), — не меньше дня её последнего куска.
 */
object DayAssigner {

    /**
     * @param sessions сессии по возрастанию начала, встык.
     * @param previousDay логический день сессии, идущей перед первой из [sessions]
     *   (null — это самые первые сессии).
     */
    fun assign(
        sessions: List<DaySession>,
        previousDay: LocalDate?,
        fallbackHour: Int,
        now: Instant,
    ): Map<Long, LocalDate> {
        val result = LinkedHashMap<Long, LocalDate>(sessions.size)
        val nextNight = nextNightStarts(sessions, now)
        var prevDay = previousDay
        var i = 0
        while (i < sessions.size) {
            val session = sessions[i]
            if (!session.isSleep) {
                val day = ordinaryDay(session, prevDay, nextNight[i], fallbackHour)
                result[session.id] = day
                prevDay = lastPieceDay(session, day, fallbackHour, now)
                i++
                continue
            }
            var last = i
            while (last + 1 < sessions.size && sessions[last + 1].isSleep) last++
            val block = sessions.subList(i, last + 1)
            if (isNightBlock(block, now)) {
                val day = later(prevDay, nightBlockDay(block))
                block.forEach {
                    result[it.id] = day
                    prevDay = later(prevDay, lastPieceDay(it, day, fallbackHour, now))
                }
            } else {
                // Дневной сон день не делит — обычные сессии (и перед поздним сном — тоже ещё вчера)
                block.forEachIndexed { k, it ->
                    val day = ordinaryDay(it, prevDay, nextNight[i + k], fallbackHour)
                    result[it.id] = day
                    prevDay = lastPieceDay(it, day, fallbackHour, now)
                }
            }
            i = last + 1
        }
        return result
    }

    /**
     * День обычной сессии (дело или дневной сон): по запасному часу — кроме бодрствования
     * перед поздним ночным сном, тогда ещё вчера.
     */
    private fun ordinaryDay(session: DaySession, prevDay: LocalDate?, nextNight: Instant?, fallbackHour: Int): LocalDate {
        val fallback = fallbackDay(session, fallbackHour)
        val stayUp = prevDay != null && fallback == prevDay.plusDays(1) && lateBedtime(nextNight, fallback, session.zone)
        return if (stayUp) checkNotNull(prevDay) else later(prevDay, fallback)
    }

    /** Для каждой сессии — начало ближайшего ночного блока после неё (null — его нет). */
    private fun nextNightStarts(sessions: List<DaySession>, now: Instant): Array<Instant?> {
        val result = arrayOfNulls<Instant>(sessions.size)
        var next: Instant? = null
        var i = sessions.size - 1
        while (i >= 0) {
            result[i] = next
            if (sessions[i].isSleep) {
                // Начало блока сна, в который входит i: идём к его первой сессии
                var first = i
                while (first - 1 >= 0 && sessions[first - 1].isSleep) first--
                var last = i
                while (last + 1 < sessions.size && sessions[last + 1].isSleep) last++
                val block = sessions.subList(first, last + 1)
                for (k in first..i) result[k] = next
                if (isNightBlock(block, now)) next = block.first().start
                i = first - 1
            } else {
                i--
            }
        }
        return result
    }

    /** Ночной сон начнётся в календарный день [day] до [DayRules.LATE_BEDTIME_LIMIT]. */
    private fun lateBedtime(nightStart: Instant?, day: LocalDate, zone: TimeZone): Boolean {
        val start = nightStart?.toLocalDateTime(zone) ?: return false
        return start.date == day && start.time < DayRules.LATE_BEDTIME_LIMIT
    }

    private fun isNightBlock(block: List<DaySession>, now: Instant): Boolean =
        isNight(block.first().start, block.last().end ?: now, block.first().zone)

    /** Ночной ли сон [start]–[end]: начался в ночном окне или длился не меньше трёх часов. */
    private fun isNight(start: Instant, end: Instant, zone: TimeZone): Boolean {
        val startTime = start.toTime(zone)
        val inWindow = startTime >= DayRules.NIGHT_WINDOW_START || startTime < DayRules.NIGHT_WINDOW_END
        return inWindow || between(start, end) >= DayRules.NIGHT_MIN_DURATION
    }

    /**
     * День ночного блока — день, в который проснулись. Но не позже утра после того, как легли
     * (уснул вечером — завтра, после полуночи — сегодня): проспал дольше (забыли переключить «Сон») —
     * блок начинает этот день, а следующие дни достаются ему кусками ([DaySplitter]).
     */
    private fun nightBlockDay(block: List<DaySession>): LocalDate {
        val start = block.first().start.toLocalDateTime(block.first().zone)
        val morning = if (start.hour >= 12) start.date.plusDays(1) else start.date
        val last = block.last()
        val woke = last.end?.toDate(last.zone) ?: return morning
        return minOf(woke, morning)
    }

    private fun lastPieceDay(session: DaySession, day: LocalDate, fallbackHour: Int, now: Instant): LocalDate =
        DaySplitter.lastDay(session.start, session.end, session.zone, day, fallbackHour, now)

    // Часы на циферблате, а не прошедшее время: в дни перевода часов
    // ZonedDateTime.minusHours сдвинул бы границу на час
    private fun fallbackDay(session: DaySession, fallbackHour: Int): LocalDate =
        session.start.toLocalDateTime(session.zone).minusHours(fallbackHour).date

    private fun later(a: LocalDate?, b: LocalDate): LocalDate = if (a == null || b > a) b else a
}
