package com.sabonim.timespan.feature.stats

import com.sabonim.timespan.domain.stats.StatsFixtures.activity
import com.sabonim.timespan.domain.stats.StatsFixtures.at
import com.sabonim.timespan.domain.stats.StatsFixtures.day
import com.sabonim.timespan.domain.stats.StatsFixtures.entry
import kotlin.test.assertEquals
import kotlin.test.Test

/** Список серий во вкладке «Серии»: строка на активность, у каждой своя серия и лампочки. */
class StreakRowsTest {

    private val today = day("2026-11-21")
    private val now = at("2026-11-21T18:00")

    @Test
    fun `a row per activity in the main screen order - each with its own streak and lamps`() {
        val later = activity(1, streak = true).copy(sortOrder = 2)
        val earlier = activity(2, streak = true).copy(sortOrder = 1)
        val sessions = listOf(
            entry("2026-11-20T10:00", "2026-11-20T11:00", 1).copy(activity = later),
            entry("2026-11-21T10:00", "2026-11-21T11:00", 1).copy(activity = later),
            // Пять минут позавчера и пять минут идущей сессии — дни не засчитаны
            entry("2026-11-19T10:00", "2026-11-19T10:05", 2).copy(activity = earlier),
            entry("2026-11-21T17:55", null, 2).copy(activity = earlier),
        )
        val rows = streakRows(StreakHistory(listOf(later, earlier), sessions), today, now)
        assertEquals(listOf(2L, 1L), rows.map { it.activity.id })
        assertEquals(0, rows[0].streak.current)
        assertEquals(List(31) { false }, rows[0].lamps)
        assertEquals(2, rows[1].streak.current)
        assertEquals(List(29) { false } + listOf(true, true), rows[1].lamps)
    }

    @Test
    fun `an activity with the switch but no history yet still gets its row`() {
        val run = activity(1, streak = true).copy(sortOrder = 1)
        val fresh = activity(2, streak = true).copy(sortOrder = 2)
        val sessions = listOf(entry("2026-11-21T10:00", "2026-11-21T11:00", 1).copy(activity = run))
        val rows = streakRows(StreakHistory(listOf(run, fresh), sessions), today, now)
        assertEquals(listOf(1L, 2L), rows.map { it.activity.id })
        assertEquals(0, rows[1].streak.current)
        assertEquals(0, rows[1].streak.record)
        assertEquals(List(31) { false }, rows[1].lamps)
        // Совсем без истории — строка всё равно есть, а не «Серий пока нет.»
        assertEquals(listOf(2L), streakRows(StreakHistory(listOf(fresh), emptyList()), today, now).map { it.activity.id })
    }

    @Test
    fun `the running session counts once it reaches ten minutes`() {
        val running = listOf(entry("2026-11-21T17:50", null, 1))
        val history = StreakHistory(listOf(running.single().activity), running)
        assertEquals(1, streakRows(history, today, now).single().streak.current)
        assertEquals(0, streakRows(history, today, at("2026-11-21T17:59")).single().streak.current)
    }
}
