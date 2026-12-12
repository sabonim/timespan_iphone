package com.sabonim.timespan.domain.pomodoro

import com.sabonim.timespan.data.settings.PomodoroLength
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.domain.model.SegmentStatus
import com.sabonim.timespan.testing.TestEnvironment
import com.sabonim.timespan.testing.awaitReal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * Помодоро на настоящей БД: фазы, пауза, опоздавший будильник, сигнал, итоги (SPEC.md, «Помодоро»).
 * Проверки уведомлений, будильника, вибрации и звука из Android-версии — в блоках 5–6
 * (там появятся их iOS-части).
 */
class PomodoroServiceTest {

    private lateinit var env: TestEnvironment

    @BeforeTest
    fun setUp() {
        env = TestEnvironment(TimeZone.of("Europe/Berlin"))
    }

    @AfterTest
    fun tearDown() = env.close()

    private suspend fun active() = env.pomodoro.current() as PomodoroState.Active

    private suspend fun awaiting() = env.pomodoro.current() as PomodoroState.Awaiting

    private fun minutes(m: Long): Duration = m.minutes

    private suspend fun autoStartAll() {
        env.settings.setPomodoroSwitch(PomodoroSwitch.AUTO_START_BREAKS, true)
        env.settings.setPomodoroSwitch(PomodoroSwitch.AUTO_START_FOCUS, true)
    }

    @Test
    fun `start opens the first focus of the full length`() = runTest {
        val start = env.clock.instant()
        env.pomodoro.start()
        val segment = active().segment
        assertEquals(PomodoroPhase.FOCUS to 1, segment.phase to segment.cycle)
        assertEquals(start + minutes(25), segment.endsAt)
    }

    @Test
    fun `a paused phase never ends - resume pushes the end by the pause`() = runTest {
        val start = env.clock.instant()
        env.pomodoro.start()
        env.clock.advance(minutes(10))
        env.pomodoro.pause()
        // На паузе хоть час — фаза стоит
        env.clock.set(start + minutes(70))
        assertEquals(minutes(15), active().segment.remaining(env.clock.instant()))
        assertNull(active().segment.endsAt, "paused segment has no end to wait for")

        env.pomodoro.resume()
        assertEquals(start + minutes(85), active().segment.endsAt)
        assertTrue(env.pomodoroSignals.isEmpty())
    }

    @Test
    fun `without auto-start the phase ends on time - signals once and waits for a button`() = runTest {
        val start = env.clock.instant()
        env.pomodoro.start()
        env.clock.advance(minutes(24))
        assertTrue(env.pomodoro.current() is PomodoroState.Active)

        // Будильник опоздал на 6 минут — фокус всё равно закрыт в свой срок
        env.clock.advance(minutes(7))
        val waiting = awaiting()
        assertEquals(start + minutes(25), env.pomodoroStore.get(waiting.finished.id)?.end)
        assertEquals(PomodoroPhase.SHORT_BREAK, waiting.next)
        env.pomodoro.current()
        assertEquals(1, env.pomodoroSignals.size, "one phase end - one signal")

        env.pomodoro.start()
        assertEquals(PomodoroPhase.SHORT_BREAK, active().segment.phase)
        assertEquals(env.clock.instant(), active().segment.start)
    }

    @Test
    fun `auto-start catches up a late alarm and stops after the long break`() = runTest {
        autoStartAll()
        env.settings.setPomodoroLength(PomodoroLength.LONG_BREAK_EVERY, 2)
        val start = env.clock.instant()
        env.pomodoro.start()
        // Фокус 25 + перерыв 5 + фокус 25 + длинный 15 = 70 мин; проспали два часа
        env.clock.advance(2.hours)
        val waiting = awaiting()

        val run = env.pomodoroStore.run(start)
        assertEquals(
            listOf(PomodoroPhase.FOCUS, PomodoroPhase.SHORT_BREAK, PomodoroPhase.FOCUS, PomodoroPhase.LONG_BREAK),
            run.map { it.phase },
        )
        assertEquals(listOf(1, 1, 2, 2), run.map { it.cycle })
        // Встык: каждая фаза начинается в конец предыдущей, а не «когда проснулись»
        run.zipWithNext { a, b -> assertEquals(a.end, b.start) }
        assertEquals(start + minutes(70), run.last().end)
        assertEquals(PomodoroPhase.FOCUS to 1, waiting.next to waiting.nextCycle)
        assertEquals(1, env.pomodoroSignals.size, "caught up in one go - one signal")
    }

