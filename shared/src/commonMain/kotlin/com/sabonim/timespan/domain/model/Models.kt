package com.sabonim.timespan.domain.model

import kotlinx.serialization.Serializable
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

enum class ActivityKind {
    NORMAL,

    /**
     * Служебная «🕊 Свобода»: ровно одна, не удаляется и не архивируется. Меняются
     * только название, иконка и цвет; пустое название — из ресурсов, на языке интерфейса.
     */
    FREEDOM,
}

/** Как нарисована иконка активности (SPEC.md, «Иконки активностей»). */
@Serializable
sealed interface ActivityIcon {
    /** Файл картинки в `filesDir/icons/` (IconStore); у эмодзи и иконки пака файла нет. */
    val fileName: String? get() = null

    /**
     * Иконка из пака пользователя (`assets/icon_pack/<key>.svg`, список — IconPack).
     * Ключа нет в паке (иконку убрали, бэкап новее) — рисуется [DEFAULT].
     */
    @Serializable data class Pack(val key: String) : ActivityIcon

    @Serializable data class Emoji(val value: String) : ActivityIcon

    /** Стикер Emoji Kitchen, вставленный с клавиатуры. */
    @Serializable data class Sticker(override val fileName: String) : ActivityIcon

    /** Фото из галереи, обрезанное в квадрат (круг — при рисовании). */
    @Serializable data class Photo(override val fileName: String) : ActivityIcon

    companion object {
        /** Иконка новой активности, пока пользователь не выбрал свою, — сердце из пака (решение пользователя). */
        const val DEFAULT_PACK_KEY = "heart"
        val DEFAULT: Pack = Pack(DEFAULT_PACK_KEY)

        /** Ключ иконки пака — имя файла: только латиница, цифры и «_» (в путь к файлу не попадёт «../»). */
        fun isPackKey(key: String): Boolean = key.isNotEmpty() && key.length <= 64 && key.all { it in 'a'..'z' || it in '0'..'9' || it == '_' }
    }
}

/** Активность. Не `Activity`, чтобы не путать с `android.app.Activity`. */
data class TrackedActivity(
    val id: Long,
    val name: String,
    val icon: ActivityIcon,
    val colorKey: String,
    val sortOrder: Int,
    val kind: ActivityKind,
    val isSleep: Boolean,
    val needsSupport: Boolean,
    /** «Серия»: считать дни подряд и хвалить в круглые даты (SPEC.md, «Статистика» → «Серии»). */
    val tracksStreak: Boolean,
    val isArchived: Boolean,
) {
    val isFreedom: Boolean get() = kind == ActivityKind.FREEDOM
}

/** Новая активность или правка существующей — то, что вводит пользователь. */
@Serializable
data class ActivityDraft(
    val name: String,
    val icon: ActivityIcon,
    val colorKey: String,
    val isSleep: Boolean,
    val needsSupport: Boolean,
    /** По умолчанию выключено: черновик, сохранённый до появления «Серии», читается без неё. */
    val tracksStreak: Boolean = false,
)

data class Session(
    val id: Long,
    val activityId: Long,
    val start: Instant,
    /** null — идёт сейчас. */
    val end: Instant?,
    val zone: TimeZone,
    val logicalDay: LocalDate,
)

/** Текущая сессия вместе с её активностью — то, что показывает главный экран. */
data class CurrentSession(
    val session: Session,
    val activity: TrackedActivity,
)

/**
 * Сессия вместе с активностью — строка ленты дня в статистике. Статистика получает её кусками по
 * логическим дням (DaySplitter): [day], [from]..[to] — часть сессии в этом дне; to = null — идёт
 * сейчас. Не разрезана — кусок равен всей сессии. Время и день в итогах — по куску; правка ленты
 * меняет саму [session].
 */
data class SessionEntry(
    val session: Session,
    val activity: TrackedActivity,
    val day: LocalDate = session.logicalDay,
    val from: Instant = session.start,
    val to: Instant? = session.end,
) {
    /** Кусок начинает сессию (а не продолжает её с прошлого дня). */
    val startsSession: Boolean get() = from == session.start

    /** Кусок кончается там же, где сессия (а не разрезан границей дня). */
    val endsSession: Boolean get() = to == session.end
}
