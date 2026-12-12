package com.sabonim.timespan.domain.praise

import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.model.ActivityKind
import com.sabonim.timespan.domain.model.CurrentSession
import com.sabonim.timespan.domain.model.Session
import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.domain.stats.Streak
import com.sabonim.timespan.domain.tracking.DayChange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** Когда хвалить: сон не короче нормы из настроек, начало дела с «Поддержкой». */
class PraiseRulesTest {

    private val zone = TimeZone.of("Europe/Berlin")

    private fun at(local: String): Instant = LocalDateTime.parse(local).toInstant(zone)

    private fun activity(id: Long, sleep: Boolean = false, support: Boolean = false) = TrackedActivity(
        id = id,
        name = "a$id",
        icon = ActivityIcon.Emoji("😴"),
        colorKey = "indigo",
        sortOrder = 0,
        kind = ActivityKind.NORMAL,
        isSleep = sleep,
        needsSupport = support,
        tracksStreak = false,
        isArchived = false,
    )

    private val sleep = activity(1, sleep = true)

    /** Норма сна по умолчанию (AppSettings.DEFAULT_SLEEP_GOAL). */
    private val SEVEN = 7.hours
    private val work = activity(2, support = true)
    private val walk = activity(3)

    private fun since(activity: TrackedActivity, from: String) =
        CurrentSession(Session(9, activity.id, at(from), null, zone, LocalDate.parse(from.take(10))), activity)

    private fun days(before: String, after: String) = DayChange(LocalDate.parse(before), LocalDate.parse(after))

    @Test
    fun `going to sleep - good night - but not when switching from one sleep to another`() {
        assertEquals(listOf(Praise.GoodNight(sleep)), PraiseRules.afterSwitch(since(walk, "2026-10-24T20:00"), sleep, at("2026-10-24T23:30"), SEVEN))
        assertEquals(listOf(Praise.GoodNight(sleep)), PraiseRules.afterSwitch(null, sleep, at("2026-10-24T23:30"), SEVEN))
        val nap = activity(4, sleep = true)
        assertTrue(PraiseRules.afterSwitch(since(sleep, "2026-10-24T23:30"), nap, at("2026-10-25T01:00"), SEVEN).isEmpty())
    }

    @Test
    fun `woke up after a long sleep - praise for the sleep first - then the wish`() {
        // Ночь перевода часов: 23:30–06:00 по циферблату — на деле 7,5 часа; итог — за субботу
        val praise = PraiseRules.afterSwitch(since(sleep, "2026-10-24T23:30"), work, at("2026-10-25T06:00"), SEVEN, days("2026-10-24", "2026-10-25"))
        val slept = Praise.Slept(sleep, 450.minutes, wellRested = true, summaryDay = LocalDate.parse("2026-10-24"))
        assertEquals(listOf(slept, Praise.Support(work, at("2026-10-25T06:00").epochSeconds)), praise)
    }

    @Test
    fun `sleep up to a day is praised - longer is a forgotten switch - no praise and no old day`() {
        // Ровно сутки (ночь перевода часов: по циферблату 23:30–22:30) — ещё сон
        val day = PraiseRules.afterSwitch(since(sleep, "2026-10-24T23:30"), walk, at("2026-10-25T22:30"), SEVEN, days("2026-10-24", "2026-10-25"))
        assertEquals(listOf(Praise.Slept(sleep, 24.hours, wellRested = true, summaryDay = LocalDate.parse("2026-10-24"))), day)
        // На минуту дольше суток — забыли переключить
        assertTrue(PraiseRules.afterSwitch(since(sleep, "2026-10-24T23:30"), walk, at("2026-10-25T22:31"), SEVEN, days("2026-10-24", "2026-10-25")).isEmpty())
        // Пожелание к новому делу остаётся
        val wish = PraiseRules.afterSwitch(since(sleep, "2026-10-24T23:30"), work, at("2026-10-27T09:00"), SEVEN, days("2026-10-24", "2026-10-27"))
        assertEquals(listOf(Praise.Support(work, at("2026-10-27T09:00").epochSeconds)), wish)
    }

    @Test
    fun `a short sleep that began a new day - good morning and the day it closed`() {
        val praise = PraiseRules.afterSwitch(since(sleep, "2026-10-09T00:30"), walk, at("2026-10-09T05:00"), SEVEN, days("2026-10-08", "2026-10-09"))
        assertEquals(listOf(Praise.Slept(sleep, 270.minutes, wellRested = false, summaryDay = LocalDate.parse("2026-10-08"))), praise)
    }

