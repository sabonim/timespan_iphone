package com.sabonim.timespan.feature.pomodoro

import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_load_failed
import com.sabonim.timespan.resources.error_pomodoro_failed
import com.sabonim.timespan.resources.error_save_failed
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabonim.timespan.core.ui.PomodoroOverlay
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.core.ui.catchReporting
import com.sabonim.timespan.core.ui.retryReporting
import com.sabonim.timespan.core.ui.launchReporting
import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.domain.model.PomodoroSummary
import com.sabonim.timespan.domain.model.SeriesPraise
import com.sabonim.timespan.domain.pomodoro.PomodoroService
import com.sabonim.timespan.domain.pomodoro.StrictRules
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class PomodoroPromptState(
    /** Фаза кончилась и ждёт решения, а экрана помодоро нет — окно поверх. */
    val awaiting: PomodoroState.Awaiting? = null,
    val settings: PomodoroSettings = PomodoroSettings(),
    val summary: PomodoroSummary? = null,
    /** Серия закончилась сама, похвалу ещё не видели. */
    val seriesPraise: SeriesPraise? = null,
    /** Помодоро идёт и включено «держать экран включённым» — или это фокус в строгом режиме (погасший экран считался бы уходом). */
    val keepScreenOn: Boolean = false,
)

/** Окна помодоро поверх любого экрана (SPEC.md: «если приложение открыто — окно вместо уведомления»). */
class PomodoroPromptViewModel(
    private val service: PomodoroService,
    settings: SettingsRepository,
    private val overlay: PomodoroOverlay,
    private val messages: UserMessages,
) : ViewModel() {

    /**
     * Похвала читается отдельно: её сбой не должен прятать окно «пора отдохнуть».
     * После сбоя — сообщение и повтор, а не «похвалы больше нет» до перезапуска.
     */
    private val seriesPraise = service.observeSeriesPraise().retryReporting(messages, Res.string.error_load_failed)

    val state: StateFlow<PomodoroPromptState> = combine(
        service.observeState(),
        settings.settings,
        overlay.screenOpen,
        overlay.summary,
        overlay.dismissedPrompt,
    ) { pomodoro, s, screens, summary, dismissed ->
        PomodoroPromptState(
            awaiting = (pomodoro as? PomodoroState.Awaiting).takeIf { screens == 0 && it?.finished?.id != dismissed },
            settings = s.pomodoro,
            summary = summary,
            keepScreenOn = (pomodoro is PomodoroState.Active && s.pomodoro[PomodoroSwitch.KEEP_SCREEN_ON]) || StrictRules.guarded(pomodoro, s.pomodoro) != null,
        )
    }
        .combine(seriesPraise) { state, praise -> state.copy(seriesPraise = praise) }
        .catchReporting(messages, Res.string.error_load_failed, PomodoroPromptState())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PomodoroPromptState())

    fun startNext() = launchReporting(messages, Res.string.error_pomodoro_failed) { service.start() }

    fun finish() = launchReporting(messages, Res.string.error_pomodoro_failed) {
        service.stop()?.let(overlay::showSummary)
    }

    fun dismissSummary() = overlay.dismissSummary()

    fun praiseSeen(focusId: Long) = launchReporting(messages, Res.string.error_save_failed) { service.praiseSeen(focusId) }

    /** Закрыли окно мимо кнопок: решение подождёт на экране помодоро и в уведомлении. */
    fun dismissPrompt(segmentId: Long) = overlay.dismissPrompt(segmentId)
}
