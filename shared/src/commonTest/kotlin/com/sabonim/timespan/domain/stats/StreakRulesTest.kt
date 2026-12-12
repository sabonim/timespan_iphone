package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.core.time.minusDays
import com.sabonim.timespan.core.time.plusDays
import com.sabonim.timespan.domain.stats.StatsFixtures.at
import com.sabonim.timespan.domain.stats.StatsFixtures.day
import com.sabonim.timespan.domain.stats.StatsFixtures.entry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.datetime.LocalDate

/** Серии «дней подряд»: что считается днём, когда серия жива и где рекорд. */
class StreakRulesTest {

    private val today = day("2026-11-21")
    private val enough = 10.minutes

    /** Дни «сколько дней назад» → время. */
    private fun days(vararg back: Pair<Int, Duration>): Map<LocalDate, Duration> = back.associate { (n, d) -> today.minusDays(n.toLong()) to d }

    private fun counted(vararg back: Int) = days(*back.map { it to enough }.toTypedArray())

    @Test
    fun `no days - no streak`() {
        val streak = StreakRules.streak(emptyMap(), today)
        assertEquals(0, streak.current)
        assertEquals(0, streak.record)
        assertNull(streak.since)
        assertNull(streak.recordFrom)
        assertEquals(1, streak.todayOrdinal)
    }

    @Test
    fun `a day counts from ten minutes - not a second less`() {
        assertEquals(1, StreakRules.streak(days(0 to 10.minutes), today).current)
        assertEquals(0, StreakRules.streak(days(0 to 599.seconds), today).current)
    }

    @Test
    fun `today counted - it is the last day of the streak`() {
        val streak = StreakRules.streak(counted(0, 1, 2), today)
        assertEquals(3, streak.current)
        assertTrue(streak.todayCounted)
        assertEquals(today.minusDays(2), streak.since)
        assertEquals(3, streak.todayOrdinal)
    }

    @Test
    fun `today not counted yet does not break the streak - today would be the next day`() {
        val streak = StreakRules.streak(counted(1, 2, 3) + days(0 to 4.minutes), today)
        assertEquals(3, streak.current)
        assertFalse(streak.todayCounted)
        assertEquals(today.minusDays(3), streak.since)
        assertEquals(4, streak.todayOrdinal)
    }

    @Test
    fun `yesterday missed - the streak is over - the record stays`() {
        val streak = StreakRules.streak(counted(2, 3, 4, 5), today)
        assertEquals(0, streak.current)
        assertNull(streak.since)
        assertEquals(4, streak.record)
        assertEquals(today.minusDays(5), streak.recordFrom)
        assertEquals(today.minusDays(2), streak.recordTo)
        assertEquals(1, streak.todayOrdinal)
    }

    @Test
    fun `the record is the longest run in history - a short day splits a run`() {
        // 9..6 — четыре дня, потом день на 5 минут, потом 4..3 и идущая серия 1..0
        val byDay = counted(9, 8, 7, 6, 4, 3, 1, 0) + days(5 to 5.minutes)
        val streak = StreakRules.streak(byDay, today)
        assertEquals(2, streak.current)
        assertEquals(4, streak.record)
        assertEquals(today.minusDays(9), streak.recordFrom)
        assertEquals(today.minusDays(6), streak.recordTo)
    }

    @Test
    fun `two runs of the same length - the record is the earlier one`() {
        val streak = StreakRules.streak(counted(9, 8, 5, 4), today)
        assertEquals(2, streak.record)
        assertEquals(today.minusDays(9), streak.recordFrom)
        assertEquals(today.minusDays(8), streak.recordTo)
    }

    @Test
    fun `the running streak can be the record itself`() {
        val streak = StreakRules.streak(counted(0, 1, 2, 3, 4, 8, 9), today)
        assertEquals(5, streak.current)
        assertEquals(5, streak.record)
        assertEquals(today, streak.recordTo)
    }

    @Test
    fun `days after today are ignored - the clock was set back`() {
        val streak = StreakRules.streak(counted(0, 1) + mapOf(today.plusDays(1) to enough), today)
        assertEquals(2, streak.current)
        assertTrue(streak.todayCounted)
    }

    @Test
    fun `lamps - the last days - today is the last lamp`() {
        val byDay = counted(0, 1, 3) + days(2 to 3.minutes)
        assertEquals(listOf(false, true, false, true, true), StreakRules.lamps(byDay, today, 5))
    }

    @Test
    fun `milestones - round days only`() {
        assertEquals(listOf(3, 7, 14, 30, 50, 100, 200), (1..200).filter(StreakRules::isMilestone))
    }

    private val now = at("2026-11-21T18:00")

    /** Два засчитанных дня перед сегодняшним — сегодня третий. */
    private fun twoDaysBefore() = listOf(
        entry("2026-11-19T18:00", "2026-11-19T18:30"),
        entry("2026-11-20T18:00", "2026-11-20T18:30"),
    )

    @Test
    fun `the first start on a round day - praised - today is the third day`() {
        // Только что запустили: сегодня ещё не засчитан, но он третий по счёту
        val streak = StreakRules.milestoneToday(twoDaysBefore() + entry("2026-11-21T18:00", null), today, now)
        assertEquals(3, streak?.todayOrdinal)
        assertEquals(2, streak?.record)
    }

    @Test
    fun `started in the past - today is already counted - still the third day and the record is before today`() {
        // «Началось 20 минут назад»: день засчитан — он третий, а не четвёртый; рекорд до сегодня — два дня,
        // как и при запуске «сейчас»: окно скажет «самая длинная серия», а не «ваш рекорд — 3 дня»
        val streak = StreakRules.milestoneToday(twoDaysBefore() + entry("2026-11-21T17:40", null), today, now)
        assertEquals(3, streak?.todayOrdinal)
        assertEquals(2, streak?.record)
    }

    @Test
    fun `the second start on the same day - not praised again`() {
        val entries = twoDaysBefore() + entry("2026-11-21T08:00", "2026-11-21T08:05") + entry("2026-11-21T18:00", null)
        assertNull(StreakRules.milestoneToday(entries, today, now))
    }

    @Test
    fun `not a round day - a broken streak - no history - not praised`() {
        assertNull(StreakRules.milestoneToday(listOf(entry("2026-11-20T18:00", "2026-11-20T18:30"), entry("2026-11-21T18:00", null)), today, now))
        // Вчера пропущено: сегодня — первый день новой серии
        val broken = listOf(entry("2026-11-18T18:00", "2026-11-18T18:30"), entry("2026-11-19T18:00", "2026-11-19T18:30"), entry("2026-11-21T18:00", null))
        assertNull(StreakRules.milestoneToday(broken, today, now))
        assertNull(StreakRules.milestoneToday(emptyList(), today, now))
    }
}
