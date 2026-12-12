package com.sabonim.timespan.domain.tracking

import com.sabonim.timespan.domain.model.SessionEntry
import kotlin.time.Instant

/** Правка ленты дня (решение пользователя: меню по долгому нажатию на строку). */
sealed interface TimelineEdit {
    val sessionId: Long

    data class ChangeActivity(override val sessionId: Long, val activityId: Long) : TimelineEdit

    /** Новое начало: раньше — дело «наезжает» на предыдущие, позже — предыдущее удлиняется. */
    data class MoveStart(override val sessionId: Long, val start: Instant) : TimelineEdit

    /** Новый конец: позже — дело «наезжает» на следующие, раньше — следующее удлиняется. */
    data class MoveEnd(override val sessionId: Long, val end: Instant) : TimelineEdit

    /** Пропущенное дело [from, to] внутри сессии — она делится на две части. */
    data class InsertInside(override val sessionId: Long, val activityId: Long, val from: Instant, val to: Instant) : TimelineEdit
}

/** Чем кончилась правка (TrackingService.apply). */
sealed interface EditOutcome {
    data object Applied : EditOutcome

    /** Ничего не меняется (то же время, то же дело, повторное нажатие). */
    data object Unchanged : EditOutcome

    /**
     * Правка накроет дела целиком — ничего не записано: человек должен их
     * увидеть и подтвердить (решение пользователя).
     */
    data class NeedsConfirm(val removed: List<SessionEntry>) : EditOutcome
}

/** Правку нельзя сделать — человеку показывается причина, а не «ошибка». */
class TimelineEditException(val reason: Reason) : Exception("timeline edit rejected: $reason") {
    enum class Reason {
        /** Время ещё не наступило. */
        IN_FUTURE,

        /** Конец не позже начала. */
        EMPTY,

        /** Начало первого дела истории позже не сдвинуть: перед ним нет дела, которое заняло бы время. */
        NO_PREVIOUS,

        /** Вставка выходит за границы дела. */
        OUTSIDE_SESSION,

        /** У идущего дела нет конца. */
        RUNNING,

        /** Сессии или выбранного дела уже нет (изменили с другого экрана). */
        GONE,
    }
}
