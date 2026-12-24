package com.sabonim.timespan.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import com.sabonim.timespan.domain.model.DoNotDisturb
import com.sabonim.timespan.domain.model.ReminderState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.sabonim.timespan.core.time.instantOfEpochMilli
import kotlin.time.Instant

/** Просьба включить уведомления: что человеку уже показывали. */
data class NotificationPromptState(
    /** Системный запрос разрешения уже показывали: повторный отказ Android не покажет — ведём в настройки. */
    val permissionAsked: Boolean = false,
    /** Плашку «уведомления выключены» на главном экране закрыли. */
    val bannerDismissed: Boolean = false,
)

/**
 * Состояние уведомлений, которое нельзя вывести из БД: отсчёт напоминаний,
 * «не беспокоить», просьба о разрешении. Не настройки — в бэкап не входит.
 * Файл тот же, что у настроек (DataStore на файл — один).
 */
class NotificationStateRepository(
    private val store: DataStore<Preferences>,
) {
    /** Сбой чтения не подменяется пустым состоянием — правило то же, что у SettingsRepository.settings. */
    private val data: Flow<Preferences> = store.data

    val reminderState: Flow<ReminderState> = data.map { p ->
        ReminderState(
            anchor = p[REMINDER_ANCHOR_MS]?.let(::instantOfEpochMilli),
            doNotDisturb = when {
                p[DND_SESSION_ID] != null -> DoNotDisturb.UntilSwitch(checkNotNull(p[DND_SESSION_ID]))
                p[DND_UNTIL_MS] != null -> DoNotDisturb.Until(instantOfEpochMilli(checkNotNull(p[DND_UNTIL_MS])))
                else -> null
            },
        )
    }

    val promptState: Flow<NotificationPromptState> = data.map { p ->
        NotificationPromptState(
            permissionAsked = p[PERMISSION_ASKED] ?: false,
            bannerDismissed = p[BANNER_DISMISSED] ?: false,
        )
    }

    suspend fun currentReminderState(): ReminderState = reminderState.first()

    /** Строгий режим: с какого момента приложения нет на экране (StrictRules) — переживает выгрузку процесса. */
    suspend fun strictAwaySince(): Instant? = data.first()[STRICT_LEFT_AT_MS]?.let(::instantOfEpochMilli)

    suspend fun setStrictAwaySince(leftAt: Instant?) = store.edit { p ->
        if (leftAt == null) p.remove(STRICT_LEFT_AT_MS) else p[STRICT_LEFT_AT_MS] = leftAt.toEpochMilliseconds()
    }

    /** Фокус отменён строгим режимом — сказать в приложении при возвращении (уведомления могли быть выключены). */
    suspend fun strictCancelledPending(): Boolean = data.first()[STRICT_CANCELLED] ?: false

    suspend fun setStrictCancelledPending(pending: Boolean) = store.edit { it[STRICT_CANCELLED] = pending }

    /** Сон (id сессии), за который вечерняя сводка уже была; null — ещё ни разу. */
    suspend fun eveningSummarySleep(): Long? = data.first()[EVENING_SUMMARY_SLEEP]

    suspend fun setEveningSummarySleep(sessionId: Long) = store.edit { it[EVENING_SUMMARY_SLEEP] = sessionId }

    /** Фокус, за конец серии которого уже похвалили (id отрезка); null — ещё ни разу. */
    val praisedFocus: Flow<Long?> = data.map { it[PRAISED_FOCUS] }

    suspend fun setPraisedFocus(focusId: Long) = store.edit { it[PRAISED_FOCUS] = focusId }

    /**
     * После восстановления из бэкапа: отметки ссылаются на id сессий и отрезков
     * прежней БД (тишина до смены дела, похвала за серию, вечерняя сводка, строгий
     * режим) или на время, которого в новой истории нет.
     * [praisedUpTo] — последний фокус из файла: давние серии считаются похваленными.
     */
    suspend fun resetAfterRestore(praisedUpTo: Long?) = store.edit { p ->
        listOf(REMINDER_ANCHOR_MS, DND_UNTIL_MS, DND_SESSION_ID, STRICT_LEFT_AT_MS, PRAISED_FOCUS, EVENING_SUMMARY_SLEEP)
            .forEach { p.remove(it) }
        p.remove(STRICT_CANCELLED)
        if (praisedUpTo != null) p[PRAISED_FOCUS] = praisedUpTo
    }

    /** Восстановление из файла началось и ещё не закончено — переживает выгрузку процесса. */
    suspend fun setRestoreUnfinished(unfinished: Boolean) = store.edit { p ->
        if (unfinished) p[RESTORE_UNFINISHED] = true else p.remove(RESTORE_UNFINISHED)
    }

    /** Прошлое восстановление оборвалось вместе с приложением; true — один раз. */
    suspend fun takeRestoreUnfinished(): Boolean {
        val unfinished = data.first()[RESTORE_UNFINISHED] ?: false
        if (unfinished) setRestoreUnfinished(false)
        return unfinished
    }

    suspend fun setReminderAnchor(at: Instant) = store.edit { it[REMINDER_ANCHOR_MS] = at.toEpochMilliseconds() }

    suspend fun setDoNotDisturb(dnd: DoNotDisturb?) = store.edit {
        it.remove(DND_UNTIL_MS)
        it.remove(DND_SESSION_ID)
        when (dnd) {
            is DoNotDisturb.Until -> it[DND_UNTIL_MS] = dnd.end.toEpochMilliseconds()
            is DoNotDisturb.UntilSwitch -> it[DND_SESSION_ID] = dnd.sessionId
            null -> Unit
        }
    }

    suspend fun setPermissionAsked() = store.edit { it[PERMISSION_ASKED] = true }

    suspend fun setBannerDismissed() = store.edit { it[BANNER_DISMISSED] = true }

    private companion object {
        val REMINDER_ANCHOR_MS = longPreferencesKey("reminder_anchor_ms")
        val DND_UNTIL_MS = longPreferencesKey("dnd_until_ms")
        val DND_SESSION_ID = longPreferencesKey("dnd_session_id")
        val PERMISSION_ASKED = booleanPreferencesKey("notification_permission_asked")
        val BANNER_DISMISSED = booleanPreferencesKey("notification_banner_dismissed")
        private val STRICT_LEFT_AT_MS = longPreferencesKey("strict_left_at_ms")
        private val STRICT_CANCELLED = booleanPreferencesKey("strict_cancelled_pending")
        private val RESTORE_UNFINISHED = booleanPreferencesKey("restore_unfinished")
        private val PRAISED_FOCUS = longPreferencesKey("praised_series_focus")
        private val EVENING_SUMMARY_SLEEP = longPreferencesKey("evening_summary_sleep")
    }
}
