package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.core.time.at
import com.sabonim.timespan.core.time.daysTo
import com.sabonim.timespan.core.time.minusDays
import com.sabonim.timespan.core.time.plusDays
import com.sabonim.timespan.core.time.toTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Как итог дела изменился к прошлому периоду. */
sealed interface PeriodChange {
    data class More(val by: Duration) : PeriodChange

    data class Less(val by: Duration) : PeriodChange

    /** Разница меньше [PeriodComparison.SAME_BELOW] — стрелка была бы шумом. */
    data object Same : PeriodChange

    /** В прошлом периоде дела не было. */
    data object New : PeriodChange
}

/**
 * Сравнение «Недели» и «Месяца» с прошлым периодом (SPEC.md, «Статистика»).
 * Идущий период сравнивается с такой же частью прошлого — до того же дня и часа:
 * иначе среда выглядела бы провалом против целой прошлой недели.
 */
object PeriodComparison {

    /** Разницу меньше этой стрелкой не показываем. */
    val SAME_BELOW: Duration = 5.minutes

    /**
     * Часть прошлого периода: дни [first]..[last]. [cutShare] — последний день
     * считается только до этой доли суток; null — период целиком.
     */
    data class Span(val first: LocalDate, val last: LocalDate, val cutShare: Float? = null) {
        val whole: Boolean get() = cutShare == null
    }

    /**
     * С чем сравнивать период [first]..[last]: прошлый начинается в [previousFirst]
     * и кончается накануне [first]. Период уже кончился — прошлый целиком; идёт —
     * столько же дней, что прошло к [today], и последний из них — до доли суток [cutShare]
     * (её спрашивают только у идущего периода: законченный от времени не зависит).
     */
    fun previous(first: LocalDate, last: LocalDate, previousFirst: LocalDate, today: LocalDate, cutShare: (LocalDate) -> Float): Span {
        val previousLast = first.minusDays(1)
        if (last < today) return Span(previousFirst, previousLast)
        val sameDay = previousFirst.plusDays(first.daysTo(today))
        // Прошлый месяц короче (30 марта против февраля): он уже кончился — целиком
        return if (sameDay > previousLast) Span(previousFirst, previousLast) else Span(previousFirst, sameDay, cutShare(sameDay))
    }

    /**
     * Доля суток [date], прошедшая к тому же времени на часах, что сейчас ([now] в поясе [zone]):
     * «до того же часа» — по циферблату. Доля сегодняшних суток тут не годится: в день перевода
     * часов сутки 23 или 25 ч, и та же доля пришлась бы в прошлом периоде на другой час.
     */
    fun sameTimeShare(now: Instant, date: LocalDate, zone: TimeZone): Float =
        dayShare(date.at(now.toTime(zone), zone), date, zone)

    /** Какая доля суток [date] пояса [zone] прошла к [now]; в день перевода часов сутки 23 или 25 ч. */
    fun dayShare(now: Instant, date: LocalDate, zone: TimeZone): Float {
        val start = date.atStartOfDayIn(zone)
        val end = date.plusDays(1).atStartOfDayIn(zone)
        return ((now - start).inWholeMilliseconds.toFloat() / (end - start).inWholeMilliseconds).coerceIn(0f, 1f)
    }

    /** Время по делам (id дела → сколько) за дни [span] из кусков [pieces]. */
    fun totals(pieces: Map<LocalDate, List<TimelinePiece>>, span: Span): Map<Long, Duration> {
        val totals = HashMap<Long, Duration>()
        for ((date, day) in pieces) {
            if (date < span.first || date > span.last) continue
            val cut = span.cutShare.takeIf { date == span.last }
            for (piece in day) {
                val counted = if (cut == null) piece.duration else piece.until(cut)
                if (counted != Duration.ZERO) totals[piece.activity.id] = (totals[piece.activity.id] ?: Duration.ZERO) + counted
            }
        }
        return totals
    }

    /** Часть куска до доли суток [share]. */
    private fun TimelinePiece.until(share: Float): Duration = when {
        from >= share -> Duration.ZERO
        to <= share -> duration
        else -> (duration.inWholeMilliseconds * ((share - from) / (to - from))).toLong().milliseconds
    }

    /**
     * Есть ли с чем сравнивать: история ([historyFirst] — её первый день; null — истории нет)
     * началась не позже прошлого периода [span]. Иначе его дни до первой записи сошли бы за
     * «ничего не делали», и у всех итогов стояло бы «больше».
     */
    fun comparable(span: Span, historyFirst: LocalDate?): Boolean = historyFirst != null && historyFirst <= span.first

    /**
     * Стрелки для итогов [current] (id дела → изменение). null — сравнивать не с чем:
     * в прошлом периоде ничего не записано.
     */
    fun changes(current: List<Pair<TrackedActivity, Duration>>, previous: Map<Long, Duration>): Map<Long, PeriodChange>? {
        if (previous.isEmpty()) return null
        return current.associate { (activity, duration) -> activity.id to change(duration, previous[activity.id]) }
    }

    /**
     * Сравнение по целым минутам — как итоги показаны на экране: иначе «32ч 10мин»
     * против «28ч 10мин» дало бы «3ч 59мин».
     */
    fun change(current: Duration, previous: Duration?): PeriodChange {
        val before = previous?.let(::wholeMinutes)
        if (before == null || before == Duration.ZERO) return PeriodChange.New
        val diff = wholeMinutes(current) - before
        return when {
            diff.absoluteValue < SAME_BELOW -> PeriodChange.Same
            diff.isNegative() -> PeriodChange.Less(diff.absoluteValue)
            else -> PeriodChange.More(diff)
        }
    }

    /** Целые минуты, остаток отбрасывается (как `Duration.ofMinutes(toMinutes())` в Android-версии). */
    private fun wholeMinutes(duration: Duration): Duration = duration.inWholeMinutes.minutes
}
