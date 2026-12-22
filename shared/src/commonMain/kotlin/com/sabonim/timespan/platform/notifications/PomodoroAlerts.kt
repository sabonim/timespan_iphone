package com.sabonim.timespan.platform.notifications

import com.sabonim.timespan.core.time.AppClock
import com.sabonim.timespan.core.ui.AppForeground
import com.sabonim.timespan.core.ui.PomodoroOverlay
import com.sabonim.timespan.core.ui.PomodoroTexts
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.data.settings.NotificationStateRepository
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.domain.pomodoro.PomodoroSignals
import com.sabonim.timespan.domain.pomodoro.PomodoroTransition
import com.sabonim.timespan.platform.audio.PhoneAudio
import com.sabonim.timespan.platform.audio.PomodoroMelody
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_notifications_failed
import kotlinx.coroutines.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Сигнал о конце фазы, пока приложение на экране: мелодия, вибрация, сообщение внизу. Закрытое
 * приложение не звучит — за него сигналит уведомление, поставленное заранее (SystemSync). У каждого
 * сигнала свой перехват сбоя: не сыграла мелодия — вибрация всё равно будет.
 */
class PomodoroAlerts(
    private val settings: SettingsRepository,
    private val state: NotificationStateRepository,
    private val foreground: AppForeground,
    private val overlay: PomodoroOverlay,
    private val audio: PhoneAudio,
    private val messages: UserMessages,
    private val clock: AppClock,
) : PomodoroSignals {

    override suspend fun phaseEnded(transition: PomodoroTransition) {
        if (!foreground.visible.value) return
        // Фаза кончилась давно, приложение только открыли — уведомление о ней уже было
        val endedAt = transition.finished.endsAt ?: return
        if (clock.instant() - endedAt > LATE) return
        signal {
            val pomodoro = settings.current().pomodoro
            val next = transition.state
            if (pomodoro[PomodoroSwitch.SOUND]) signal { PomodoroMelody.of(next, pomodoro)?.let { audio.playMelody(it) } }
            if (pomodoro[PomodoroSwitch.VIBRATION]) signal { audio.vibrate() }
            // На экране помодоро смена фазы и так видна
            if (pomodoro[PomodoroSwitch.NOTIFICATIONS] && next is PomodoroState.Active && overlay.screenOpen.value == 0) {
                messages.inform(PomodoroTexts.startedTitle(next.segment.phase))
            }
        }
    }

    /** Сказать в приложении при возвращении: уведомления могли быть выключены (SystemSync). */
    override suspend fun strictCancelled() {
        state.setStrictCancelledPending(true)
    }

    private suspend fun signal(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            messages.reportError(Res.string.error_notifications_failed, e)
        }
    }

    private companion object {
        val LATE: Duration = 2.seconds
    }
}
