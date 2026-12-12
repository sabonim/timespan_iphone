package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.core.time.toTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Ночь, с которой начался логический день [day]: легли в [bed], встали в [wake].
 * [bedMinutes] и [wakeMinutes] — минуты от полудня накануне («ночная шкала»:
 * 0 — полдень, 720 — полночь), по часам на стене в поясе сна; встали всегда позже, чем легли.
 */
data class Night(
    val day: LocalDate,
    val bed: Instant,
    val wake: Instant,
    val bedMinutes: Int,
    val wakeMinutes: Int,
    /** Пояс, в котором легли: в нём показывается время. */
    val zone: TimeZone,
    /** Цвет активности сна, с которой ночь началась. */
    val colorKey: String,
) {
    val slept: Duration get() = wake - bed
}

/** Сводка сна за показанные ночи (SPEC.md, «Статистика» → «Сон»). */
data class SleepSummary(
    /** По порядку, последняя — самая свежая. */
    val nights: List<Night>,
    val average: Duration,
    /** Обычное время — среднее по ночам, минуты ночной шкалы. */
    val usualBedMinutes: Int,
    val usualWakeMinutes: Int,
    /** Норма сна из настроек, с которой сравнивались ночи. */
    val goal: Duration,
    /** Сколько ночей спали не меньше [goal]. */
    val wellRested: Int,
    /** Шкала графика, минуты ночной шкалы: целые часы, между [axisFrom] и [axisTo] — четыре равных деления. */
    val axisFrom: Int,
    val axisTo: Int,
)

/**
 * Сон стал лучше или хуже: [average] — стрелка у среднего, [bedMinutes] и [wakeMinutes] — на сколько
 * минут позже (+) или раньше (−) обычное время; сравнивали с ночами [from]..[to].
 */
data class SleepTrend(val average: PeriodChange, val bedMinutes: Int, val wakeMinutes: Int, val from: LocalDate, val to: LocalDate)

object SleepStats {

    /** Сколько последних ночей показывает вкладка. */
    const val NIGHTS = 14

    /** За сколько дней назад искать ночи — показанные и столько же до них (сравнение): бывают дни без записанного сна. */
    const val LOOKBACK_DAYS = 60L

    private const val MINUTES_IN_DAY = 24 * 60
    private const val NOON = 12 * 60

    /** Шаг делений шкалы — час; делений четыре (пять подписей). */
    private const val AXIS_STEP = 60
    private const val AXIS_PARTS = 4

    /**
     * Ночи по сессиям логических дней: ночь дня — сон, с которого день начался
     * (подряд идущие сессии сна в его начале; так же считается «Подъём в…»).
     * День без сна в начале, с ещё идущим сном или со сном, ушедшим в следующий день, ночи не даёт.
     */
    fun nights(entries: List<SessionEntry>): List<Night> =
        entries.groupBy { it.day }
            .mapNotNull { (day, list) ->
                val sleep = list.sortedBy { it.from }.takeWhile { it.activity.isSleep }
                // День начат продолжением сна с прошлого дня (забыли переключить) — ночь уже у того дня
                if (sleep.firstOrNull()?.startsSession != true) return@mapNotNull null
                val first = sleep.first().session
                // Сон, который тянется в следующий день (кусок, разрезанный границей), — не подъём: ночи нет.
                // Иначе «ночь» забытого на неделю сна растягивала бы шкалу и средние на неделю
                val last = sleep.last()
                if (!last.endsSession) return@mapNotNull null
                val wake = last.to ?: return@mapNotNull null
                if (wake <= first.start) return@mapNotNull null
                val bedMinutes = nightMinutes(first.start.toTime(first.zone))
                // «Встали» — от «легли» по прошедшему времени: полоса ночи не рвётся в ночь перевода часов
                Night(
                    day = day,
                    bed = first.start,
                    wake = wake,
                    bedMinutes = bedMinutes,
                    wakeMinutes = bedMinutes + (wake - first.start).inWholeMinutes.toInt(),
                    zone = first.zone,
                    colorKey = sleep.first().activity.colorKey,
                )
            }
            .sortedBy { it.day }

    /** Сводка по последним [NIGHTS] ночам из [nights], «выспались» — по норме [goal]; null — ночей нет. */
    fun summary(nights: List<Night>, goal: Duration): SleepSummary? {
        val shown = nights.takeLast(NIGHTS)
        if (shown.isEmpty()) return null
        val from = shown.minOf { it.bedMinutes }.floorDiv(AXIS_STEP) * AXIS_STEP
        val span = shown.maxOf { it.wakeMinutes } - from
        // Длина шкалы — целое число часов, кратное четырём делениям
        val part = AXIS_STEP * ((span + AXIS_STEP * AXIS_PARTS - 1) / (AXIS_STEP * AXIS_PARTS)).coerceAtLeast(1)
        return SleepSummary(
            nights = shown,
            average = shown.fold(Duration.ZERO) { sum, night -> sum + night.slept } / shown.size,
            usualBedMinutes = shown.sumOf { it.bedMinutes } / shown.size,
            usualWakeMinutes = shown.sumOf { it.wakeMinutes } / shown.size,
            goal = goal,
            wellRested = shown.count { it.slept >= goal },
            axisFrom = from,
            axisTo = from + part * AXIS_PARTS,
        )
    }

    /**
     * Показанные ночи против стольких же до них (решение пользователя 2026-11-24, вариант 2 разбора):
     * у «В среднем» — стрелка, у «Ложитесь» и «Встаёте» — на сколько раньше или позже. null — ночей
     * до показанных меньше половины: сравнение было бы случайным.
     */
    fun trend(nights: List<Night>, goal: Duration): SleepTrend? {
        val before = nights.dropLast(NIGHTS).takeLast(NIGHTS)
        if (before.size < NIGHTS / 2) return null
        val now = summary(nights, goal) ?: return null
        val then = checkNotNull(summary(before, goal))
        return SleepTrend(
            average = PeriodComparison.change(now.average, then.average),
            bedMinutes = now.usualBedMinutes - then.usualBedMinutes,
            wakeMinutes = now.usualWakeMinutes - then.usualWakeMinutes,
            from = before.first().day,
            to = before.last().day,
        )
    }

    /** Время суток → минуты ночной шкалы: после полудня — тот же день (0..719), до полудня — уже следующий (720..1439). */
    fun nightMinutes(time: LocalTime): Int = (time.toSecondOfDay() / 60 - NOON).mod(MINUTES_IN_DAY)

    /** Минуты ночной шкалы → время суток на часах. */
    fun clockTime(nightMinutes: Int): LocalTime = LocalTime.fromSecondOfDay((nightMinutes + NOON).mod(MINUTES_IN_DAY) * 60)
}
