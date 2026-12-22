package com.sabonim.timespan.platform.notifications

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationAction
import platform.UserNotifications.UNNotificationActionOptionForeground
import platform.UserNotifications.UNNotificationActionOptionNone
import platform.UserNotifications.UNNotificationCategory
import platform.UserNotifications.UNNotificationCategoryOptionNone
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.coroutines.resume
import kotlin.time.Clock

/**
 * Уведомления iPhone — UNUserNotificationCenter (developer.apple.com/documentation/usernotifications,
 * прочитано 21.12.2026):
 * - кнопки — категории: «кнопка без .foreground не открывает приложение, система будит его в фоне»
 *   (declaring-your-actionable-notification-types); набор кнопок у категории свой, поэтому
 *   категория собирается из кнопок уведомления и регистрируется перед постановкой;
 * - «запрос активен, пока не наступит срок или его не отменят» (scheduling-a-notification-locally-from-your-app) —
 *   поэтому весь список заменяется: снятое из плана снимается и в системе;
 * - «Настройки» уведомлений приложения — openNotificationSettingsURLString (iOS 16+).
 *
 * Обработчики UNUserNotificationCenter зовут ответ на своём потоке — продолжаем корутину оттуда.
 */
class IosNotifications : NotificationSystem {
    private val center: UNUserNotificationCenter get() = UNUserNotificationCenter.currentNotificationCenter()

    override suspend fun authorization(): NotificationAuth = suspendCancellableCoroutine { cont ->
        center.getNotificationSettingsWithCompletionHandler { settings ->
            val auth = when (settings?.authorizationStatus) {
                UNAuthorizationStatusAuthorized, UNAuthorizationStatusProvisional, UNAuthorizationStatusEphemeral -> NotificationAuth.AUTHORIZED
                UNAuthorizationStatusNotDetermined -> NotificationAuth.NOT_DETERMINED
                else -> NotificationAuth.DENIED
            }
            cont.resume(auth)
        }
    }

    override suspend fun requestAuthorization() = suspendCancellableCoroutine { cont ->
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { _, _ ->
            cont.resume(Unit)
        }
    }

    override suspend fun openSettings(): Boolean = suspendCancellableCoroutine { cont ->
        val url = NSURL.URLWithString(UIApplicationOpenNotificationSettingsURLString)
        if (url == null) {
            cont.resume(false)
        } else {
            UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = { ok -> cont.resume(ok) })
        }
    }

    override suspend fun replacePending(list: List<ScheduledNotification>) {
        registerCategories(list)
        center.removeAllPendingNotificationRequests()
        val now = Clock.System.now()
        for (item in list) {
            add(request(item, now))
        }
    }

    /** «Use a nil trigger to deliver immediately» — UNNotificationRequest.h, прочитано 22.12.2026. */
    override suspend fun showNow(item: ScheduledNotification) {
        registerCategories(listOf(item))
        add(UNNotificationRequest.requestWithIdentifier(item.id, content(item), trigger = null))
    }

    private suspend fun add(request: UNNotificationRequest) = suspendCancellableCoroutine { cont ->
        // Сбой одного уведомления (например, их стало слишком много) не мешает остальным
        center.addNotificationRequest(request) { _ -> cont.resume(Unit) }
    }

    override suspend fun removeDelivered(remove: (String) -> Boolean) {
        val delivered = suspendCancellableCoroutine { cont ->
            center.getDeliveredNotificationsWithCompletionHandler { list ->
                cont.resume(list.orEmpty().mapNotNull { (it as? UNNotification)?.request?.identifier })
            }
        }
        val ids = delivered.filter(remove)
        if (ids.isNotEmpty()) center.removeDeliveredNotificationsWithIdentifiers(ids)
    }

    /** Категории — по одной на набор кнопок; прежние тоже остаются: у пришедших уведомлений кнопки не пропадут. */
    private fun registerCategories(list: List<ScheduledNotification>) {
        for (item in list) {
            if (item.buttons.isNotEmpty()) categories[categoryId(item.buttons)] = category(item.buttons)
        }
        center.setNotificationCategories(categories.values.toSet())
    }

    private val categories = mutableMapOf<String, UNNotificationCategory>()

    private fun category(buttons: List<NotificationButton>): UNNotificationCategory = UNNotificationCategory.categoryWithIdentifier(
        identifier = categoryId(buttons),
        actions = buttons.map { button ->
            UNNotificationAction.actionWithIdentifier(
                identifier = button.action,
                title = button.title,
                options = if (button.opensApp) UNNotificationActionOptionForeground else UNNotificationActionOptionNone,
            )
        },
        intentIdentifiers = emptyList<String>(),
        options = UNNotificationCategoryOptionNone,
    )

    private fun categoryId(buttons: List<NotificationButton>): String =
        buttons.joinToString("|") { "${it.action}=${it.title}=${it.opensApp}" }

    private fun content(item: ScheduledNotification): UNMutableNotificationContent = UNMutableNotificationContent().apply {
        setTitle(item.title)
        setBody(item.body)
        setSound(
            when (val sound = item.sound) {
                NotificationSound.Default -> UNNotificationSound.defaultSound
                NotificationSound.Silent -> null
                // Файл — в самом приложении (…/unnotificationsound, прочитано 22.12.2026)
                is NotificationSound.File -> UNNotificationSound.soundNamed(sound.name)
            },
        )
        if (item.buttons.isNotEmpty()) setCategoryIdentifier(categoryId(item.buttons))
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun request(item: ScheduledNotification, now: kotlin.time.Instant): UNNotificationRequest {
        // Срок прошёл или «сейчас» — через секунду: интервал триггера должен быть больше нуля
        val seconds = item.at?.let { (it - now).inWholeMilliseconds / MILLIS_PER_SECOND } ?: 0.0
        val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(seconds.coerceAtLeast(MIN_DELAY_S), repeats = false)
        return UNNotificationRequest.requestWithIdentifier(item.id, content(item), trigger)
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1000.0
        const val MIN_DELAY_S = 1.0
    }
}
