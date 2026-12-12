package com.sabonim.timespan.data.db

import com.sabonim.timespan.data.db.entity.ActivityEntity
import com.sabonim.timespan.data.db.entity.IconType
import com.sabonim.timespan.data.db.entity.PomodoroSegmentEntity
import com.sabonim.timespan.data.db.entity.SessionEntity
import com.sabonim.timespan.data.db.entity.SessionWithActivity
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.model.CurrentSession
import com.sabonim.timespan.domain.model.PomodoroSegment
import com.sabonim.timespan.domain.model.Session
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.core.time.epochDay
import com.sabonim.timespan.core.time.instantOfEpochMilli
import kotlinx.datetime.TimeZone
import kotlin.time.Duration.Companion.milliseconds

/** Entity ↔ доменная модель. Entity не выходит за пакет `data` (docs/code-rules.md, «Слои»). */

fun ActivityEntity.toDomain() = TrackedActivity(
    id = id,
    name = name,
    icon = when (iconType) {
        IconType.EMOJI -> ActivityIcon.Emoji(iconValue)
        IconType.STICKER -> ActivityIcon.Sticker(iconValue)
        IconType.PHOTO -> ActivityIcon.Photo(iconValue)
        IconType.PACK -> ActivityIcon.Pack(iconValue)
    },
    colorKey = colorKey,
    sortOrder = sortOrder,
    kind = kind,
    isSleep = isSleep,
    needsSupport = needsSupport,
    tracksStreak = tracksStreak,
    isArchived = isArchived,
)

val ActivityIcon.type: IconType
    get() = when (this) {
        is ActivityIcon.Emoji -> IconType.EMOJI
        is ActivityIcon.Sticker -> IconType.STICKER
        is ActivityIcon.Photo -> IconType.PHOTO
        is ActivityIcon.Pack -> IconType.PACK
    }

val ActivityIcon.value: String
    get() = when (this) {
        is ActivityIcon.Emoji -> value
        is ActivityIcon.Sticker -> fileName
        is ActivityIcon.Photo -> fileName
        is ActivityIcon.Pack -> key
    }

fun SessionEntity.toDomain() = Session(
    id = id,
    activityId = activityId,
    start = instantOfEpochMilli(startMs),
    end = endMs?.let(::instantOfEpochMilli),
    zone = TimeZone.of(zoneId),
    logicalDay = epochDay(logicalDay),
)

fun SessionWithActivity.toDomain() = CurrentSession(
    session = session.toDomain(),
    activity = activity.toDomain(),
)

fun SessionWithActivity.toEntry() = SessionEntry(
    session = session.toDomain(),
    activity = activity.toDomain(),
)

fun PomodoroSegmentEntity.toDomain() = PomodoroSegment(
    id = id,
    runStart = instantOfEpochMilli(runStartMs),
    phase = phase,
    cycle = cycle,
    start = instantOfEpochMilli(startMs),
    length = lengthMs.milliseconds,
    paused = pausedMs.milliseconds,
    pausedAt = pausedAtMs?.let(::instantOfEpochMilli),
    end = endMs?.let(::instantOfEpochMilli),
    status = status,
    closesRun = closesRun,
)
