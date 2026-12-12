package com.sabonim.timespan.data.repo

import com.sabonim.timespan.data.db.TimespanDatabase
import com.sabonim.timespan.data.db.dao.ActivityDao
import com.sabonim.timespan.data.db.dao.SessionDao
import com.sabonim.timespan.data.db.entity.ActivityEntity
import com.sabonim.timespan.data.db.toDomain
import com.sabonim.timespan.data.db.type
import com.sabonim.timespan.data.db.value
import com.sabonim.timespan.data.files.IconUsage
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.model.ActivityDraft
import com.sabonim.timespan.domain.model.ActivityKind
import com.sabonim.timespan.domain.model.TrackedActivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import com.sabonim.timespan.core.time.AppClock
import com.sabonim.timespan.core.time.toEpochDay
import kotlinx.datetime.LocalDate
import okio.IOException

class ActivityRepository(
    private val db: TimespanDatabase,
    private val activityDao: ActivityDao,
    private val sessionDao: SessionDao,
    private val clock: AppClock,
    private val usage: IconUsage,
) {
    /** Активности на главном экране: без архивных и без «Свободы». */
    fun observeVisible(): Flow<List<TrackedActivity>> =
        activityDao.observeVisible().map { list -> list.map { it.toDomain() } }

    /** Для «Моих активностей»: сначала действующие, потом архив. */
    fun observeAllNormal(): Flow<List<TrackedActivity>> =
        activityDao.observeAllNormal().map { list -> list.map { it.toDomain() } }

    fun observe(id: Long): Flow<TrackedActivity?> = activityDao.observe(id).map { it?.toDomain() }

    suspend fun get(id: Long): TrackedActivity? = activityDao.get(id)?.toDomain()

    suspend fun freedom(): TrackedActivity =
        checkNotNull(activityDao.getFreedom()) { "freedom activity missing" }.toDomain()

    /**
     * «Свобода» для «Моих активностей» и шторки: её название, иконку и цвет можно менять.
     * null — строки нет (не должно быть): без неё пропадает только её строка и кнопка,
     * а не весь список и не все уведомления; о пропаже говорит главный экран (TrackerViewModel).
     */
    fun observeFreedom(): Flow<TrackedActivity?> = activityDao.observeFreedom().map { it?.toDomain() }

    suspend fun findFreedom(): TrackedActivity? = activityDao.getFreedom()?.toDomain()

    /** Для кнопок уведомления: недавние первыми, без архива и «Свободы». */
    suspend fun recentFirst(limit: Int): List<TrackedActivity> = activityDao.recentFirst(limit).map { it.toDomain() }

    /** С чего чаще начинается день (логические дни с [since]); без сна, архива и «Свободы». */
    suspend fun morningFirst(since: LocalDate, limit: Int): List<TrackedActivity> =
        activityDao.morningFirst(since.toEpochDay(), limit).map { it.toDomain() }

    suspend fun hasAny(): Boolean = activityDao.countNormal() > 0

    /** Онбординг пройден ⇔ есть хотя бы одна своя активность (без отдельного флага, который мог бы разойтись с БД). */
    fun observeHasAny(): Flow<Boolean> = activityDao.observeCountNormal().map { it > 0 }

    suspend fun create(draft: ActivityDraft): Long = usage.changing {
        requireIconFile(draft.icon)
        db.withTransaction { activityDao.insert(draft.toNewEntity(activityDao.maxSortOrder() + 1)) }
    }

    suspend fun createAll(drafts: List<ActivityDraft>): List<Long> = db.withTransaction {
        val first = activityDao.maxSortOrder() + 1
        drafts.mapIndexed { index, draft -> activityDao.insert(draft.toNewEntity(first + index)) }
    }

    /**
     * Изменить дело по его виду, прочитанному в той же транзакции: два быстрых изменения
     * (галочки подряд) не затирают друг друга. [inTransaction] — работа, которая должна
     * пройти или не пройти вместе с изменением (пересчёт дней — TrackingService).
     * Не удалось — дело не изменено, и старая картинка не тронута.
     */
    suspend fun edit(
        id: Long,
        change: (ActivityDraft) -> ActivityDraft,
        inTransaction: suspend (before: TrackedActivity, after: ActivityDraft) -> Unit = { _, _ -> },
    ) = usage.changing {
        val old = db.withTransaction {
            val old = checkNotNull(activityDao.get(id)) { "activity $id missing" }
            val before = old.toDomain()
            val changed = change(ActivityDraft(before.name, before.icon, before.colorKey, before.isSleep, before.needsSupport, before.tracksStreak))
            // У «Свободы» меняются только название, иконка и цвет (решение пользователя):
            // галочки «Сон», «Поддержка», «Серия» сломали бы её особое поведение
            val draft = if (old.kind == ActivityKind.FREEDOM) {
                changed.copy(isSleep = before.isSleep, needsSupport = before.needsSupport, tracksStreak = before.tracksStreak)
            } else {
                changed
            }
            requireIconFile(draft.icon)
            replace(old, draft)
            inTransaction(before, draft)
            old
        }
        release(old.toDomain().icon.fileName)
    }

    private suspend fun replace(old: ActivityEntity, draft: ActivityDraft) {
        activityDao.update(
            old.copy(
                name = draft.name.trim(),
                iconType = draft.icon.type,
                iconValue = draft.icon.value,
                colorKey = draft.colorKey,
                isSleep = draft.isSleep,
                needsSupport = draft.needsSupport,
                tracksStreak = draft.tracksStreak,
            ),
        )
    }

    suspend fun setArchived(id: Long, archived: Boolean) = db.withTransaction {
        val old = checkNotNull(activityDao.get(id)) { "activity $id missing" }
        check(old.kind != ActivityKind.FREEDOM) { "freedom cannot be archived" }
        // Из архива — в конец списка: старый номер мог уже достаться другой активности
        val sortOrder = if (archived) old.sortOrder else activityDao.maxSortOrder() + 1
        activityDao.update(old.copy(isArchived = archived, sortOrder = sortOrder))
    }

    /** Удалить можно только активность без истории; с историей — только в архив. */
    suspend fun hasHistory(id: Long): Boolean = sessionDao.countForActivity(id) > 0

    suspend fun delete(id: Long) = usage.changing {
        val old = db.withTransaction {
            // «Свобода» одна на всё приложение: без неё не переключиться и не восстановить бэкап
            check(activityDao.get(id)?.kind != ActivityKind.FREEDOM) { "freedom cannot be deleted" }
            check(!hasHistory(id)) { "activity $id has history; archive instead" }
            activityDao.get(id).also { activityDao.delete(id) }
        }
        release(old?.toDomain()?.icon?.fileName)
    }

    /** Ссылка на пропавший файл в БД — навсегда смайлик вместо картинки: такое не сохраняем. */
    private suspend fun IconUsage.Changes.requireIconFile(icon: ActivityIcon) {
        val file = icon.fileName ?: return
        if (!keep(file)) throw IOException("icon file missing")
    }

    /** Порядок на главном экране: [orderedIds] — все видимые активности в новом порядке. */
    suspend fun reorder(orderedIds: List<Long>) = db.withTransaction {
        orderedIds.forEachIndexed { index, id -> activityDao.setSortOrder(id, index) }
    }

    private fun ActivityDraft.toNewEntity(sortOrder: Int) = ActivityEntity(
        name = name.trim(),
        iconType = icon.type,
        iconValue = icon.value,
        colorKey = colorKey,
        sortOrder = sortOrder,
        kind = ActivityKind.NORMAL,
        isSleep = isSleep,
        needsSupport = needsSupport,
        tracksStreak = tracksStreak,
        isArchived = false,
        createdAtMs = clock.millis(),
    )
}
