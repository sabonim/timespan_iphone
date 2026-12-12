package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.core.time.WeekRules
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.core.time.daysTo
import com.sabonim.timespan.core.time.minusWeeks
import com.sabonim.timespan.core.time.plusDays
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Рекорд: сколько и в какой день. */
data class DayRecord(val duration: Duration, val day: LocalDate)

/** Итог недели, начинающейся в [start]. */
data class WeekTotal(val start: LocalDate, val duration: Duration)

/**
 * Сводка одной активности за всю историю (SPEC.md, «Статистика» → «Сводка»).
 * День — логический, как в календаре активности.
 */
data class ActivitySummary(
    /** Время по дням — из него же считаются серии ([StreakRules]). */
    val byDay: Map<LocalDate, Duration>,
    val total: Duration,
    /** Среднее по дням, когда активность была (а не по всем дням подряд). */
    val perActiveDay: Duration,
    /** Среднее за неделю с первой записи; истории меньше недели — всё записанное. */
    val perWeek: Duration,
    /** Самое долгое занятие без перерыва. */
    val longestSession: DayRecord,
    val busiestDay: DayRecord,
    val firstDay: LocalDate,
    /** Сколько дней прошло с первой записи по сегодня включительно — «34 из 47». */
    val historyDays: Long,
    /** Последние [ActivitySummaryCalculator.WEEKS] недель, текущая — последняя. */
    val weeks: List<WeekTotal>,
    /** Сколько в среднем приходится на день недели — по порядку с первого дня недели. */
    val weekdays: List<Pair<DayOfWeek, Duration>>,
    /** Насыщенность каждого часа суток (0..23): 0 — в этот час не бывает, до [ActivityCalendar.MAX_LEVEL]. */
    val hourLevels: List<Int>,
    /** Час начала двух часов подряд, на которые приходится больше всего времени. */
    val peakHour: Int,
) {
    /** Сколько дней активность была. */
    val activeDays: Int get() = byDay.size
}

object ActivitySummaryCalculator {

    /** Сколько недель в столбиках «По неделям». */
    const val WEEKS = 12

    /** Длина «обычного времени» в часах: «чаще всего с 18:00 до 20:00». */
    const val PEAK_HOURS = 2

    private const val HOURS_IN_DAY = 24
    private const val SECONDS_IN_HOUR = 3600L
    private const val SECONDS_IN_MINUTE = 60L
    private const val DAYS_IN_WEEK = 7L

    /**
     * Сводка по сессиям [entries] одной активности; идущая — до [now].
     * null — записей нет. [weekStart] — первый день недели из настроек.
     */
    fun summary(entries: List<SessionEntry>, today: LocalDate, weekStart: DayOfWeek, now: Instant): ActivitySummary? {
        val activityId = entries.firstOrNull()?.activity?.id ?: return null
        val byDay = ActivityCalendar.byDay(entries, activityId, now)
        if (byDay.isEmpty()) return null
        val total = byDay.values.fold(Duration.ZERO, Duration::plus)
        val firstDay = byDay.keys.min()
        // Ничья — самый ранний из дней: порядок HashMap на iPhone не тот, что на Android, а итог должен быть один
        val busiest = byDay.entries.sortedBy { it.key }.maxBy { it.value }
        // Самое долгое — вся сессия без перерыва, а не её кусок в одном дне
        val longest = entries.maxBy { DayStatsCalculator.sessionDuration(it, now) }
        // Сегодня входит; день не раньше первой записи (история в будущем — часы перевели назад)
        val historyDays = (firstDay.daysTo(today) + 1).coerceAtLeast(1)
        val currentWeek = WeekRules.weekStart(today, weekStart)
        return ActivitySummary(
            byDay = byDay,
            total = total,
            perActiveDay = total / byDay.size,
            perWeek = if (historyDays <= DAYS_IN_WEEK) total else total * DAYS_IN_WEEK.toInt() / historyDays.toInt(),
            longestSession = DayRecord(DayStatsCalculator.sessionDuration(longest, now), longest.session.logicalDay),
            busiestDay = DayRecord(busiest.value, busiest.key),
            firstDay = firstDay,
            historyDays = historyDays,
            weeks = (WEEKS - 1 downTo 0).map { back ->
                val start = currentWeek.minusWeeks(back.toLong())
                WeekTotal(start, (0 until DAYS_IN_WEEK).fold(Duration.ZERO) { sum, d -> sum + (byDay[start.plusDays(d)] ?: Duration.ZERO) })
            },
            weekdays = weekdays(byDay, firstDay, today, weekStart),
            hourLevels = hours(entries, now).let { hours ->
                val max = hours.max()
                hours.map { ActivityCalendar.level(it, max) }
            },
            peakHour = peakHour(hours(entries, now)),
        )
    }

    /** Среднее на день недели: всё время по этим дням, делённое на число таких дней с первой записи по сегодня. */
    private fun weekdays(byDay: Map<LocalDate, Duration>, firstDay: LocalDate, today: LocalDate, weekStart: DayOfWeek): List<Pair<DayOfWeek, Duration>> {
        val sums = HashMap<DayOfWeek, Duration>()
        byDay.forEach { (day, duration) -> sums[day.dayOfWeek] = (sums[day.dayOfWeek] ?: Duration.ZERO) + duration }
        val counts = HashMap<DayOfWeek, Long>()
        var day = firstDay
        while (day <= today) {
            counts[day.dayOfWeek] = (counts[day.dayOfWeek] ?: 0L) + 1L
            day = day.plusDays(1)
        }
        return WeekRules.days(weekStart).map { weekday ->
            val count = counts[weekday] ?: 0L
            weekday to if (count == 0L) Duration.ZERO else (sums[weekday] ?: Duration.ZERO) / count.toInt()
        }
    }

    /**
     * Сколько времени пришлось на каждый час суток по часам на стене — в поясе
     * самой сессии; в ночь перевода часов час идёт дважды или пропадает.
     */
    internal fun hours(entries: List<SessionEntry>, now: Instant): List<Duration> {
        val hours = MutableList(HOURS_IN_DAY) { Duration.ZERO }
        for (entry in entries) {
            val end = entry.to ?: now
            var at = entry.from
            while (at < end) {
                val local = at.toLocalDateTime(entry.session.zone)
                // До конца часа на стене — от самого момента, а не от «начала часа»: в поясе, где часы
                // переводят на полчаса (Лорд-Хау), начало часа плюс час даёт тот же момент — цикл бы не кончился
                val nextHour = at + (SECONDS_IN_HOUR - local.minute * SECONDS_IN_MINUTE - local.second).seconds - local.nanosecond.nanoseconds
                val until = minOf(nextHour, end)
                hours[local.hour] = hours[local.hour] + (until - at)
                at = until
            }
        }
        return hours
    }

    /** Начало [PEAK_HOURS] часов подряд (через полночь тоже) с наибольшим временем; при равенстве — раньше по суткам. */
    internal fun peakHour(hours: List<Duration>): Int =
        (0 until HOURS_IN_DAY).maxBy { start -> (0 until PEAK_HOURS).fold(Duration.ZERO) { sum, i -> sum + hours[(start + i) % HOURS_IN_DAY] } }
}
