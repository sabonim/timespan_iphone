package com.sabonim.timespan.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.sabonim.timespan.data.db.entity.ActivityEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ActivityDao {

    @Query("SELECT * FROM activities WHERE kind = 'NORMAL' AND isArchived = 0 ORDER BY sortOrder, id")
    fun observeVisible(): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activities WHERE kind = 'NORMAL' ORDER BY isArchived, sortOrder, id")
    fun observeAllNormal(): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activities WHERE id = :id")
    suspend fun get(id: Long): ActivityEntity?

    @Query("SELECT * FROM activities WHERE id = :id")
    fun observe(id: Long): Flow<ActivityEntity?>

    @Query("SELECT * FROM activities WHERE kind = 'FREEDOM' LIMIT 1")
    suspend fun getFreedom(): ActivityEntity?

    @Query("SELECT * FROM activities WHERE kind = 'FREEDOM' LIMIT 1")
    fun observeFreedom(): Flow<ActivityEntity?>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM activities")
    suspend fun maxSortOrder(): Int

    @Query("SELECT COUNT(*) FROM activities WHERE kind = 'NORMAL'")
    suspend fun countNormal(): Int

    @Query("SELECT COUNT(*) FROM activities WHERE kind = 'NORMAL'")
    fun observeCountNormal(): Flow<Int>

    /**
     * Кнопки постоянного уведомления: сначала недавно использованные, потом
     * остальные по порядку на главном экране (в первые дни истории мало).
     */
    @Query(
        """
        SELECT a.* FROM activities a
        LEFT JOIN (SELECT activityId, MAX(startMs) AS lastMs FROM sessions GROUP BY activityId) s
            ON s.activityId = a.id
        WHERE a.kind = 'NORMAL' AND a.isArchived = 0
        ORDER BY s.lastMs IS NULL, s.lastMs DESC, a.sortOrder, a.id
        LIMIT :limit
        """,
    )
    suspend fun recentFirst(limit: Int): List<ActivityEntity>

    /**
     * Утреннее приглашение: с чего человек чаще всего начинает день — первая
     * не-сонная сессия каждого логического дня начиная с [fromDay]. Дальше —
     * остальные по порядку на главном экране.
     */
    @Query(
        """
        SELECT a.* FROM activities a
        LEFT JOIN (
            SELECT s.activityId, COUNT(*) AS n, MAX(s.startMs) AS lastMs
            FROM sessions s JOIN activities sa ON sa.id = s.activityId
            WHERE s.logicalDay >= :fromDay AND sa.kind = 'NORMAL' AND sa.isSleep = 0
                AND s.startMs = (
                    SELECT MIN(s2.startMs) FROM sessions s2 JOIN activities a2 ON a2.id = s2.activityId
                    WHERE s2.logicalDay = s.logicalDay AND a2.kind = 'NORMAL' AND a2.isSleep = 0
                )
            GROUP BY s.activityId
        ) m ON m.activityId = a.id
        WHERE a.kind = 'NORMAL' AND a.isArchived = 0 AND a.isSleep = 0
        ORDER BY m.n IS NULL, m.n DESC, m.lastMs DESC, a.sortOrder, a.id
        LIMIT :limit
        """,
    )
    suspend fun morningFirst(fromDay: Long, limit: Int): List<ActivityEntity>

    @Insert
    suspend fun insert(activity: ActivityEntity): Long

    @Update
    suspend fun update(activity: ActivityEntity)

    @Query("UPDATE activities SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun setSortOrder(id: Long, sortOrder: Int)

    @Query("DELETE FROM activities WHERE id = :id AND kind = 'NORMAL'")
    suspend fun delete(id: Long)

    /** Файлы картинок, на которые ссылаются дела (и архивные). */
    // Те же типы, что IconType.hasFile
    @Query("SELECT iconValue FROM activities WHERE iconType IN ('STICKER', 'PHOTO')")
    suspend fun iconFiles(): List<String>
}
