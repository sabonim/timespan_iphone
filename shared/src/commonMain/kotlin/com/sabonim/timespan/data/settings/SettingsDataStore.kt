package com.sabonim.timespan.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.sabonim.timespan.core.Log
import okio.Path

/**
 * Файл настроек — как DataModule.preferences Android-версии. Один DataStore на файл:
 * создавать один раз на всё приложение.
 * DataStore в KMP — developer.android.com/kotlin/multiplatform/datastore.
 */
fun createSettingsDataStore(produceFile: () -> Path): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath(
        // Испорченный файл настроек иначе ронял бы приложение при каждом запуске. Пропадают все
        // настройки этого файла (тема, напоминания, «тишина», помодоро) — история в Room не затрагивается.
        // Новый файл получает отметку о сбросе: при запуске человеку скажут (SettingsRepository.takeResetNotice).
        corruptionHandler = ReplaceFileCorruptionHandler { e ->
            Log.e("Timespan", "settings file corrupted, reset to defaults", e)
            mutablePreferencesOf(SETTINGS_RESET to true)
        },
        produceFile = produceFile,
    )

/** Отметка «файл настроек был испорчен и заменён пустым»; в бэкап не входит (нет в списках ключей). */
internal val SETTINGS_RESET = booleanPreferencesKey("settings_reset")
