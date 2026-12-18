package com.sabonim.timespan.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabonim.timespan.core.time.toMinutes
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.core.ui.catchReporting
import com.sabonim.timespan.core.ui.launchReporting
import com.sabonim.timespan.data.settings.AppSettings
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.data.settings.ThemeMode
import com.sabonim.timespan.data.settings.TimerStyle
import com.sabonim.timespan.domain.tracking.TrackingService
import com.sabonim.timespan.platform.notifications.NotificationAccess
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_load_failed
import com.sabonim.timespan.resources.error_save_failed
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime

data class SettingsUiState(
    val loading: Boolean = true,
    val settings: AppSettings = AppSettings(),
    val notificationsEnabled: Boolean = true,
) {
    val canDecreaseHour: Boolean get() = settings.dayFallbackHour > SettingsRepository.FALLBACK_HOUR_RANGE.first
    val canIncreaseHour: Boolean get() = settings.dayFallbackHour < SettingsRepository.FALLBACK_HOUR_RANGE.last
    val canDecreaseSleepGoal: Boolean get() = settings.sleepGoal.toMinutes() > AppSettings.SLEEP_GOAL_MINUTES.first
    val canIncreaseSleepGoal: Boolean get() = settings.sleepGoal.toMinutes() < AppSettings.SLEEP_GOAL_MINUTES.last
}

/**
 * Настройки — как в Android-версии (сверено на коммите `da6a4d5`), без рекламы и отчётов
 * о сбоях: их на iPhone пока нет (PLAN.md, блок 9).
 */
class SettingsViewModel(
    private val settings: SettingsRepository,
    private val tracking: TrackingService,
    private val messages: UserMessages,
    access: NotificationAccess,
) : ViewModel() {

    val state: StateFlow<SettingsUiState> = combine(settings.settings, access.enabled) { s, enabled ->
        SettingsUiState(loading = false, settings = s, notificationsEnabled = enabled)
    }
        .catchReporting(messages, Res.string.error_load_failed, SettingsUiState(loading = false))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun setTheme(mode: ThemeMode) = launchReporting(messages, Res.string.error_save_failed) { settings.setThemeMode(mode) }

    fun setTimerStyle(style: TimerStyle) =
        launchReporting(messages, Res.string.error_save_failed) { settings.setTimerStyle(style) }

    fun setReminderInterval(minutes: Int?) =
        launchReporting(messages, Res.string.error_save_failed) { settings.setReminderInterval(minutes) }

    fun setWeekStart(day: DayOfWeek) = launchReporting(messages, Res.string.error_save_failed) { settings.setWeekStart(day) }

    fun setWakeTime(time: LocalTime) = launchReporting(messages, Res.string.error_save_failed) { settings.setWakeTime(time) }

    fun setMorningPromptEnabled(enabled: Boolean) =
        launchReporting(messages, Res.string.error_save_failed) { settings.setMorningPromptEnabled(enabled) }

    /** Норма сна — на [steps] шагов по полчаса (AppSettings.SLEEP_GOAL_MINUTES), в пределах от получаса до 24 часов. */
    fun changeSleepGoal(steps: Int) = launchReporting(messages, Res.string.error_save_failed) { settings.stepSleepGoal(steps) }

    /** Новая граница дня меняет дни у всей истории — пересчёт сразу. */
    fun changeFallbackHour(by: Int) = launchReporting(messages, Res.string.error_save_failed) {
        val next = (settings.current().dayFallbackHour + by).coerceIn(SettingsRepository.FALLBACK_HOUR_RANGE)
        settings.setDayFallbackHour(next)
        tracking.recomputeAllDays()
    }
}
