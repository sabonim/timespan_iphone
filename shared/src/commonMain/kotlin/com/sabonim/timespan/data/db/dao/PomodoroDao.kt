package com.sabonim.timespan.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.sabonim.timespan.data.db.entity.PomodoroSegmentEntity
import com.sabonim.timespan.domain.model.SegmentStatus
import kotlinx.coroutines.flow.Flow

/** Запись в `pomodoro_segments` — только из PomodoroService. */
@Dao
interface PomodoroDao {

    @Query("SELECT * FROM pomodoro_segments ORDER BY id DESC LIMIT 1")
    fun observeLast(): Flow<PomodoroSegmentEntity?>

    @Query("SELECT * FROM pomodoro_segments ORDER BY id DESC LIMIT 1")
    suspend fun getLast(): PomodoroSegmentEntity?

    @Query("SELECT * FROM pomodoro_segments WHERE id = :id")
    suspend fun get(id: Long): PomodoroSegmentEntity?

    @Query("SELECT * FROM pomodoro_segments WHERE runStartMs = :runStartMs ORDER BY id")
    suspend fun run(runStartMs: Long): List<PomodoroSegmentEntity>

    /** Фокусы, задевающие [fromMs, toMs) — для статистики. */
    @Query(
        "SELECT * FROM pomodoro_segments WHERE phase = 'FOCUS' AND startMs < :toMs " +
            "AND (endMs IS NULL OR endMs > :fromMs) ORDER BY startMs",
    )
    fun observeFocus(fromMs: Long, toMs: Long): Flow<List<PomodoroSegmentEntity>>

    @Insert
    suspend fun insert(segment: PomodoroSegmentEntity): Long

    @Query("UPDATE pomodoro_segments SET endMs = :endMs, status = :status, pausedMs = :pausedMs, pausedAtMs = NULL WHERE id = :id")
    suspend fun finish(id: Long, endMs: Long, status: SegmentStatus, pausedMs: Long)

    @Query("UPDATE pomodoro_segments SET pausedAtMs = :pausedAtMs, pausedMs = :pausedMs WHERE id = :id")
    suspend fun setPause(id: Long, pausedAtMs: Long?, pausedMs: Long)

    @Query("UPDATE pomodoro_segments SET closesRun = 1 WHERE id = :id")
    suspend fun closeRun(id: Long)
}
