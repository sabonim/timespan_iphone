package com.sabonim.timespan.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.sabonim.timespan.core.Log
import okio.Path

/**
 * Файл настроек — как DataModule.preferences Android-версии. Один DataStore на файл:
 * создавать один раз на всё приложение.
 * DataStore в KMP — developer.android.com/kotlin/multiplatform/datastore.
 */
fun createSettingsDataStore(produceFile: () -> Path): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath(
        // Испорченный файл настроек иначе ронял бы приложение при каждом запуске.
        // Теряются только тема и стиль таймера — история в Room не затрагивается.
        corruptionHandler = ReplaceFileCorruptionHandler { e ->
            Log.e("Timespan", "settings file corrupted, reset to defaults", e)
            emptyPreferences()
        },
        produceFile = produceFile,
    )
