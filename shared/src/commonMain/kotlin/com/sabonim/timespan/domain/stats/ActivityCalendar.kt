package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.core.time.atDay
import com.sabonim.timespan.core.time.minusMonths
import com.sabonim.timespan.core.time.plusDays
import com.sabonim.timespan.core.time.plusWeeks
import com.sabonim.timespan.core.time.previousOrSame
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.yearMonth
import kotlin.time.Duration
import kotlin.time.Instant
import kotlin.math.ceil

/**
 * Календарь активности (SPEC.md, «Статистика» → «Активность», виды «Месяц» и «Год»): в какие дни
 * человек ею занимался и сколько. День — логический (его посчитал
 * DayAssigner), здесь границы дня не пересчитываются.
 */
object ActivityCalendar {

    /** Самый насыщенный цвет тепловой карты; 0 — дела в этот день не было. */
    const val MAX_LEVEL = 4

    /** Сколько времени по дням ушло на активность [activityId]; дни без неё не попадают. */
    fun byDay(entries: List<SessionEntry>, activityId: Long, now: Instant): Map<LocalDate, Duration> {
        val days = HashMap<LocalDate, Duration>()
        for (entry in entries) {
            if (entry.activity.id != activityId) continue
            val duration = DayStatsCalculator.duration(entry, now)
            if (duration == Duration.ZERO) continue
            days[entry.day] = (days[entry.day] ?: Duration.ZERO) + duration
        }
        return days
    }

    /**
     * Насыщенность дня от 1 до [MAX_LEVEL] — доля от самого долгого дня [max]
     * в показанном отрезке (так видно и тех, кто уделяет делу 10 минут, и тех, кто 8 часов).
     */
    fun level(duration: Duration?, max: Duration): Int {
        if (duration == null || duration == Duration.ZERO || max == Duration.ZERO) return 0
        val share = duration.inWholeMilliseconds.toDouble() / max.inWholeMilliseconds
        return ceil(share * MAX_LEVEL).toInt().coerceIn(1, MAX_LEVEL)
    }

    /**
     * Дни [from]..[to] по неделям (неделя с [firstDay]): строки месяца и столбцы
     * тепловой карты. Дни вне отрезка — null (пустые клетки по краям).
     */
    fun weeks(from: LocalDate, to: LocalDate, firstDay: DayOfWeek): List<List<LocalDate?>> =
        generateSequence(from.previousOrSame(firstDay)) { it.plusWeeks(1L) }
            .takeWhile { it <= to }
            .map { weekStart -> (0L until 7L).map { weekStart.plusDays(it).takeIf { day -> day >= from && day <= to } } }
            .toList()

    fun monthWeeks(month: YearMonth, firstDay: DayOfWeek): List<List<LocalDate?>> =
        weeks(month.firstDay, month.lastDay, firstDay)

    /** Насыщенность каждого дня отрезка — от самого долгого дня в нём. */
    fun levels(days: Map<LocalDate, Duration>): Map<LocalDate, Int> {
        val max = days.values.maxOrNull() ?: return emptyMap()
        return days.mapValues { (_, duration) -> level(duration, max) }
    }

    /** Сколько месяцев в тепловой карте: строк. */
    const val HEATMAP_MONTHS = 12

    /** Столбцов в тепловой карте: самый длинный месяц. */
    const val HEATMAP_DAYS = 31

    /** Месяцы тепловой карты сверху вниз: последние 12, текущий — последний. */
    fun heatmapMonths(today: LocalDate): List<YearMonth> =
        (HEATMAP_MONTHS - 1 downTo 0).map { today.yearMonth.minusMonths(it.toLong()) }

    /** Отрезок, за который читаются дни карты: с первого числа самого раннего месяца по [today]. */
    fun heatmapRange(today: LocalDate): Pair<LocalDate, LocalDate> = heatmapMonths(today).first().atDay(1) to today

    /**
     * Строка карты: дни месяца [month] в столбцах 1..[HEATMAP_DAYS]. Нет дня в
     * месяце (30 февраля) или он ещё не наступил — null, пустое место.
     */
    fun heatmapRow(month: YearMonth, today: LocalDate): List<LocalDate?> =
        (1..HEATMAP_DAYS).map { day -> if (day <= month.numberOfDays) month.atDay(day).takeIf { it <= today } else null }

    /** Дело для календаря: выбранное, а если его нет (удалили) — первое в ленте. */
    fun <T> pick(items: List<T>, selected: (T) -> Boolean): T? = items.firstOrNull(selected) ?: items.firstOrNull()
}
