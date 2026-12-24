package com.sabonim.timespan.feature.pomodoro

import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_load_failed
import com.sabonim.timespan.resources.error_pomodoro_failed
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabonim.timespan.core.ui.PomodoroOverlay
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.core.ui.catchReporting
import com.sabonim.timespan.core.ui.launchReporting
import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.domain.pomodoro.PomodoroService
import com.sabonim.timespan.platform.noise.NoiseController
import com.sabonim.timespan.platform.noise.NoiseSilence
import com.sabonim.timespan.platform.notifications.NotificationAccess
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class PomodoroUiState(
    val loading: Boolean = true,
    val pomodoro: PomodoroState = PomodoroState.Idle,
    val settings: PomodoroSettings = PomodoroSettings(),
    /** Уведомления выключены — о конце фазы при закрытом приложении не узнать. */
    val notificationsOff: Boolean = false,
    /** Шум молчит до просьбы — сказать почему и предложить включить снова. */
    val noiseSilence: NoiseSilence? = null,
)

class PomodoroViewModel(
    private val service: PomodoroService,
    settings: SettingsRepository,
    private val overlay: PomodoroOverlay,
    access: NotificationAccess,
    private val messages: UserMessages,
    private val noise: NoiseController,
) : ViewModel() {

    val state: StateFlow<PomodoroUiState> =
        combine(service.observeState(), settings.settings, access.enabled, noise.yielded) { p, s, notificationsOn, yielded ->
            PomodoroUiState(loading = false, pomodoro = p, settings = s.pomodoro, notificationsOff = !notificationsOn, noiseSilence = yielded)
        }
        .catchReporting(messages, Res.string.error_load_failed, PomodoroUiState(loading = false))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PomodoroUiState())

    fun resumeNoise() = noise.resume()

    fun start() = launchReporting(messages, Res.string.error_pomodoro_failed) { service.start() }

    fun pause() = launchReporting(messages, Res.string.error_pomodoro_failed) { service.pause() }

    fun resume() = launchReporting(messages, Res.string.error_pomodoro_failed) { service.resume() }

    fun skipBreak() = launchReporting(messages, Res.string.error_pomodoro_failed) { service.skipBreak() }

    fun stop() = launchReporting(messages, Res.string.error_pomodoro_failed) {
        service.stop()?.let(overlay::showSummary)
    }

    /** Экран досчитал до нуля: закрыть фазу сразу, не дожидаясь синхронизации. */
    fun onReachedZero() = launchReporting(messages, Res.string.error_pomodoro_failed) { service.current() }

    fun onScreenShown() = overlay.screenShown()

    fun onScreenHidden() = overlay.screenHidden()
}
