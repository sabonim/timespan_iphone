package com.sabonim.timespan.domain.pomodoro

import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroSegment
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.domain.model.SegmentStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Лампочки окна помодоро: сколько фокусов круга пройдено. */
class PomodoroEngineFocusesDoneTest {
    private val t = Instant.parse("2026-11-17T10:00:00Z")

    private fun awaiting(phase: PomodoroPhase, cycle: Int, cycles: Int) = PomodoroState.Awaiting(
        PomodoroSegment(1, t, phase, cycle, t, 5.minutes, Duration.ZERO, null, t, SegmentStatus.DONE, false),
        PomodoroPhase.FOCUS, 1, cycles,
    )

    @Test
    fun afterFocusOrShortBreakCountsThatCycle() {
        assertEquals(2, PomodoroEngine.focusesDone(awaiting(PomodoroPhase.FOCUS, 2, 4)))
        assertEquals(3, PomodoroEngine.focusesDone(awaiting(PomodoroPhase.SHORT_BREAK, 3, 4)))
    }

    @Test
    fun afterLongBreakAllLit() {
        // Цикл длинного перерыва — 1 не бывает, но и тогда круг пройден целиком
        assertEquals(4, PomodoroEngine.focusesDone(awaiting(PomodoroPhase.LONG_BREAK, 1, 4)))
    }

    @Test
    fun cyclesReducedMidSeriesNeverOverflow() {
        assertEquals(2, PomodoroEngine.focusesDone(awaiting(PomodoroPhase.FOCUS, 3, 2)))
    }
}
