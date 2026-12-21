package com.sabonim.timespan.platform.notifications

import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.domain.tracking.TrackingService
import com.sabonim.timespan.platform.sync.SystemSync
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_notifications_failed
import com.sabonim.timespan.resources.error_switch_failed
import kotlinx.coroutines.CancellationException

/**
 * Что делать с кнопкой уведомления или живого таймера — как NotificationActionHandler Android-версии.
 * Кнопки работают, не открывая приложение: iOS будит его в фоне на время обработки.
 * Помодоро-кнопки добавит блок 6.
 */
class NotificationActionHandler(
    private val tracking: TrackingService,
    private val sync: SystemSync,
    private val messages: UserMessages,
) {
    /** Сбой не роняет приложение: сообщение покажется при следующем открытии. */
    suspend fun handle(action: String) {
        try {
            val target = NotificationIds.switchTarget(action)
            when {
                target != null -> afterSwitch { tracking.switchTo(target) }
                action == NotificationIds.ACTION_FREEDOM -> afterSwitch { tracking.goFree() }
                action == NotificationIds.ACTION_REMINDER_YES -> sync.confirmReminder()
                // Нажали само уведомление или «Сменить» — приложение открывается, синхронизацию даст экран
                else -> sync.syncNowReporting()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            messages.reportError(if (NotificationIds.switchTarget(action) != null || action == NotificationIds.ACTION_FREEDOM) Res.string.error_switch_failed else Res.string.error_notifications_failed, e)
        }
    }

    /** Кнопка живого таймера: [activityId] — дело или [LiveButton.FREEDOM]. */
    suspend fun handleLive(activityId: Long) =
        handle(if (activityId == LiveButton.FREEDOM) NotificationIds.ACTION_FREEDOM else NotificationIds.switchTo(activityId))

    /**
     * Синхронизация явная: iOS может выгрузить приложение сразу после кнопки, наблюдатель не успел бы.
     * Переключение уже записано — сбой синхронизации со своим сообщением.
     */
    private suspend fun afterSwitch(switch: suspend () -> Unit) {
        switch()
        sync.syncNowReporting()
    }
}
