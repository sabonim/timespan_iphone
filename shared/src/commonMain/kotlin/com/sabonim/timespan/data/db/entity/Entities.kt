package com.sabonim.timespan.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.sabonim.timespan.domain.model.ActivityKind
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.SegmentStatus

/** В БД — имя (TEXT): новое значение схему не меняет. [hasFile] — iconValue — имя файла в IconStore. */
enum class IconType(val hasFile: Boolean) { EMOJI(false), STICKER(true), PHOTO(true), PACK(false) }

@Entity(tableName = "activities")
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val iconType: IconType,
    val iconValue: String,
    val colorKey: String,
    val sortOrder: Int,
    val kind: ActivityKind,
    val isSleep: Boolean,
    /** «Поддержка» — пожелание успехов при старте. Колонка зовётся isWork с v1: имя в БД не меняем, чтобы не делать миграцию. */
    @ColumnInfo(name = "isWork") val needsSupport: Boolean,
    /**
     * «Серия» — считать дни подряд. Колонка зовётся blocksApps: она осталась от отменённого блокировщика
     * приложений и всегда была 0 — заняли её, чтобы не делать миграцию на данных пользователя.
     */
    @ColumnInfo(name = "blocksApps") val tracksStreak: Boolean,
    val isArchived: Boolean,
    val createdAtMs: Long,
)

@Entity(
    tableName = "sessions",
    foreignKeys = [
        ForeignKey(
            entity = ActivityEntity::class,
            parentColumns = ["id"],
            childColumns = ["activityId"],
            // Активность с историей не удаляется — только в архив
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("activityId"), Index("startMs"), Index("logicalDay")],
)
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val activityId: Long,
    val startMs: Long,
    /** NULL — сессия идёт сейчас; такая строка одна (триггер в [com.sabonim.timespan.data.db.DatabaseTriggers]). */
    val endMs: Long?,
    val zoneId: String,
    /** epochDay; считает DayAssigner. */
    val logicalDay: Long,
    /**
     * Не используется: «не беспокоить» на срок переживает смену активности,
     * поэтому живёт в NotificationStateRepository, а не в сессии. Колонка
     * осталась от схемы v1 — убрать при следующей миграции.
     */
    @ColumnInfo(defaultValue = "NULL") val dndUntilMs: Long? = null,
)

data class SessionWithActivity(
    @Embedded val session: SessionEntity,
    @Relation(parentColumn = "activityId", entityColumn = "id")
    val activity: ActivityEntity,
)

/** Строка для пересчёта логических дней: сессия + флаг «сон» её активности. */
data class SessionDayRow(
    val id: Long,
    val startMs: Long,
    val endMs: Long?,
    val zoneId: String,
    val logicalDay: Long,
    val isSleep: Boolean,
)

/**
 * Отрезок помодоро. Без ссылки на сессию: правка ленты дня режет и удаляет
 * сессии, а помодоро привязан ко времени, не к записи.
 */
@Entity(tableName = "pomodoro_segments", indices = [Index("startMs"), Index("runStartMs")])
data class PomodoroSegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val runStartMs: Long,
    val phase: PomodoroPhase,
    val cycle: Int,
    val startMs: Long,
    val lengthMs: Long,
    val pausedMs: Long,
    val pausedAtMs: Long?,
    /** NULL — отрезок идёт (или на паузе); такой один (триггер). */
    val endMs: Long?,
    val status: SegmentStatus,
    val closesRun: Boolean,
)