    @Test
    fun `the series ends by itself - praise after its last focus - once - through the long break - not after it`() = runTest {
        env.settings.setPomodoroLength(PomodoroLength.LONG_BREAK_EVERY, 2)
        suspend fun praise() = awaitReal { env.pomodoro.observeSeriesPraise().first() }
        env.pomodoro.start()
        env.clock.advance(minutes(25))
        env.pomodoro.current()
        assertNull(praise(), "first focus - not the end of the series")
        env.pomodoro.start() // короткий перерыв
        env.clock.advance(minutes(5))
        env.pomodoro.start() // фокус 2 — последний в серии
        env.clock.advance(minutes(10))
        env.pomodoro.current()
        assertNull(praise(), "the last focus is still running")

        env.clock.advance(minutes(15))
        env.pomodoro.current()
        val waiting = checkNotNull(praise()) { "the last focus is done - praise while the long break waits" }
        assertEquals(2, waiting.summary.sessions)
        assertEquals(minutes(50), waiting.summary.focus)

        env.pomodoro.start() // длинный перерыв
        assertEquals(waiting.focusId, praise()?.focusId, "still praised during the long break")
        env.pomodoro.praiseSeen(waiting.focusId)
        assertNull(praise(), "seen - not again")

        env.clock.advance(minutes(15))
        env.pomodoro.current()
        assertNull(praise(), "not after the long break")
    }

    @Test
    fun `the next series is praised again for its own focuses - stop in a praised long break gives no second summary`() = runTest {
        env.settings.setPomodoroLength(PomodoroLength.LONG_BREAK_EVERY, 1)
        suspend fun praise() = awaitReal { env.pomodoro.observeSeriesPraise().first() }
        env.pomodoro.start()
        env.clock.advance(minutes(25))
        env.pomodoro.current()
        val first = checkNotNull(praise())
        env.pomodoro.start() // длинный перерыв
        // Число циклов поменяли посреди длинного перерыва — похвала та же
        env.settings.setPomodoroLength(PomodoroLength.LONG_BREAK_EVERY, 4)
        assertEquals(first.focusId, praise()?.focusId)
        env.settings.setPomodoroLength(PomodoroLength.LONG_BREAK_EVERY, 1)
        env.pomodoro.praiseSeen(first.focusId)
        assertNull(env.pomodoro.stop(), "already praised - Stop shows nothing")

        env.pomodoro.start() // новая серия
        env.clock.advance(minutes(25))
        env.pomodoro.current()
        val second = checkNotNull(praise())
        assertTrue(second.focusId > first.focusId)
        assertEquals(1, second.summary.sessions, "only the new series")
    }

    @Test
    fun `a series stopped by hand is not praised again`() = runTest {
        env.settings.setPomodoroLength(PomodoroLength.LONG_BREAK_EVERY, 1)
        env.pomodoro.start()
        env.clock.advance(minutes(25))
        env.pomodoro.stop()
        assertNull(awaitReal { env.pomodoro.observeSeriesPraise().first() })
    }

    @Test
    fun `fewer cycles set mid-run - the long break comes at once`() = runTest {
        env.settings.setPomodoroLength(PomodoroLength.LONG_BREAK_EVERY, 4)
        env.pomodoro.start()
        env.clock.advance(minutes(25))
        env.pomodoro.start() // короткий перерыв
        env.clock.advance(minutes(5))
        env.pomodoro.start() // фокус 2
        env.settings.setPomodoroLength(PomodoroLength.LONG_BREAK_EVERY, 2)
        env.clock.advance(minutes(25))
        assertEquals(PomodoroPhase.LONG_BREAK, awaiting().next)
    }

    @Test
    fun `a new round after the long break keeps counting the same sitting`() = runTest {
        env.settings.setPomodoroLength(PomodoroLength.LONG_BREAK_EVERY, 1)
        val start = env.clock.instant()
        env.pomodoro.start()
        env.clock.advance(minutes(25))
        assertEquals(PomodoroPhase.LONG_BREAK, awaiting().next)
        env.pomodoro.start()
        env.clock.advance(minutes(15))
        awaiting()
        env.pomodoro.start() // «Новый помодоро»

        val focus = active().segment
        assertEquals(PomodoroPhase.FOCUS to 1, focus.phase to focus.cycle)
        assertEquals(start, focus.runStart)
    }

    @Test
    fun `stop sums the finished and the cut focus - pauses excluded`() = runTest {
        env.pomodoro.start()
        env.clock.advance(minutes(25))
        env.pomodoro.start() // перерыв не считается фокусом
        env.clock.advance(minutes(5))
        env.pomodoro.start()
        env.clock.advance(minutes(4))
        env.pomodoro.pause()
        env.clock.advance(minutes(20))
        env.pomodoro.resume()
        env.clock.advance(minutes(6))

        val summary = checkNotNull(env.pomodoro.stop())
        assertEquals(1, summary.sessions)
        assertEquals(minutes(35), summary.focus)
        assertEquals(PomodoroState.Idle, env.pomodoro.current())
        assertEquals(SegmentStatus.STOPPED, env.pomodoroStore.last()?.status)
    }

