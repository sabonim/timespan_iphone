package com.sabonim.timespan.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.sabonim.timespan.data.db.entity.ActivityEntity
import com.sabonim.timespan.data.db.entity.PomodoroSegmentEntity
import com.sabonim.timespan.data.db.entity.SessionEntity

/**
 * Бэкап: всё целиком наружу и обратно. Пишет только BackupRepository и только
 * в одной транзакции — сессии меняет TrackingService, кроме восстановления
 * (docs/code-rules.md, «Инвариант трекинга»: в файле он уже соблюдён и проверен).
 */
@Dao
interface BackupDao {

    @Query("SELECT * FROM activities ORDER BY id")
    suspend fun activities(): List<ActivityEntity>

    @Query("SELECT * FROM sessions ORDER BY startMs, id")
    suspend fun sessions(): List<SessionEntity>

    @Query("SELECT * FROM pomodoro_segments ORDER BY id")
    suspend fun segments(): List<PomodoroSegmentEntity>

    @Query("DELETE FROM pomodoro_segments")
    suspend fun deleteSegments()

    @Query("DELETE FROM sessions")
    suspend fun deleteSessions()

    @Query("DELETE FROM activities")
    suspend fun deleteActivities()

    @Insert
    suspend fun insertActivities(rows: List<ActivityEntity>)

    @Insert
    suspend fun insertSessions(rows: List<SessionEntity>)

    @Insert
    suspend fun insertSegments(rows: List<PomodoroSegmentEntity>)
}
