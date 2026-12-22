package com.sabonim.timespan.domain.pomodoro

import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.testing.TestEnvironment
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Что поставлено заранее, должно совпасть с тем, что потом запишет PomodoroService; строгий режим «задним числом». */
class PomodoroAheadTest {

    private val env = TestEnvironment()

    @AfterTest
    fun tearDown() = env.close()

    private suspend fun settings() = env.settings.current().pomodoro

    private suspend fun events() =
        PomodoroAhead.events(env.pomodoro.current(), settings(), env.notificationState.strictAwaySince(), env.clock.instant())

    private suspend fun leave() = env.notificationState.setStrictAwaySince(env.clock.instant())

    private suspend fun strict() = env.settings.setPomodoroSwitch(PomodoroSwitch.STRICT_MODE, true)

    @Test
    fun `without auto-start only the end of this phase is known`() = runTest {
        assertTrue(events().isEmpty(), "idle")
        val start = env.clock.instant()
        env.pomodoro.start()
        val end = assertIs<PomodoroAhead.Event.PhaseEnd>(events().single())
        assertEquals(start + 25.minutes, end.at)
        assertEquals(PomodoroPhase.SHORT_BREAK, assertIs<PomodoroState.Awaiting>(end.state).next)

        env.pomodoro.pause()
        assertTrue(events().isEmpty(), "a pause has no end")
    }

    @Test
    fun `with auto-start the whole chain is the same as the service writes later`() = runTest {
        env.settings.setPomodoroSwitch(PomodoroSwitch.AUTO_START_BREAKS, true)
        env.settings.setPomodoroSwitch(PomodoroSwitch.AUTO_START_FOCUS, true)
        env.pomodoro.start()
        val chain = events()
        // Три фокуса, два коротких перерыва, длинный — после него всегда вопрос
        assertEquals(listOf(25, 30, 55, 60, 85, 100).map { env.clock.instant() + it.minutes }, chain.map { it.at })
        for (event in chain) {
            val expected = assertIs<PomodoroAhead.Event.PhaseEnd>(event).state
            env.clock.set(event.at)
            val real = env.pomodoro.current()
            when (expected) {
                is PomodoroState.Active -> {
                    val segment = assertIs<PomodoroState.Active>(real).segment
                    assertEquals(expected.segment.phase to expected.segment.cycle, segment.phase to segment.cycle)
                    assertEquals(expected.segment.endsAt, segment.endsAt)
                }
                is PomodoroState.Awaiting -> assertEquals(expected.next to expected.nextCycle, assertIs<PomodoroState.Awaiting>(real).let { it.next to it.nextCycle })
                PomodoroState.Idle -> error("the chain never ends idle")
            }
        }
    }

    @Test
    fun `strict focus left for ten seconds is cancelled at that moment - whenever the app opens`() = runTest {
        strict()
        env.pomodoro.start()
        env.clock.advance(5.minutes)
        leave()
        val left = env.clock.instant()
        val events = events()
        assertEquals(left + PomodoroAhead.WARN_DELAY, assertIs<PomodoroAhead.Event.StrictWarning>(events[0]).at)
        assertEquals(left + 10.seconds, assertIs<PomodoroAhead.Event.StrictCancel>(events[1]).at)
        assertEquals(2, events.size, "nothing after the cancellation")

        env.clock.advance(60.minutes)
        assertEquals(PomodoroState.Idle, env.pomodoro.current())
        val last = checkNotNull(env.pomodoroStore.last())
        assertEquals(left + 10.seconds, last.end)
        assertTrue(env.pomodoroSignals.isEmpty(), "a cancelled focus does not signal its end")
    }

    @Test
    fun `back within ten seconds - the focus goes on`() = runTest {
        strict()
        env.pomodoro.start()
        leave()
        env.clock.advance(9.seconds)
        assertIs<PomodoroState.Active>(env.pomodoro.current())
        env.notificationState.setStrictAwaySince(null)
        env.clock.advance(5.minutes)
        assertIs<PomodoroState.Active>(env.pomodoro.current())
    }

    @Test
    fun `leaving right before the end or during a break cancels nothing`() = runTest {
        strict()
        env.pomodoro.start()
        env.clock.advance(25.minutes - 5.seconds)
        leave()
        assertIs<PomodoroAhead.Event.PhaseEnd>(events().single())
        env.clock.advance(5.minutes)
        assertIs<PomodoroState.Awaiting>(env.pomodoro.current())

        env.pomodoro.start()
        assertIs<PomodoroAhead.Event.PhaseEnd>(events().single(), "a break is free")
    }

    @Test
    fun `a focus started by itself while the person is away is cancelled ten seconds later`() = runTest {
        strict()
        env.settings.setPomodoroSwitch(PomodoroSwitch.AUTO_START_FOCUS, true)
        env.pomodoro.start()
        env.clock.advance(25.minutes)
        env.pomodoro.start()
        leave()
        val breakEnd = env.clock.instant() + 5.minutes
        val events = events()
        assertEquals(listOf(breakEnd, breakEnd + 1.seconds, breakEnd + 10.seconds), events.map { it.at })
        env.clock.advance(30.minutes)
        assertEquals(PomodoroState.Idle, env.pomodoro.current())
    }

    @Test
    fun `strict mode off or paused - leaving means nothing`() = runTest {
        env.pomodoro.start()
        val focus = assertIs<PomodoroState.Active>(env.pomodoro.current()).segment
        assertNull(StrictRules.cancelAt(focus, env.clock.instant(), settings()))
        env.pomodoro.pause()
        strict()
        val paused = assertIs<PomodoroState.Active>(env.pomodoro.current()).segment
        assertNull(StrictRules.cancelAt(paused, env.clock.instant(), settings()))
        assertNull(StrictRules.guarded(env.pomodoro.current(), settings()))
    }
}
