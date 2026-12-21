package com.sabonim.timespan.feature.notifications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.sabonim.timespan.core.ui.LocalAppContainer
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_notifications_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Единственный способ «включить уведомления» — плашка, онбординг, настройки зовут его одинаково:
 * системный запрос, пока его можно показать, потом — «Настройки» iPhone ([com.sabonim.timespan.
 * platform.notifications.NotificationAccess.enable]).
 */
@Composable
fun rememberNotificationEnabler(): () -> Unit {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    return {
        scope.launch {
            try {
                container.notificationAccess.enable(container.foreground::leavingForOwnScreen, container.foreground::stayedInApp)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                container.messages.reportError(Res.string.error_notifications_failed, e)
            }
        }
    }
}
