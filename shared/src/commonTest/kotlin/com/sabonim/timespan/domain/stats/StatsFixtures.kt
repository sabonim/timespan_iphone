package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.core.time.DaySplitter
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.model.ActivityKind
import com.sabonim.timespan.domain.model.Session
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.model.TrackedActivity
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** Общие заготовки тестов статистики: Берлин — там переводят часы (docs/code-rules.md). */
internal object StatsFixtures {
    val berlin: TimeZone = TimeZone.of("Europe/Berlin")

    fun at(local: String, zone: TimeZone = berlin): Instant = LocalDateTime.parse(local).toInstant(zone)

    fun day(date: String): LocalDate = LocalDate.parse(date)

    fun activity(id: Long, sleep: Boolean = false, streak: Boolean = false) = TrackedActivity(
        id = id,
        name = "a$id",
        icon = ActivityIcon.Emoji("😴"),
        colorKey = "indigo",
        sortOrder = 0,
        kind = ActivityKind.NORMAL,
        isSleep = sleep,
        needsSupport = false,
        tracksStreak = streak,
        isArchived = false,
    )

    private var nextId = 1L

    /** Сессия [from]..[to] (to = null — идёт); логический день — [logicalDay] или дата начала. */
    fun entry(from: String, to: String?, activityId: Long = 7, sleep: Boolean = false, logicalDay: String? = null, zone: TimeZone = berlin) = SessionEntry(
        Session(nextId++, activityId, at(from, zone), to?.let { at(it, zone) }, zone, LocalDate.parse(logicalDay ?: from.take(10))),
        activity(activityId, sleep),
    )

    /** Куски [entry] по дням — как их отдаёт статистике StatsRepository (DaySplitter). */
    fun split(entry: SessionEntry, now: Instant, fallbackHour: Int = 4): List<SessionEntry> {
        val s = entry.session
        return DaySplitter.pieces(s.start, s.end, s.zone, s.logicalDay, fallbackHour, now)
            .map { SessionEntry(s, entry.activity, it.day, it.from, it.to) }
    }
}