    @Test
    fun `a new run after stop has its own totals`() = runTest {
        env.pomodoro.start()
        env.clock.advance(minutes(25))
        val first = checkNotNull(env.pomodoro.stop())
        assertEquals(1 to minutes(25), first.sessions to first.focus)
        assertNull(env.pomodoro.stop(), "nothing to stop twice")

        env.pomodoro.start()
        env.clock.advance(minutes(3))
        val second = checkNotNull(env.pomodoro.stop())
        assertEquals(0 to minutes(3), second.sessions to second.focus)
    }

    @Test
    fun `stop while paused counts the work before the pause`() = runTest {
        env.pomodoro.start()
        env.clock.advance(minutes(8))
        env.pomodoro.pause()
        env.clock.advance(1.hours)
        assertEquals(minutes(8), checkNotNull(env.pomodoro.stop()).focus)
    }

    @Test
    fun `clock set back during a pause counts that pause as zero - never negative`() = runTest {
        val start = env.clock.instant()
        env.pomodoro.start()
        env.clock.advance(minutes(10))
        env.pomodoro.pause()
        env.clock.set(start + minutes(5)) // часы перевели назад
        env.pomodoro.resume()
        // Отрицательная пауза сдвинула бы конец раньше начала отсчёта
        assertEquals(start + minutes(25), active().segment.endsAt)
    }

    @Test
    fun `skipping a break starts the next focus now - focus itself cannot be skipped`() = runTest {
        env.pomodoro.start()
        env.pomodoro.skipBreak()
        assertEquals(PomodoroPhase.FOCUS, active().segment.phase, "focus is not skipped")

        env.clock.advance(minutes(25))
        env.pomodoro.start() // короткий перерыв
        env.clock.advance(minutes(2))
        env.pomodoro.skipBreak()

        val focus = active().segment
        assertEquals(PomodoroPhase.FOCUS to 2, focus.phase to focus.cycle)
        assertEquals(env.clock.instant(), focus.start)
        val skipped = env.pomodoroStore.run(focus.runStart)[1]
        assertEquals(SegmentStatus.SKIPPED to env.clock.instant(), skipped.status to skipped.end)
    }

    @Test
    fun `interrupt stops only the focus it was asked about`() = runTest {
        env.pomodoro.start()
        val focusId = active().segment.id
        env.clock.advance(minutes(25))
        env.pomodoro.start() // уже перерыв, пока человек думал
        env.pomodoro.interrupt(focusId)
        assertEquals(PomodoroPhase.SHORT_BREAK, active().segment.phase)

        env.pomodoro.interrupt(active().segment.id)
        assertEquals(PomodoroState.Idle, env.pomodoro.current())
    }

    @Test
    fun `a stale alarm after stop shows nothing`() = runTest {
        env.pomodoro.start()
        env.pomodoro.stop()
        env.clock.advance(minutes(25))
        // Android-версия будила здесь systemSync (старый будильник); его часть — уведомление
        // и будильник — в блоках 5–6. Здесь — то, что он делает с помодоро: спрашивает состояние.
        env.pomodoro.current()
        assertTrue(env.pomodoroSignals.isEmpty())
    }

    @Test
    fun `auto-start breaks only - the break starts by itself - the next focus waits`() = runTest {
        env.settings.setPomodoroSwitch(PomodoroSwitch.AUTO_START_BREAKS, true)
        env.pomodoro.start()
        env.clock.advance(minutes(25))
        assertEquals(PomodoroPhase.SHORT_BREAK, active().segment.phase)
        env.clock.advance(minutes(5))
        assertEquals(PomodoroPhase.FOCUS, awaiting().next)
    }

    @Test
    fun `auto-start next pomodoro only - the break waits - after it the focus starts by itself`() = runTest {
        env.settings.setPomodoroSwitch(PomodoroSwitch.AUTO_START_FOCUS, true)
        env.pomodoro.start()
        env.clock.advance(minutes(25))
        assertEquals(PomodoroPhase.SHORT_BREAK, awaiting().next)
        env.pomodoro.start()
        env.clock.advance(minutes(5))
        assertEquals(PomodoroPhase.FOCUS to 2, active().segment.let { it.phase to it.cycle })
    }

    /*
     * Не перенесены — проверяют только системную часть (уведомления, будильник, вибрация,
     * звук, каналы; блоки 5–6):
     * `alarm follows the running phase - phase end alerts only while the app is closed`,
     * `auto-started break - alert says until when across the autumn clock change - alarm moves on`,
     * `auto-started phase while the app is open - a message on screen - no notification`,
     * `phase notifications off - nothing pops up`,
     * `long break offered when the round is due - round done after it`,
     * `ongoing notification counts the pomodoro down - lock screen shows only the pomodoro`,
     * `without exact alarms the shade says until when instead of a countdown that could go negative`,
     * `a broken pomodoro record still leaves the shade and reminders working`,
     * `pomodoro alerts are silent in the channel - sound and vibration are the app's own`,
     * `vibration follows its switch`,
     * `the tune is the upcoming phase's - break after focus - focus after break`,
     * `the old sounding pomodoro channel is gone after the update`.
     */
}
