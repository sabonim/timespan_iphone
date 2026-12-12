package com.sabonim.timespan.domain.stats

import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.model.ActivityKind
import com.sabonim.timespan.domain.model.Session
import com.sabonim.timespan.domain.model.SessionEntry
import com.sabonim.timespan.domain.model.TrackedActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.toInstant

/** Календарь активности: дни дела, насыщенность, клетки месяца и тепловой карты. */
class ActivityCalendarTest {

    private val zone = TimeZone.of("Europe/Berlin")

    private fun at(local: String): Instant = LocalDateTime.parse(local).toInstant(zone)

    private fun entry(id: Long, activityId: Long, from: String, to: String?, day: String) = SessionEntry(
        Session(id, activityId, at(from), to?.let(::at), zone, LocalDate.parse(day)),
        activity(activityId),
    )

    private fun activity(id: Long) = TrackedActivity(
        id = id,
        name = "a$id",
        icon = ActivityIcon.Emoji("📖"),
        colorKey = "indigo",
        sortOrder = 0,
        kind = ActivityKind.NORMAL,
        isSleep = false,
        needsSupport = false,
        tracksStreak = false,
        isArchived = false,
    )

    @Test
    fun `days of one activity - summed per logical day - others ignored - the running one up to now`() {
        val entries = listOf(
            entry(1, activityId = 7, "2026-10-20T09:00", "2026-10-20T10:00", day = "2026-10-20"),
            entry(2, activityId = 8, "2026-10-20T10:00", "2026-10-20T12:00", day = "2026-10-20"),
            entry(3, activityId = 7, "2026-10-20T12:00", "2026-10-20T12:30", day = "2026-10-20"),
            // Ночь перевода часов: 01:30–03:30 по циферблату — три часа; день логический — накануне
            entry(4, activityId = 7, "2026-10-25T01:30", "2026-10-25T03:30", day = "2026-10-24"),
            entry(5, activityId = 7, "2026-10-26T09:00", null, day = "2026-10-26"),
            // Пустые: дело длиной ноль (правка) и идущее «из будущего» (часы перевели назад) — дня нет
            entry(6, activityId = 7, "2026-10-21T09:00", "2026-10-21T09:00", day = "2026-10-21"),
            entry(7, activityId = 7, "2026-10-27T09:00", null, day = "2026-10-27"),
        )
        val days = ActivityCalendar.byDay(entries, activityId = 7, now = at("2026-10-26T09:45"))
        assertEquals(90.minutes, days[LocalDate.parse("2026-10-20")])
        assertEquals(3.hours, days[LocalDate.parse("2026-10-24")])
        assertNull(days[LocalDate.parse("2026-10-25")], "night belongs to the logical day")
        assertEquals(45.minutes, days[LocalDate.parse("2026-10-26")])
        assertEquals(3, days.size)
    }

    @Test
    fun `level - share of the longest day - rounded up - nothing is zero`() {
        val max = 4.hours
        assertEquals(0, ActivityCalendar.level(null, max))
        assertEquals(1, ActivityCalendar.level(10.minutes, max))
        assertEquals(3, ActivityCalendar.level(150.minutes, max))
        assertEquals(2, ActivityCalendar.level(70.minutes, max), "rounded up, not to the nearest")
        assertEquals(4, ActivityCalendar.level(max, max))
        assertEquals(0, ActivityCalendar.level(10.minutes, Duration.ZERO))
    }

    @Test
    fun `month cells follow the chosen first day of the week`() {
        // 1 октября 2026 — четверг
        val monday = ActivityCalendar.monthWeeks(YearMonth(2026, 10), DayOfWeek.MONDAY)
        assertEquals(5, monday.size)
        assertEquals(listOf(null, null, null) + (1..4).map { LocalDate(2026, 10, it) }, monday.first())
        assertEquals((26..31).map { LocalDate(2026, 10, it) } + null, monday.last())

        val sunday = ActivityCalendar.monthWeeks(YearMonth(2026, 10), DayOfWeek.SUNDAY)
        assertEquals(listOf(null, null, null, null) + (1..3).map { LocalDate(2026, 10, it) }, sunday.first())
        assertEquals((25..31).map { LocalDate(2026, 10, it) }, sunday.last())
    }

    @Test
    fun `a month that starts and ends on the week edges has no empty rows and keeps its last day`() {
        // 1 февраля 2027 — понедельник, 28-е — воскресенье
        val monday = ActivityCalendar.monthWeeks(YearMonth(2027, 2), DayOfWeek.MONDAY)
        assertEquals(4, monday.size)
        assertEquals(28, monday.flatten().filterNotNull().size)
        val sunday = ActivityCalendar.monthWeeks(YearMonth(2027, 2), DayOfWeek.SUNDAY)
        assertEquals(5, sunday.size)
        assertEquals(listOf(LocalDate(2027, 2, 28)) + List(6) { null }, sunday.last())
    }

    @Test
    fun `heatmap - last 12 months - current one last - range starts on the first of the oldest`() {
        val months = ActivityCalendar.heatmapMonths(LocalDate(2026, 10, 9))
        assertEquals(12, months.size)
        assertEquals(YearMonth(2025, 11), months.first())
        assertEquals(YearMonth(2026, 10), months.last())
        assertEquals(LocalDate(2025, 11, 1) to LocalDate(2026, 10, 9), ActivityCalendar.heatmapRange(LocalDate(2026, 10, 9)))
        // Через границу года и високосный февраль
        assertEquals(YearMonth(2027, 3), ActivityCalendar.heatmapMonths(LocalDate(2028, 2, 29)).first())
    }

    @Test
    fun `heatmap row - 31 columns - no such day and future days are empty`() {
        val february = ActivityCalendar.heatmapRow(YearMonth(2028, 2), LocalDate(2028, 10, 1))
        assertEquals(31, february.size)
        assertEquals(LocalDate(2028, 2, 29), february[28])
        assertNull(february[29])
        assertNull(february[30])
        val current = ActivityCalendar.heatmapRow(YearMonth(2026, 10), LocalDate(2026, 10, 9))
        assertEquals(LocalDate(2026, 10, 9), current[8])
        assertEquals(9, current.filterNotNull().size)
    }

    @Test
    fun `levels are relative to the longest day - pick falls back to the first`() {
        val days = mapOf(LocalDate(2026, 10, 1) to 4.hours, LocalDate(2026, 10, 2) to 30.minutes)
        assertEquals(mapOf(LocalDate(2026, 10, 1) to 4, LocalDate(2026, 10, 2) to 1), ActivityCalendar.levels(days))

        val list = listOf(activity(1), activity(2))
        assertEquals(2L, ActivityCalendar.pick(list) { it.id == 2L }?.id)
        assertEquals(1L, ActivityCalendar.pick(list) { it.id == 9L }?.id, "deleted - the first")
        assertNull(ActivityCalendar.pick(emptyList<TrackedActivity>()) { true })
    }

    @Test
    fun `weeks - whole weeks - days outside the range are empty`() {
        val weeks = ActivityCalendar.weeks(LocalDate(2026, 10, 8), LocalDate(2026, 10, 20), DayOfWeek.MONDAY)
        assertEquals(3, weeks.size)
        assertEquals(LocalDate(2026, 10, 8), weeks.first()[3])
        assertNull(weeks.first()[2])
        assertEquals(LocalDate(2026, 10, 20), weeks.last()[1])
        assertNull(weeks.last()[2])
    }
}
