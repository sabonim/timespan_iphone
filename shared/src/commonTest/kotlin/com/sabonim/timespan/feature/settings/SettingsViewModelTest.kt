package com.sabonim.timespan.feature.settings

import com.sabonim.timespan.core.time.epochDay
import com.sabonim.timespan.core.time.minusDays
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
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** Настройки: выбор сохраняется, час начала дня не выходит за пределы и пересчитывает историю. */
class SettingsViewModelTest {

    private val main = MainDispatcher()
    private val messages = UserMessages()
    private lateinit var env: TestEnvironment
    private lateinit var vm: SettingsViewModel

    @BeforeTest
    fun setUp() {
        main.start()
        env = main.closing(TestEnvironment())
        vm = main.keep(SettingsViewModel(env.settings, env.tracking, messages, NotificationAccess(com.sabonim.timespan.platform.notifications.NoNotifications, com.sabonim.timespan.core.ui.AppForeground())))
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
        awaitReal { vm.changeFallbackHour(1).join() }
        // Без ограничения запись отказала бы — и пришло бы сообщение об ошибке
        assertNull(messageIfAny())
        assertEquals(last, awaitReal { env.settings.current() }.dayFallbackHour)
        val state = awaitReal { vm.state.first { !it.loading && it.settings.dayFallbackHour == last } }
        assertFalse(state.canIncreaseHour)
    }

    @Test
    fun `a later day boundary moves old history to the previous day`() = runTest {
        val ids = awaitReal { env.activities.createAll(listOf(env.draft("💼"), env.draft("🍽️"))) }
        awaitReal {
            env.clock.set(env.at("2026-10-01T05:00"))
            env.tracking.switchTo(ids[0])
            env.clock.set(env.at("2026-10-01T07:00"))
            env.tracking.switchTo(ids[1])
        }
        val oct1 = LocalDate(2026, 10, 1)
        assertEquals(4, awaitReal { env.settings.current() }.dayFallbackHour)
        assertEquals(oct1, epochDay(awaitReal { env.sessions() }.first().logicalDay))

        // Граница дня 04:00 → 06:00 кнопкой: дело с 05:00 теперь относится ко вчерашнему дню
        awaitReal { vm.changeFallbackHour(1).join() }
        awaitReal { vm.changeFallbackHour(1).join() }

        assertNull(messageIfAny())
        assertEquals(6, awaitReal { env.settings.current() }.dayFallbackHour)
        assertEquals(oct1.minusDays(1), epochDay(awaitReal { env.sessions() }.first().logicalDay))
    }

    /** Сообщение об ошибке, если оно пришло: действие уже закончилось, так что оно уже в очереди. */
    private suspend fun messageIfAny() = awaitReal { withTimeoutOrNull(200) { messages.messages.first() } }
}
