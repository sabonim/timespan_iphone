package com.sabonim.timespan.platform.notifications

import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.data.repo.ActivityRepository
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.domain.pomodoro.PomodoroService
import com.sabonim.timespan.domain.tracking.SwitchResult
import com.sabonim.timespan.domain.tracking.TrackingService
import com.sabonim.timespan.platform.sync.SystemSync
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_notifications_failed
import com.sabonim.timespan.resources.error_pomodoro_failed
import com.sabonim.timespan.resources.error_switch_failed
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.StringResource

/**
 * Что делать с кнопкой уведомления или живого таймера — как NotificationActionHandler Android-версии.
 * Кнопки работают, не открывая приложение: iOS будит его в фоне на время обработки.
 */
class NotificationActionHandler(
    private val tracking: TrackingService,
    private val activities: ActivityRepository,
    private val pomodoro: PomodoroService,
    private val notifications: NotificationSystem,
    private val sync: SystemSync,
    private val messages: UserMessages,
) {
    /** Сбой не роняет приложение: сообщение покажется при следующем открытии. */
    suspend fun handle(action: String) {
        try {
            val target = NotificationIds.switchTarget(action)
            when {
                target != null -> afterSwitch(tracking.switchTo(target), toSleep = activities.get(target)?.isSleep == true)
                action == NotificationIds.ACTION_FREEDOM -> afterSwitch(tracking.goFree(), toSleep = false)
                action == NotificationIds.ACTION_REMINDER_YES -> sync.confirmReminder()
                NotificationIds.isPomodoroAction(action) -> pomodoroAction(action)
                // Нажали само уведомление или «Сменить» — приложение открывается, синхронизацию даст экран
                else -> sync.syncNowReporting()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            messages.reportError(errorMessage(action), e)
        }
    }

    private fun errorMessage(action: String): StringResource = when {
        NotificationIds.switchTarget(action) != null || action == NotificationIds.ACTION_FREEDOM -> Res.string.error_switch_failed
        NotificationIds.isPomodoroAction(action) -> Res.string.error_pomodoro_failed
        else -> Res.string.error_notifications_failed
    }

    private suspend fun pomodoroAction(action: String) {
        val interrupted = NotificationIds.interruptTarget(action)
        when {
            // Помодоро уже закончили в приложении, а уведомление осталось — новую серию не начинаем
            action == NotificationIds.ACTION_POMODORO_NEXT -> if (pomodoro.current() != PomodoroState.Idle) pomodoro.start()
            // Из уведомления — без окна итогов: его увидели бы когда-нибудь потом, не к месту
            action == NotificationIds.ACTION_POMODORO_STOP -> pomodoro.stop()
            interrupted != null -> pomodoro.interrupt(interrupted)
        }
        notifications.removeDelivered { NotificationIds.isPhaseEnd(it) || NotificationIds.isQuestion(it) }
        sync.syncNowReporting()
    }

    /** Кнопка живого таймера: [activityId] — дело или [LiveButton.FREEDOM]. */
    suspend fun handleLive(activityId: Long) =
        handle(if (activityId == LiveButton.FREEDOM) NotificationIds.ACTION_FREEDOM else NotificationIds.switchTo(activityId))

    /**
     * Синхронизация явная: iOS может выгрузить приложение сразу после кнопки, наблюдатель не успел бы.
     * Переключение уже записано — сбои синхронизации и вопроса со своими сообщениями. Посреди фокуса —
     * вопрос уведомлением: кнопка спросить не может, а молча продолжать — неверно.
     */
    private suspend fun afterSwitch(result: SwitchResult, toSleep: Boolean) {
        sync.syncNowReporting()
        if (result == SwitchResult.ALREADY_CURRENT) return
        try {
            pomodoro.questionAfterSwitch(toSleep)?.let { notifications.showNow(NotificationTexts.load().question(it)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            messages.reportError(Res.string.error_pomodoro_failed, e)
        }
    }
}
