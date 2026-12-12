package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.core.time.minusDays
import com.sabonim.timespan.core.time.plusDays
import kotlinx.datetime.LocalDate
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Серия дней подряд у активности.
 * [current] — сколько засчитанных дней подряд до сегодня (или до вчера, если сегодня
 * ещё не засчитан: сегодняшний день серию не рвёт), [since] — её первый день;
 * [record] — самая длинная серия за всю историю и её дни [recordFrom]..[recordTo].
 */
data class Streak(
    val current: Int,
    val since: LocalDate?,
    val todayCounted: Boolean,
    val record: Int,
    val recordFrom: LocalDate?,
    val recordTo: LocalDate?,
) {
    /**
     * Какой по счёту день подряд идёт сегодня: «7-й день подряд». Сегодня уже засчитан —
     * он и есть последний день серии, ещё нет — станет следующим.
     */
    val todayOrdinal: Int get() = if (todayCounted) current else current + 1
}

/**
 * Серии «столько дней подряд» (SPEC.md, «Статистика» → «Серии»). День — логический
 * (его посчитал DayAssigner): ночь после полуночи — ещё вчерашний день.
 */
object StreakRules {

    /** День засчитан, если активность шла хотя бы столько: случайное короткое включение серию не продлит. */
    val MIN_DAY: Duration = 10.minutes

    /** «Круглые» дни серии, в которые хвалим; дальше — каждые [MILESTONE_STEP]. */
    private val MILESTONES = setOf(3, 7, 14, 30, 50)
    private const val MILESTONE_STEP = 100

    fun counted(duration: Duration?): Boolean = duration != null && duration >= MIN_DAY

    /** Серия по времени активности в днях [byDay] (дни без неё не попадают). */
    fun streak(byDay: Map<LocalDate, Duration>, today: LocalDate): Streak {
        val days = byDay.filterValues(::counted).keys.filter { it <= today }.sorted()
        var record = 0
        var recordFrom: LocalDate? = null
        var recordTo: LocalDate? = null
        var run = 0
        var runFrom: LocalDate? = null
        var previous: LocalDate? = null
        for (day in days) {
            if (previous != null && previous.plusDays(1) == day) {
                run++
            } else {
                run = 1
                runFrom = day
            }
            if (run > record) {
                record = run
                recordFrom = runFrom
                recordTo = day
            }
            previous = day
        }
        val todayCounted = previous == today
        // Последняя серия жива, если кончается сегодня или вчера
        val alive = previous != null && previous >= today.minusDays(1)
        return Streak(
            current = if (alive) run else 0,
            since = runFrom.takeIf { alive },
            todayCounted = todayCounted,
            record = record,
            recordFrom = recordFrom,
            recordTo = recordTo,
        )
    }

    /** Лампочки последних [count] дней, сегодня — последняя: горит засчитанный день. */
    fun lamps(byDay: Map<LocalDate, Duration>, today: LocalDate, count: Int): List<Boolean> =
        (count - 1 downTo 0).map { counted(byDay[today.minusDays(it.toLong())]) }

    /**
     * Серия, за которую пора хвалить: активность только что запустили — по её истории [entries]
     * (вместе с идущей сессией). Хвалим в «круглый» день и только при первом запуске за день [today]:
     * вернулись к делу второй раз — окно не повторяется. Не пора — null.
     *
     * Серия в ответе — по вчерашний день: сегодняшний в неё не входит, даже если активность
     * запустили «20 минут назад» и он уже засчитан. Иначе рекорд в окне включал бы сегодня,
     * и «Это ваша самая длинная серия!» при таком запуске не показалось бы никогда.
     */
    fun milestoneToday(entries: List<SessionEntry>, today: LocalDate, now: Instant): Streak? {
        val activityId = entries.firstOrNull()?.activity?.id ?: return null
        if (entries.count { it.day == today } != 1) return null
        return streak(ActivityCalendar.byDay(entries, activityId, now) - today, today).takeIf { isMilestone(it.todayOrdinal) }
    }

    /** Хвалить ли за [ordinal]-й день подряд. */
    fun isMilestone(ordinal: Int): Boolean = ordinal in MILESTONES || (ordinal > 0 && ordinal % MILESTONE_STEP == 0)
}
