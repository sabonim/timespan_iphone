package com.sabonim.timespan

import com.sabonim.timespan.data.createAppContainer
import com.sabonim.timespan.platform.notifications.IosNotifications
import com.sabonim.timespan.platform.notifications.LiveActivityPort
import com.sabonim.timespan.platform.notifications.NoLiveActivity
import com.sabonim.timespan.platform.notifications.NotificationIds
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionNone
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

/*
 * Вход из Swift (iosApp/App/iOSApp.swift). Приложение запускается не только с экраном: iOS будит
 * его в фоне для кнопки уведомления или живого таймера — поэтому части приложения создаются здесь,
 * а не в экране Compose.
 */

private var liveActivity: LiveActivityPort = NoLiveActivity

/** Части приложения — одни на весь процесс (экран Compose может создаваться заново). */
internal val container: AppContainer by lazy { createAppContainer(IosNotifications(), liveActivity) }

private val delegate = NotificationDelegate()

/**
 * Из application(_:didFinishLaunchingWithOptions:): делегат уведомлений «ставится до конца запуска»
 * (developer.apple.com/documentation/usernotifications/unusernotificationcenterdelegate, прочитано
 * 12.12.2026) — иначе нажатие, которым приложение разбудили, пропадёт.
 */
fun startApp(live: LiveActivityPort) {
    liveActivity = live
    UNUserNotificationCenter.currentNotificationCenter().delegate = delegate
    container.start()
}

/**
 * Кнопка живого таймера (LiveActivityIntent: «система запускает процесс приложения, не открывая его,
 * и выполняет действие» — developer.apple.com/documentation/appintents/liveactivityintent, прочитано
 * 21.12.2026). Swift зовёт её с главного потока и ждёт ответа, прежде чем ответить системе. Сбой не
 * выходит наружу: исключение Kotlin в Swift уронило бы приложение (kotlinlang.org/docs/native-objc-interop.html).
 */
suspend fun handleLiveButton(activityId: Long) {
    container.start()
    container.notificationActions.handleLive(activityId)
}

/**
 * Делегат уведомлений. Пока приложение на экране, напоминание и «Новый день!» не показываются
 * («UNNotificationPresentationOptionNone — уведомление молчит совсем», …/usernotificationcenter(_:willpresent:withcompletionhandler:),
 * прочитано 21.12.2026): на Android их тоже нет при открытом приложении; итоги дня — в список, без баннера.
 * Нажатие обрабатывается, и только потом зовётся completionHandler («всегда вызывайте его по окончании») —
 * обязательно с главного потока: когда нажатие открывает приложение, iOS внутри него трогает экран и с
 * другого потока роняет приложение («Call must be made on main thread» —
 * developer.apple.com/forums/thread/709563, прочитано в выдаче поиска 22.12.2026; в справке Apple про поток не сказано).
 */
private class NotificationDelegate : NSObject(), UNUserNotificationCenterDelegateProtocol {
    @ObjCSignatureOverride
    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        willPresentNotification: UNNotification,
        withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
    ) {
        val id = willPresentNotification.request.identifier
        withCompletionHandler(if (NotificationIds.isSummary(id)) UNNotificationPresentationOptionList else UNNotificationPresentationOptionNone)
    }

    @ObjCSignatureOverride
    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        didReceiveNotificationResponse: UNNotificationResponse,
        withCompletionHandler: () -> Unit,
    ) {
        val action = didReceiveNotificationResponse.actionIdentifier
        container.start()
        container.scope.launch(Dispatchers.Main) {
            try {
                withContext(Dispatchers.Default) { container.notificationActions.handle(action) }
            } finally {
                withCompletionHandler()
            }
        }
    }
}
