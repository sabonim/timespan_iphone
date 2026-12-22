package com.sabonim.timespan.platform.system

import com.sabonim.timespan.platform.sync.BackgroundTime
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskIdentifier
import platform.UIKit.UIBackgroundTaskInvalid
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * beginBackgroundTask: «просит дать приложению доработать в фоне; каждую просьбу надо закончить
 * endBackgroundTask, иначе система закроет приложение; можно звать не с главного потока»
 * (developer.apple.com/documentation/uikit/uiapplication/beginbackgroundtask(expirationhandler:), прочитано 22.12.2026).
 */
object IosBackgroundTime : BackgroundTime {
    override suspend fun hold(): () -> Unit {
        var id: UIBackgroundTaskIdentifier = UIBackgroundTaskInvalid
        // Закончить один раз и с одного потока: и когда дело сделано, и когда время вышло
        val end = {
            if (id != UIBackgroundTaskInvalid) {
                UIApplication.sharedApplication.endBackgroundTask(id)
                id = UIBackgroundTaskInvalid
            }
        }
        id = UIApplication.sharedApplication.beginBackgroundTaskWithExpirationHandler { end() }
        return { dispatch_async(dispatch_get_main_queue()) { end() } }
    }
}
