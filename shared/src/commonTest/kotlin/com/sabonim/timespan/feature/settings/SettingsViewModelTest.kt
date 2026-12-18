package com.sabonim.timespan.feature.settings

import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.data.settings.ThemeMode
import com.sabonim.timespan.data.settings.TimerStyle
import com.sabonim.timespan.platform.notifications.NotificationAccess
import com.sabonim.timespan.testing.MainDispatcher
import com.sabonim.timespan.testing.TestEnvironment
import com.sabonim.timespan.testing.awaitReal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Настройки: выбор сохраняется, час начала дня не выходит за пределы. */
class SettingsViewModelTest {

    private val main = MainDispatcher()
    private lateinit var env: TestEnvironment
    private lateinit var vm: SettingsViewModel

    @BeforeTest
    fun setUp() {
        main.start()
        env = main.closing(TestEnvironment())
        vm = main.keep(SettingsViewModel(env.settings, env.tracking, UserMessages(), NotificationAccess()))
    }

    @AfterTest
    fun tearDown() = main.finish()

    @Test
    fun `theme and timer style are saved`() = runTest {
        vm.setTheme(ThemeMode.DARK)
        vm.setTimerStyle(TimerStyle.FLIP)
        val s = awaitReal { env.settings.settings.first { it.themeMode == ThemeMode.DARK && it.timerStyle == TimerStyle.FLIP } }
        assertEquals(TimerStyle.FLIP, s.timerStyle)
    }

    @Test
    fun `day boundary stops at the last hour`() = runTest {
        val last = SettingsRepository.FALLBACK_HOUR_RANGE.last
        awaitReal { env.settings.setDayFallbackHour(last) }
        vm.changeFallbackHour(1)
        val state = awaitReal { vm.state.first { !it.loading && it.settings.dayFallbackHour == last } }
        assertFalse(state.canIncreaseHour)
    }
}
