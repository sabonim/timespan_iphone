package com.sabonim.timespan.feature.stats

import com.sabonim.timespan.core.time.AppClock
import com.sabonim.timespan.core.time.minusDays
import com.sabonim.timespan.core.time.toDate
import com.sabonim.timespan.core.time.today
import com.sabonim.timespan.core.time.toEpochDay
import com.sabonim.timespan.data.db.dao.SessionDao
import com.sabonim.timespan.data.db.entity.SessionEntity
import com.sabonim.timespan.data.repo.ActivityRepository
import com.sabonim.timespan.data.repo.StatsRepository
import com.sabonim.timespan.domain.tracking.TrackingService
import com.sabonim.timespan.domain.model.ActivityDraft
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.resources.*
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

/**
 * Две недели выдуманной истории — только для снимка статистики в симуляторе на GitHub
 * (параметр запуска `-timespanDemo stats`, SystemUi.kt; с телефона так не открыть).
 * Пишется, только если истории ещё нет: настоящие данные не трогаются.
 */
internal object DemoStats {
    private class Demo(val key: String, val pack: String, val name: StringResource, val color: String, val sleep: Boolean = false, val streak: Boolean = false)

    private val ACTIVITIES = listOf(
        Demo("sleep", "moon", Res.string.preset_sleep, "indigo", sleep = true),
        Demo("eat", "cutlery", Res.string.preset_eating, "lime"),
        Demo("work", "case", Res.string.preset_work, "slate", streak = true),
        Demo("walk", "walk", Res.string.preset_walk, "green"),
        Demo("feed", "phone", Res.string.preset_feed, "pink"),
        Demo("read", "book", Res.string.preset_reading, "teal", streak = true),
    )

    /** Обычный день: дело и час:минута начала; день начинается со сна накануне в 23:30. */
    private val SCHEDULE = listOf(
        "eat" to (7 to 30), "walk" to (8 to 0), "work" to (8 to 30), "eat" to (12 to 40),
        "work" to (13 to 20), "walk" to (17 to 40), "feed" to (18 to 30), "read" to (20 to 0),
        "feed" to (21 to 20), "sleep" to (23 to 30),
    )

    private const val DAYS = 14

    suspend fun seed(activities: ActivityRepository, stats: StatsRepository, sessionDao: SessionDao, tracking: TrackingService, clock: AppClock) {
        if (stats.observeFirstDay().first() != null) return
        val drafts = ACTIVITIES.map {
            ActivityDraft(getString(it.name), ActivityIcon.Pack(it.pack), it.color, isSleep = it.sleep, needsSupport = false, tracksStreak = it.streak)
        }
        val ids = ACTIVITIES.map { it.key }.zip(activities.createAll(drafts)).toMap()
        val zone = clock.zone
        val now = clock.instant()
        val today = clock.today()
        // Начала дел подряд: каждое кончается, где начинается следующее
        val starts = ArrayList<Pair<String, LocalDateTime>>()
        starts += "sleep" to today.minusDays(DAYS).atTime(LocalTime(23, 30))
        for (back in DAYS - 1 downTo 0) {
            val date = today.minusDays(back)
            // Дни немного разные: столбики и сравнение с прошлой неделей не одинаковы
            val shift = (back * 17) % 40
            SCHEDULE.forEach { (key, hm) ->
                val minute = (hm.second + if (key == "sleep") 0 else shift / 2).coerceAtMost(59)
                starts += key to date.atTime(LocalTime(hm.first, minute))
            }
        }
        val moments = starts.map { (key, at) -> key to at.toInstant(zone) }.filter { it.second < now }
        moments.forEachIndexed { i, (key, start) ->
            val end = moments.getOrNull(i + 1)?.second
            sessionDao.insert(
                SessionEntity(
                    activityId = ids.getValue(key),
                    startMs = start.toEpochMilliseconds(),
                    endMs = end?.toEpochMilliseconds(),
                    zoneId = zone.id,
                    logicalDay = start.toDate(zone).toEpochDay(),
                ),
            )
        }
        // Логические дни (сон накануне — в следующем дне) считает сам DayAssigner
        tracking.recomputeAllDays()
    }
}
