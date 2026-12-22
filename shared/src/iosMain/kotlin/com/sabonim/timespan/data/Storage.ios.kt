package com.sabonim.timespan.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import com.sabonim.timespan.data.db.TimespanDatabase
import com.sabonim.timespan.data.settings.createSettingsDataStore
import kotlinx.cinterop.ExperimentalForeignApi
import okio.Path.Companion.toPath
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

/*
 * Где на iPhone лежат данные: папка Documents приложения.
 * Room — developer.android.com/kotlin/multiplatform/room,
 * DataStore — developer.android.com/kotlin/multiplatform/datastore.
 */

@OptIn(ExperimentalForeignApi::class)
private fun documentsDir(): String {
    val url = NSFileManager.defaultManager.URLForDirectory(
        directory = NSDocumentDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = false,
        error = null,
    )
    return requireNotNull(url?.path) { "documents directory missing" }
}

/** БД истории. Открывать один раз на всё приложение. */
fun createDatabase(): TimespanDatabase =
    TimespanDatabase.create(Room.databaseBuilder<TimespanDatabase>(name = documentsDir() + "/" + TimespanDatabase.NAME))

/** Настройки (DataStore). Открывать один раз на всё приложение. */
fun createSettingsDataStore(): DataStore<Preferences> =
    createSettingsDataStore { (documentsDir() + "/settings.preferences_pb").toPath() }

/** Части приложения на файлах iPhone: БД, настройки и картинки дел — в «Документах» приложения. */
fun createAppContainer(
    notifications: com.sabonim.timespan.platform.notifications.NotificationSystem,
    live: com.sabonim.timespan.platform.notifications.LiveActivityPort,
): com.sabonim.timespan.AppContainer = com.sabonim.timespan.AppContainer(
    db = createDatabase(),
    dataStore = createSettingsDataStore(),
    filesDir = (documentsDir() + "/files").toPath(),
    notificationSystem = notifications,
    liveActivity = live,
    audio = com.sabonim.timespan.platform.audio.IosAudio(),
    backgroundTime = com.sabonim.timespan.platform.system.IosBackgroundTime,
)
