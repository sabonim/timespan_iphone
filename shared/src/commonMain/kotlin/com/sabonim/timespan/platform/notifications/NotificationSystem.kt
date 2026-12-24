package com.sabonim.timespan.platform.notifications

import kotlin.time.Instant

/** Что человек ответил на просьбу об уведомлениях (UNAuthorizationStatus без «временных» видов). */
enum class NotificationAuth { NOT_DETERMINED, DENIED, AUTHORIZED }

/** Кнопка уведомления. [action] — что сделать ([NotificationIds]); [opensApp] — открыть приложение. */
data class NotificationButton(val action: String, val title: String, val opensApp: Boolean = false)

/** Чем звучит уведомление. На iPhone телефон вибрирует только вместе со звуком: «только вибрация» — звук-тишина. */
sealed interface NotificationSound {
    data object Default : NotificationSound
    data object Silent : NotificationSound

    /** Файл приложения (iosApp/App/Sounds). */
    data class File(val name: String) : NotificationSound

    companion object {
        val VIBRATION_ONLY = File("silence.caf")
    }
}

/**
 * Уведомление, поставленное заранее: на iPhone приложение не просыпается «по будильнику», поэтому
 * всё, что должно прийти, пока его нет на экране, отдаётся системе с готовым текстом и временем.
 * [at] — когда прийти; null — сейчас. [id] говорит, что это и о какой сессии ([NotificationIds]).
 */
data class ScheduledNotification(
    val id: String,
    val at: Instant?,
    val title: String,
    val body: String,
    val buttons: List<NotificationButton> = emptyList(),
    val sound: NotificationSound = NotificationSound.Default,
)

/**
 * Уведомления системы (на iPhone — UNUserNotificationCenter, iosMain). Сам не решает, что показывать:
 * это делает [com.sabonim.timespan.platform.sync.SystemSync].
 */
interface NotificationSystem {
    suspend fun authorization(): NotificationAuth

    /** Системный запрос разрешения. Повторно iOS его не показывает — тогда только «Настройки». */
    suspend fun requestAuthorization()

    /** Открыть настройки уведомлений приложения в «Настройках» iPhone; false — не открылись. */
    suspend fun openSettings(): Boolean

    /** Заменить все поставленные заранее уведомления приложения на [list]. */
    suspend fun replacePending(list: List<ScheduledNotification>)

    /** Показать сейчас, не трогая поставленные заранее; с тем же id — вместо прежнего. */
    suspend fun showNow(item: ScheduledNotification)

    /** Имена уже пришедших уведомлений, которые ещё в списке. */
    suspend fun delivered(): List<String>

    /** Убрать из списка уведомлений уже пришедшие, для [id] которых [remove] — true. */
    suspend fun removeDelivered(remove: (String) -> Boolean)
}

/** Без уведомлений: тесты и Windows. */
object NoNotifications : NotificationSystem {
    override suspend fun authorization() = NotificationAuth.AUTHORIZED
    override suspend fun requestAuthorization() = Unit
    override suspend fun openSettings() = false
    override suspend fun replacePending(list: List<ScheduledNotification>) = Unit
    override suspend fun showNow(item: ScheduledNotification) = Unit
    override suspend fun delivered() = emptyList<String>()
    override suspend fun removeDelivered(remove: (String) -> Boolean) = Unit
}

/** Имена уведомлений и кнопок: в имени — вид и сессия, по ним убирается устаревшее. */
object NotificationIds {
    private const val REMINDER = "reminder."
    private const val SUMMARY = "summary."
    private const val POMODORO = "pomodoro."
    private const val STRICT = "strict."
    private const val QUESTION = "question."
    const val MORNING = "morning"
    const val STRICT_WARNING = "${STRICT}warning"
    const val STRICT_CANCELLED = "${STRICT}cancelled"

    const val ACTION_SWITCH = "switch."
    const val ACTION_FREEDOM = "freedom"
    const val ACTION_REMINDER_YES = "yes"
    const val ACTION_OPEN = "open"
    const val ACTION_POMODORO_NEXT = "pomodoro.next"
    const val ACTION_POMODORO_STOP = "pomodoro.stop"
    const val ACTION_POMODORO_KEEP = "pomodoro.keep"
    private const val ACTION_POMODORO_INTERRUPT = "pomodoro.interrupt."

    fun reminder(sessionId: Long, index: Int) = "$REMINDER$sessionId.$index"
    fun summary(sleepId: Long) = "$SUMMARY$sleepId"

    fun isReminder(id: String) = id.startsWith(REMINDER)

    /** Сессия напоминания; null — не напоминание. */
    fun reminderSession(id: String): Long? =
        id.takeIf(::isReminder)?.removePrefix(REMINDER)?.substringBefore('.')?.toLongOrNull()

    fun isSummary(id: String) = id.startsWith(SUMMARY)

    /** Конец фазы: номер [index] в цепочке от отрезка [segmentId]. */
    fun phaseEnd(segmentId: Long, index: Int) = "$POMODORO$segmentId.$index"

    fun isPhaseEnd(id: String) = id.startsWith(POMODORO)

    /** Порядок уведомлений о фазах по времени: номера отрезков растут, в цепочке растёт номер события. */
    val PHASE_ORDER: Comparator<String> = compareBy(
        { it.removePrefix(POMODORO).substringBefore('.').toLongOrNull() ?: 0 },
        { it.substringAfterLast('.').toIntOrNull() ?: 0 },
    )

    fun isStrict(id: String) = id.startsWith(STRICT)

    /** «Прервать помодоро?» об отрезке [segmentId]. */
    fun question(segmentId: Long) = "$QUESTION$segmentId"

    fun isQuestion(id: String) = id.startsWith(QUESTION)

    fun isPomodoroAction(action: String) = action.startsWith(POMODORO)

    fun interrupt(segmentId: Long) = "$ACTION_POMODORO_INTERRUPT$segmentId"

    /** Отрезок из кнопки «Прервать»; null — другая кнопка. */
    fun interruptTarget(action: String): Long? =
        action.takeIf { it.startsWith(ACTION_POMODORO_INTERRUPT) }?.removePrefix(ACTION_POMODORO_INTERRUPT)?.toLongOrNull()

    fun switchTo(activityId: Long) = "$ACTION_SWITCH$activityId"

    /** id активности из кнопки «переключиться»; null — другая кнопка. */
    fun switchTarget(action: String): Long? =
        action.takeIf { it.startsWith(ACTION_SWITCH) }?.removePrefix(ACTION_SWITCH)?.toLongOrNull()
}
