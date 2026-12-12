package com.sabonim.timespan.core.ui

import com.sabonim.timespan.core.Log
import androidx.lifecycle.SavedStateHandle
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Единый формат черновиков в SavedStateHandle (docs/code-rules.md, «Набранное переживает убийство процесса»). */
val DraftJson = Json { ignoreUnknownKeys = true }

/**
 * Прочитать черновик. После обновления приложения формат мог измениться —
 * тогда черновик теряется (с записью в лог), а экран открывается с данными из БД,
 * вместо падения при каждом восстановлении.
 */
inline fun <reified T> SavedStateHandle.restoreDraft(key: String): T? {
    val raw = get<String>(key) ?: return null
    return try {
        DraftJson.decodeFromString<T>(raw)
    } catch (e: SerializationException) {
        Log.w("Timespan", "saved draft '$key' has an old format, dropped", e)
        remove<String>(key)
        null
    } catch (e: IllegalArgumentException) {
        Log.w("Timespan", "saved draft '$key' is invalid, dropped", e)
        remove<String>(key)
        null
    }
}

inline fun <reified T> SavedStateHandle.saveDraft(key: String, value: T) {
    set(key, DraftJson.encodeToString(value))
}
