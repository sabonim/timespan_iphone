package com.sabonim.timespan.platform.notifications

/**
 * Кнопка живого таймера. [activityId] — какое дело включить; [FREEDOM] — «Свобода».
 * Классы с простыми полями: их читает Swift (iosApp/App/LiveActivityController.swift).
 */
data class LiveButton(val activityId: Long, val title: String) {
    companion object {
        const val FREEDOM = -1L
    }
}

/**
 * Строка помодоро в живом таймере: «🍅 Фокус» и обратный отсчёт от [startMs] до [endMs] (мс с 1970), если
 * [counting]; иначе [still] — остаток на паузе или пусто (ждёт кнопки). Отсчёт дошёл до нуля, а
 * приложение не проснулось — строка прячется (срок годности живого таймера).
 */
data class LivePomodoro(val label: String, val counting: Boolean, val startMs: Long, val endMs: Long, val still: String)

/**
 * Живой таймер на экране блокировки и в «островке» — замена постоянного уведомления Android.
 * [timerStartMs] — с какого момента идёт таймер (мс с 1970), если [hasTimer].
 */
data class LiveContent(
    val title: String,
    val text: String,
    val hasTimer: Boolean,
    val timerStartMs: Long,
    val buttons: List<LiveButton>,
    val pomodoro: LivePomodoro? = null,
)

/**
 * Живая активность (ActivityKit есть только в Swift — реализация в iosApp/App/LiveActivityController.swift).
 * [show] с null — погасить. Запустить новую iOS даёт только из открытого приложения или кнопкой
 * самого таймера; из фона — только поменять идущую.
 */
interface LiveActivityPort {
    fun show(content: LiveContent?)
}

/** Без живого таймера: тесты и Windows. */
object NoLiveActivity : LiveActivityPort {
    override fun show(content: LiveContent?) = Unit
}