    @Test
    fun `no new day - no window - whatever the calendar says`() {
        // Вечерняя дрёма 19–20, проснулись до полуночи, дневной сон 3,5 часа, второй сон той же ночи
        assertTrue(PraiseRules.afterSwitch(since(sleep, "2026-10-08T19:00"), walk, at("2026-10-08T20:00"), SEVEN, days("2026-10-08", "2026-10-08")).isEmpty())
        assertTrue(PraiseRules.afterSwitch(since(sleep, "2026-10-08T22:00"), walk, at("2026-10-08T23:30"), SEVEN, days("2026-10-08", "2026-10-08")).isEmpty())
        assertTrue(PraiseRules.afterSwitch(since(sleep, "2026-10-08T14:00"), walk, at("2026-10-08T17:30"), SEVEN, days("2026-10-08", "2026-10-08")).isEmpty())
        assertTrue(PraiseRules.afterSwitch(since(sleep, "2026-10-09T00:45"), walk, at("2026-10-09T05:00"), SEVEN, days("2026-10-09", "2026-10-09")).isEmpty())
        // Случайное нажатие «Сна» — сессия стёрта, дней нет
        assertTrue(PraiseRules.afterSwitch(since(sleep, "2026-10-08T22:00"), walk, at("2026-10-08T22:00:05"), SEVEN, null).isEmpty())
    }

    @Test
    fun `an ordinary activity - sleep to sleep - nothing`() {
        assertTrue(PraiseRules.afterSwitch(since(walk, "2026-10-08T00:30"), walk, at("2026-10-08T09:00"), SEVEN).isEmpty())
        assertTrue(PraiseRules.afterSwitch(since(sleep, "2026-10-07T22:00"), activity(4, sleep = true), at("2026-10-08T07:00"), SEVEN).isEmpty())
    }

    @Test
    fun `seven hours is well rested even without a new day - without a table`() {
        val praise = PraiseRules.afterSwitch(since(sleep, "2026-10-08T07:00"), walk, at("2026-10-08T14:00"), SEVEN, days("2026-10-08", "2026-10-08")).single() as Praise.Slept
        assertTrue(praise.wellRested)
        assertEquals(null, praise.summaryDay)
    }

    @Test
    fun `well rested is measured against the sleep goal from settings`() {
        // 7,5 часа (ночь перевода часов): норма 8 — не выспались, но день новый — «С добрым утром»
        val woke = since(sleep, "2026-10-24T23:30")
        val eight = PraiseRules.afterSwitch(woke, walk, at("2026-10-25T06:00"), 8.hours, days("2026-10-24", "2026-10-25"))
        assertEquals(false, (eight.single() as Praise.Slept).wellRested)
        // Без нового дня окно было только за норму: 6 часов днём при норме 6 — выспались, при 7 — ничего
        val nap = since(sleep, "2026-10-08T08:00")
        assertTrue((PraiseRules.afterSwitch(nap, walk, at("2026-10-08T14:00"), 6.hours, days("2026-10-08", "2026-10-08")).single() as Praise.Slept).wellRested)
        assertTrue(PraiseRules.afterSwitch(nap, walk, at("2026-10-08T14:00"), SEVEN, days("2026-10-08", "2026-10-08")).isEmpty())
    }

    @Test
    fun `a round streak day - after the sleep praise and before the wish`() {
        // Сегодня ещё не засчитан: шесть дней позади — сегодня седьмой
        val streak = Streak(current = 6, since = LocalDate.parse("2026-10-19"), todayCounted = false, record = 31, recordFrom = null, recordTo = null)
        val woke = PraiseRules.afterSwitch(since(sleep, "2026-10-24T23:30"), work, at("2026-10-25T06:00"), SEVEN, days("2026-10-24", "2026-10-25"), streak)
        assertEquals(listOf(Praise.Slept::class, Praise.StreakDay::class, Praise.Support::class), woke.map { it::class })
        assertEquals(Praise.StreakDay(work, ordinal = 7, record = 31), woke[1])
        assertEquals(listOf(Praise.StreakDay(walk, 7, 31)), PraiseRules.afterSwitch(since(work, "2026-10-25T06:00"), walk, at("2026-10-25T09:00"), SEVEN, streakDay = streak))
    }

    @Test
    fun `every phrase meets every quote`() {
        // 6 фраз и 26 цитат — общий делитель 2: брать оба номера остатком от одного seed — выпадет только половина пар
        val pairs = (0L until 6L * 26).map { PraiseRules.pick(it + 1_760_000_000L, 6, 26) }.toSet()
        assertEquals(6 * 26, pairs.size)
        assertTrue(pairs.all { it.phrase in 0 until 6 && it.quote in 0 until 26 })
    }

    @Test
    fun quoteSplitsAuthorFromLastLine() {
        // Перенос внутри цитаты не должен забрать её конец в автора
        val q = PraiseRules.quote("«Первая строка\nвторая строка»\n— Оливер Голдсмит")
        assertEquals("«Первая строка\nвторая строка»", q.text)
        assertEquals("— Оливер Голдсмит", q.author)
    }

    @Test
    fun quoteWithoutAuthorLineHasNoAuthor() {
        val q = PraiseRules.quote("«Без автора»")
        assertEquals("«Без автора»", q.text)
        assertEquals(null, q.author)
    }
}
