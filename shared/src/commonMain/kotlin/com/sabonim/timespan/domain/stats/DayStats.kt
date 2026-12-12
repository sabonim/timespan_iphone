package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.model.TrackedActivity
import kotlinx.datetime.LocalDate
import kotlin.time.Duration
import kotlin.time.Instant

/** Сколько времени за день ушло на активность. */
data class ActivityTotal(
    val activity: TrackedActivity,
    val duration: Duration,
    /** Доля от всего записанного за день, 0..1. */
    val share: Float,
)

/** Итоги одного логического дня (SPEC.md, «Статистика» → «День»). */
data class DayStats(
    val day: LocalDate,
    /** Сессии дня по порядку; у идущей сейчас конца нет. */
    val entries: List<SessionEntry>,
    /** По убыванию времени. */
    val totals: List<ActivityTotal>,
    val total: Duration,
    /** Конец ночного сна, с которого начался день; null — сна в начале дня нет или он ещё идёт. */
    val wakeUp: Instant?,
) {
    val isEmpty: Boolean get() = entries.isEmpty()
}

/**
 * Итоги дня — чистая функция: сессии одного логического дня → [DayStats].
 * Какие сессии относятся к дню, решил DayAssigner (логический день в БД),
 * здесь границы дня не пересчитываются (docs/code-rules.md, «Логический день»).
 */
object DayStatsCalculator {

    /** Длительность куска сессии в его дне; идущий сейчас — до [now]. */
    fun duration(entry: SessionEntry, now: Instant): Duration =
        ((entry.to ?: now) - entry.from).coerceAtLeast(Duration.ZERO)

    /** Длительность всей сессии, а не куска; идущая — до [now]. */
    fun sessionDuration(entry: SessionEntry, now: Instant): Duration =
        ((entry.session.end ?: now) - entry.session.start).coerceAtLeast(Duration.ZERO)

    fun compute(day: LocalDate, entries: List<SessionEntry>, now: Instant): DayStats {
        val byActivity = LinkedHashMap<Long, Pair<TrackedActivity, Duration>>()
        entries.forEach { entry ->
            val (activity, sum) = byActivity[entry.activity.id] ?: (entry.activity to Duration.ZERO)
            byActivity[entry.activity.id] = activity to sum.plus(duration(entry, now))
        }
        val total = byActivity.values.fold(Duration.ZERO) { acc, (_, d) -> acc.plus(d) }
        val totals = byActivity.values
            .map { (activity, d) ->
                ActivityTotal(activity, d, if (total == Duration.ZERO) 0f else d.inWholeMilliseconds.toFloat() / total.inWholeMilliseconds)
            }
            .sortedByDescending { it.duration }

        // Сон в начале дня — подряд идущие сессии сна; подъём — конец последней из них.
        // Сон разрезан границей дня (забыли переключить) — это не подъём
        val wakeUp = entries.takeWhile { it.activity.isSleep }.lastOrNull()?.takeIf { it.endsSession }?.to

        return DayStats(day, entries, totals, total, wakeUp)
    }

    /**
     * Итог каждого логического дня — то же число, что «Всего» в «Дне» (решение пользователя
     * 2026-11-24: справа у полос «Недели» и «Месяца» — сколько было в дне, а не почти всегда 24 ч
     * календарных суток). Куски уже разложены по дням (DaySplitter).
     */
    fun dayTotals(entries: List<SessionEntry>, now: Instant): Map<LocalDate, Duration> =
        entries.groupBy { it.day }.mapValues { (_, list) -> list.fold(Duration.ZERO) { sum, entry -> sum + duration(entry, now) } }
}
