package com.sabonim.timespan.data.repo

import com.sabonim.timespan.core.time.DaySession
import com.sabonim.timespan.core.time.epochDay
import com.sabonim.timespan.core.time.instantOfEpochMilli
import com.sabonim.timespan.core.time.toDate
import com.sabonim.timespan.core.time.toEpochDay
import com.sabonim.timespan.data.db.TimespanDatabase
import com.sabonim.timespan.data.db.dao.SessionDao
import com.sabonim.timespan.data.db.entity.SessionEntity
import com.sabonim.timespan.data.db.toDomain
import com.sabonim.timespan.domain.model.Session
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.time.Duration
import kotlin.time.Instant

/** Сессия с её текущим логическим днём — для пересчёта дней. */
data class DayRow(val session: DaySession, val logicalDay: LocalDate)

/**
 * Запись в таблицу `sessions`. Вызывает **только TrackingService**
 * (docs/code-rules.md, «Инвариант трекинга»); читать для экранов — SessionRepository.
 * Наружу — доменные типы, Entity остаётся в `data`.
 */
class SessionStore(
    private val db: TimespanDatabase,
    private val dao: SessionDao,
) {
    suspend fun <T> transaction(block: suspend () -> T): T = db.withTransaction(block)

    suspend fun open(): Session? = dao.getOpen()?.toDomain()

    suspend fun closedEndingAt(end: Instant): Session? = dao.getClosedEndingAt(end.toEpochMilliseconds())?.toDomain()

    /** Открыть новую сессию. День — временный, его сразу пересчитывает TrackingService. */
    suspend fun insertOpen(activityId: Long, start: Instant, zone: TimeZone): Long =
        dao.insert(
            SessionEntity(
                activityId = activityId,
                startMs = start.toEpochMilliseconds(),
                endMs = null,
                zoneId = zone.id,
                logicalDay = start.toDate(zone).toEpochDay(),
            ),
        )

    suspend fun get(id: Long): Session? = dao.get(id)?.toDomain()

    suspend fun startingAt(start: Instant): Session? = dao.getStartingAt(start.toEpochMilliseconds())?.toDomain()

    /** Сессии, пересекающие [from, to] или касающиеся его концами; to = null — до конца истории. */
    suspend fun window(from: Instant, to: Instant?): List<Session> =
        dao.window(from.toEpochMilliseconds(), to?.toEpochMilliseconds() ?: Long.MAX_VALUE).map { it.toDomain() }

    suspend fun update(id: Long, activityId: Long, start: Instant, end: Instant?) =
        dao.update(id, activityId, start.toEpochMilliseconds(), end?.toEpochMilliseconds())

    /** Вставить сессию (закрытую или идущую). День — временный, его пересчитывает TrackingService. */
    suspend fun insert(activityId: Long, start: Instant, end: Instant?, zone: TimeZone): Long =
        dao.insert(
            SessionEntity(
                activityId = activityId,
                startMs = start.toEpochMilliseconds(),
                endMs = end?.toEpochMilliseconds(),
                zoneId = zone.id,
                logicalDay = start.toDate(zone).toEpochDay(),
            ),
        )

    suspend fun close(id: Long, end: Instant) = dao.close(id, end.toEpochMilliseconds())

    suspend fun reopen(id: Long) = dao.reopen(id)

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun dayRowsFrom(from: Instant): List<DayRow> =
        dao.dayRowsFrom(from.toEpochMilliseconds().coerceAtLeast(0)).map {
            DayRow(
                session = DaySession(
                    id = it.id,
                    start = instantOfEpochMilli(it.startMs),
                    end = it.endMs?.let(::instantOfEpochMilli),
                    zone = TimeZone.of(it.zoneId),
                    isSleep = it.isSleep,
                ),
                logicalDay = epochDay(it.logicalDay),
            )
        }

    /** Сессии сна длиннее [limit] (идущая — до [now]), после [keep] от начала которых остаётся не меньше [minTail]. */
    suspend fun forgottenSleep(limit: Duration, keep: Duration, minTail: Duration, now: Instant): List<Session> =
        dao.forgottenSleep(limit.inWholeMilliseconds, keep.inWholeMilliseconds, minTail.inWholeMilliseconds, now.toEpochMilliseconds()).map { it.toDomain() }

    /** Последняя сессия, начатая до [before]; null — её нет. */
    suspend fun lastBefore(before: Instant): Session? = dao.lastBefore(before.toEpochMilliseconds().coerceAtLeast(0))?.toDomain()

    suspend fun setLogicalDay(id: Long, day: LocalDate) = dao.setLogicalDay(id, day.toEpochDay())
}
