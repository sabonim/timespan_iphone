package com.sabonim.timespan.feature.pomodoro

import com.sabonim.timespan.core.ui.PomodoroOverlay
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.data.settings.PomodoroLength
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.testing.MainDispatcher
import com.sabonim.timespan.testing.TestEnvironment
import com.sabonim.timespan.testing.awaitReal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** Окна помодоро поверх экранов: «пора отдохнуть» и итоги. */
class PomodoroPromptViewModelTest {

    private val main = MainDispatcher()
    private val overlay = PomodoroOverlay()

    private lateinit var env: TestEnvironment
    private lateinit var vm: PomodoroPromptViewModel

    @BeforeTest
    fun setUp() {
        main.start()
        env = main.closing(TestEnvironment())
        vm = main.keep(PomodoroPromptViewModel(env.pomodoro, env.settings, overlay, UserMessages()))
    }

    @AfterTest
    fun tearDown() = main.finish()

    /** Первый фокус кончился — ждёт перерыва. */
    private suspend fun focusDone() = awaitReal {
        env.pomodoro.start()
        env.clock.advance(25.minutes)
        env.pomodoro.current()
    }

    private suspend fun awaitingShown() = awaitReal { vm.state.first { it.awaiting != null } }.awaiting

    @Test
    fun `waiting phase is offered only while the pomodoro screen is closed`() = runTest {
        focusDone()
        backgroundScope.launch { vm.state.collect {} }
        val awaiting = checkNotNull(awaitingShown())

        overlay.screenShown()
        awaitReal { vm.state.first { it.awaiting == null } }
        overlay.screenHidden()
        assertEquals(awaiting, awaitingShown())
    }

    @Test
    fun `closing the window past the buttons hides it for that phase only`() = runTest {
        focusDone()
        backgroundScope.launch { vm.state.collect {} }
        val awaiting = checkNotNull(awaitingShown())
        vm.dismissPrompt(awaiting.finished.id)
        awaitReal { vm.state.first { it.awaiting == null } }

        // Следующая фаза кончилась — новое окно
        vm.startNext().join()
        env.clock.advance(5.minutes)
        env.pomodoro.current()
        assertEquals(PomodoroState.Awaiting::class, awaitingShown()?.let { it::class })
    }

    @Test
    fun `finish shows the summary - done clears it`() = runTest {
        focusDone()
        backgroundScope.launch { vm.state.collect {} }
        awaitingShown()
        vm.finish().join()
        val summary = awaitReal { vm.state.first { it.summary != null } }.summary
        assertEquals(1, summary?.sessions)

        vm.dismissSummary()
        assertNull(awaitReal { vm.state.first { it.summary == null } }.summary)
    }

    @Test
    fun `the last focus of a series brings the praise - seen - gone - the waiting window stays`() = runTest {
        focusDone()
        backgroundScope.launch { vm.state.collect {} }
        assertNull(awaitingShown().let { vm.state.value.seriesPraise }, "first of three focuses")
        // Серия из одного цикла: только что законченный фокус — последний
        env.settings.setPomodoroLength(PomodoroLength.LONG_BREAK_EVERY, 1)
        val praise = checkNotNull(awaitReal { vm.state.first { it.seriesPraise != null } }.seriesPraise)
        assertEquals(1, praise.summary.sessions)

        vm.praiseSeen(praise.focusId).join()
        val after = awaitReal { vm.state.first { it.seriesPraise == null } }
        assertEquals(PomodoroPhase.LONG_BREAK, after.awaiting?.next, "the long break is still offered")
    }

    @Test
    fun `strict focus keeps the screen on by itself - a break does not`() = runTest {
        env.settings.setPomodoroSwitch(PomodoroSwitch.STRICT_MODE, true)
        env.pomodoro.start()
        backgroundScope.launch { vm.state.collect {} }
        assertTrue(awaitReal { vm.state.first { it.keepScreenOn } }.keepScreenOn)

        env.clock.advance(25.minutes)
        env.pomodoro.start()
        awaitReal { vm.state.first { !it.keepScreenOn } }
    }
}
