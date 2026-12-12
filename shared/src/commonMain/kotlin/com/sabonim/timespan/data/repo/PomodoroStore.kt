package com.sabonim.timespan.data.repo

import com.sabonim.timespan.data.db.TimespanDatabase
import com.sabonim.timespan.data.db.dao.PomodoroDao
import com.sabonim.timespan.data.db.entity.PomodoroSegmentEntity
import com.sabonim.timespan.data.db.toDomain
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroSegment
import com.sabonim.timespan.domain.model.SegmentStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Таблица `pomodoro_segments`. Пишет только PomodoroService; наружу —
 * доменные типы (docs/code-rules.md, «Слои»).
 */
class PomodoroStore(
    private val db: TimespanDatabase,
    private val dao: PomodoroDao,
) {
    suspend fun <T> transaction(block: suspend () -> T): T = db.withTransaction(block)

    fun observeLast(): Flow<PomodoroSegment?> = dao.observeLast().map { it?.toDomain() }

    suspend fun last(): PomodoroSegment? = dao.getLast()?.toDomain()

    suspend fun get(id: Long): PomodoroSegment? = dao.get(id)?.toDomain()

    suspend fun run(runStart: Instant): List<PomodoroSegment> = dao.run(runStart.toEpochMilliseconds()).map { it.toDomain() }

    suspend fun insertOpen(runStart: Instant, phase: PomodoroPhase, cycle: Int, start: Instant, length: Duration): Long =
        dao.insert(
            PomodoroSegmentEntity(
                runStartMs = runStart.toEpochMilliseconds(),
                phase = phase,
                cycle = cycle,
                startMs = start.toEpochMilliseconds(),
                lengthMs = length.inWholeMilliseconds,
                pausedMs = 0,
                pausedAtMs = null,
                endMs = null,
                status = SegmentStatus.RUNNING,
                closesRun = false,
            ),
        )

    suspend fun finish(id: Long, end: Instant, status: SegmentStatus, paused: Duration) =
        dao.finish(id, end.toEpochMilliseconds(), status, paused.inWholeMilliseconds)

    suspend fun setPause(id: Long, pausedAt: Instant?, paused: Duration) =
        dao.setPause(id, pausedAt?.toEpochMilliseconds(), paused.inWholeMilliseconds)

    suspend fun closeRun(id: Long) = dao.closeRun(id)
}
