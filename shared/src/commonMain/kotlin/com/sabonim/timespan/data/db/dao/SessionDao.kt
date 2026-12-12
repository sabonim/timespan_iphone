package com.sabonim.timespan.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.sabonim.timespan.data.db.entity.SessionDayRow
import com.sabonim.timespan.data.db.entity.SessionEntity
import com.sabonim.timespan.data.db.entity.SessionWithActivity
import kotlinx.coroutines.flow.Flow

/**
 * Запись в `sessions` — только из TrackingService (docs/code-rules.md, «Инвариант трекинга»).
 */
@Dao
interface SessionDao {

    @Transaction
    @Query("SELECT * FROM sessions WHERE endMs IS NULL LIMIT 1")
    fun observeOpenWithActivity(): Flow<SessionWithActivity?>

    @Query("SELECT * FROM sessions WHERE endMs IS NULL LIMIT 1")
    suspend fun getOpen(): SessionEntity?

    /**
     * Сессии, которые могут задеть логические дни [fromDay]..[toDay] (epochDay), по порядку — для
     * статистики: начатые в эти дни и долгие, начатые раньше, но шедшие ещё после [endedAfterMs]
     * (их куски в эти дни отбирает StatsRepository).
     */
    @Transaction
    @Query(
        """
        SELECT * FROM sessions
        WHERE logicalDay <= :toDay AND (logicalDay >= :fromDay OR endMs IS NULL OR endMs > :endedAfterMs)
        ORDER BY startMs, id
        """,
    )
    fun observeDaysTouching(fromDay: Long, toDay: Long, endedAfterMs: Long): Flow<List<SessionWithActivity>>

    /** Сессии, задевающие [fromMs, toMs) по времени (не по логическому дню) — для «Ритма». */
    @Transaction
    @Query("SELECT * FROM sessions WHERE (endMs IS NULL OR endMs > :fromMs) AND startMs < :toMs ORDER BY startMs, id")
    fun observeWindow(fromMs: Long, toMs: Long): Flow<List<SessionWithActivity>>

    /** Все сессии дела [activityId] по порядку — для «Сводки» активности. */
    @Transaction
    @Query("SELECT * FROM sessions WHERE activityId = :activityId ORDER BY startMs, id")
    fun observeActivity(activityId: Long): Flow<List<SessionWithActivity>>

    /** То же разом — для похвалы за серию в момент переключения. */
    @Transaction
    @Query("SELECT * FROM sessions WHERE activityId = :activityId ORDER BY startMs, id")
    suspend fun forActivity(activityId: Long): List<SessionWithActivity>

    /**
     * Все сессии действующих дел с «Серией» по порядку — для списка серий.
     * «Серия» хранится в колонке blocksApps (см. ActivityEntity.tracksStreak).
     */
    @Transaction
    @Query(
        """
        SELECT * FROM sessions
        WHERE activityId IN (SELECT id FROM activities WHERE blocksApps = 1 AND isArchived = 0 AND kind = 'NORMAL')
        ORDER BY startMs, id
        """,
    )
    fun observeStreakSessions(): Flow<List<SessionWithActivity>>

    /** Самый ранний логический день истории (epochDay); null — истории нет. */
    @Query("SELECT MIN(logicalDay) FROM sessions")
    fun observeFirstDay(): Flow<Long?>

    @Query("SELECT COUNT(*) FROM sessions WHERE activityId = :activityId")
    suspend fun countForActivity(activityId: Long): Int

    @Insert
    suspend fun insert(session: SessionEntity): Long

    @Query("UPDATE sessions SET endMs = :endMs WHERE id = :id")
    suspend fun close(id: Long, endMs: Long)

    @Query("UPDATE sessions SET endMs = NULL WHERE id = :id")
    suspend fun reopen(id: Long)

    @Query("SELECT * FROM sessions WHERE endMs = :endMs LIMIT 1")
    suspend fun getClosedEndingAt(endMs: Long): SessionEntity?

    @Query("SELECT * FROM sessions WHERE startMs = :startMs LIMIT 1")
    suspend fun getStartingAt(startMs: Long): SessionEntity?

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun get(id: Long): SessionEntity?

    /** Сессии, пересекающие [fromMs, toMs] или касающиеся его концами, по порядку. */
    @Query("SELECT * FROM sessions WHERE (endMs IS NULL OR endMs >= :fromMs) AND startMs <= :toMs ORDER BY startMs, id")
    suspend fun window(fromMs: Long, toMs: Long): List<SessionEntity>

    @Query("UPDATE sessions SET activityId = :activityId, startMs = :startMs, endMs = :endMs WHERE id = :id")
    suspend fun update(id: Long, activityId: Long, startMs: Long, endMs: Long?)

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query(
        """
        SELECT s.id, s.startMs, s.endMs, s.zoneId, s.logicalDay, a.isSleep
        FROM sessions s JOIN activities a ON a.id = s.activityId
        WHERE s.startMs >= :fromMs
        ORDER BY s.startMs, s.id
        """,
    )
    suspend fun dayRowsFrom(fromMs: Long): List<SessionDayRow>

    /**
     * Забытый сон (TrackingService): сессии сна (идущая — до [nowMs]) длиннее [longerThanMs], у которых после
     * [keepMs] от начала остаётся не меньше [minTailMs]; по порядку. Кончившиеся «в будущем» (часы телефона
     * перевели назад) — не трогаем: правку туда не записать.
     */
    @Query(
        """
        SELECT s.* FROM sessions s JOIN activities a ON a.id = s.activityId
        WHERE a.isSleep = 1 AND (s.endMs IS NULL OR s.endMs <= :nowMs)
            AND COALESCE(s.endMs, :nowMs) - s.startMs > :longerThanMs
            AND COALESCE(s.endMs, :nowMs) - s.startMs - :keepMs >= :minTailMs
        ORDER BY s.startMs, s.id
        """,
    )
    suspend fun forgottenSleep(longerThanMs: Long, keepMs: Long, minTailMs: Long, nowMs: Long): List<SessionEntity>

    @Query("SELECT * FROM sessions WHERE startMs < :beforeMs ORDER BY startMs DESC, id DESC LIMIT 1")
    suspend fun lastBefore(beforeMs: Long): SessionEntity?

    @Query("UPDATE sessions SET logicalDay = :logicalDay WHERE id = :id")
    suspend fun setLogicalDay(id: Long, logicalDay: Long)
}
