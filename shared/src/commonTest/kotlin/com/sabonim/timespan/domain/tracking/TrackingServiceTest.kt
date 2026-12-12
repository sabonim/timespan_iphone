package com.sabonim.timespan.domain.tracking

import androidx.sqlite.SQLiteException
import com.sabonim.timespan.core.time.epochDay
import com.sabonim.timespan.core.time.minusDays
import com.sabonim.timespan.testing.TestEnvironment
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class TrackingServiceTest {

    private lateinit var env: TestEnvironment
    private var work = 0L
    private var eat = 0L
    private var sleep = 0L

    @BeforeTest
    fun createEnv() {
        env = TestEnvironment()
    }

    /** Как @Before Android-версии; там setUp был runTest, здесь — начало каждого теста. */
    private suspend fun setUp() {
        val ids = env.activities.createAll(listOf(env.draft("💼"), env.draft("🍽️"), env.draft("😴", isSleep = true)))
        work = ids[0]
        eat = ids[1]
        sleep = ids[2]
    }

    private fun test(body: suspend TestScope.() -> Unit) = runTest {
        setUp()
        body()
    }

    @AfterTest
    fun tearDown() = env.close()

    private val tracking get() = env.tracking
    private val clock get() = env.clock

    /**
     * Триггер «одна открытая сессия» (RAISE(ABORT)). На Android это SQLiteConstraintException,
     * у драйвера androidx.sqlite — SQLiteException с текстом триггера.
     */
    private suspend fun assertRefusedByTrigger(block: suspend () -> Unit) {
        val e = assertFailsWith<SQLiteException> { block() }
        assertTrue(e.message.orEmpty().contains("second open session"), "expected the trigger's refusal, got $e")
    }

    @Test
    fun `switching closes previous session exactly where the new one starts`() = test {
        tracking.switchTo(work)
        clock.advance(30.minutes)
        tracking.switchTo(eat)

        val list = env.sessions()
        assertEquals(2, list.size)
        assertEquals(list[1].startMs, list[0].endMs)
        assertNull(list[1].endMs)
    }

    @Test
    fun `tapping the current activity changes nothing`() = test {
        tracking.switchTo(work)
        clock.advance(5.minutes)
        assertEquals(SwitchResult.ALREADY_CURRENT, tracking.switchTo(work))
        assertEquals(1, env.sessions().size)
    }

    @Test
    fun `started ago moves the boundary back`() = test {
        tracking.switchTo(work)
        clock.advance(30.minutes)
        tracking.switchTo(eat, startedAgo = 10.minutes)

        val list = env.sessions()
        assertEquals(clock.millis() - 10.minutes.inWholeMilliseconds, list[1].startMs)
        assertEquals(list[1].startMs, list[0].endMs)
    }

    @Test
    fun `started ago with no open session starts in the past`() = test {
        tracking.switchTo(work, startedAgo = 15.minutes)
        assertEquals(clock.millis() - 15.minutes.inWholeMilliseconds, env.sessions().single().startMs)
    }

    @Test
    fun `started ago before current start replaces the current session`() = test {
        tracking.switchTo(work)
        clock.advance(30.minutes)
        tracking.switchTo(eat)
        clock.advance(3.minutes)
        // «Начал 5 мин назад», а еда идёт только 3 — еда была ошибкой
        tracking.switchTo(sleep, startedAgo = 5.minutes)

        val list = env.sessions()
        assertEquals(listOf(work, sleep), list.map { it.activityId })
        assertEquals(list[1].startMs, list[0].endMs)
    }

    @Test
    fun `replacing a mistaken session resumes the same activity before it`() = test {
        tracking.switchTo(work)
        val workStart = clock.millis()
        clock.advance(30.minutes)
        tracking.switchTo(eat)
        clock.advance(2.minutes)
        // Еда нажата по ошибке: на самом деле работа шла дальше
        tracking.switchTo(work, startedAgo = 5.minutes)

        val single = env.sessions().single()
        assertEquals(work, single.activityId)
        assertEquals(workStart, single.startMs)
        assertNull(single.endMs)
    }

    @Test
    fun `session shorter than ten seconds is dropped as a mis-tap`() = test {
        tracking.switchTo(work)
        clock.advance(20.minutes)
        tracking.switchTo(eat)
        val eatStart = clock.millis()
        clock.advance(9.seconds)
        tracking.switchTo(sleep)

        val list = env.sessions()
        assertEquals(listOf(work, sleep), list.map { it.activityId })
        // Сон начался там, где было ошибочное нажатие
        assertEquals(eatStart, list[1].startMs)
    }

    @Test
    fun `session of exactly ten seconds is kept`() = test {
        tracking.switchTo(work)
        clock.advance(20.minutes)
        tracking.switchTo(eat)
        clock.advance(TrackingRules.MIN_SESSION)
        tracking.switchTo(sleep)
        assertEquals(listOf(work, eat, sleep), env.sessions().map { it.activityId })
    }

    @Test
    fun `mis-tap and back continues the previous activity`() = test {
        tracking.switchTo(work)
        val workStart = clock.millis()
        clock.advance(20.minutes)
        tracking.switchTo(eat)
        clock.advance(3.seconds)
        tracking.switchTo(work)

        val single = env.sessions().single()
        assertEquals(work, single.activityId)
        assertEquals(workStart, single.startMs)
    }

    @Test
    fun `unknown activity throws and leaves the database untouched`() = test {
        tracking.switchTo(work)
        val before = env.sessions()
        clock.advance(1.minutes)
        assertFailsWith<IllegalStateException> { tracking.switchTo(999) }
        assertEquals(before, env.sessions())
    }

    @Test
    fun `switching to an archived activity is allowed`() = test {
        env.activities.setArchived(eat, archived = true)
        tracking.switchTo(eat)
        assertEquals(eat, env.sessions().single().activityId)
    }

    @Test
    fun `archiving the running activity keeps its open session`() = test {
        tracking.switchTo(work)
        env.activities.setArchived(work, archived = true)
        assertNull(env.sessions().single().endMs)
    }

    @Test
    fun `database refuses a second open session on insert`() = test {
        env.execSql("INSERT INTO sessions (activityId, startMs, endMs, zoneId, logicalDay) VALUES ($work, 1, NULL, 'UTC', 0)")
        assertRefusedByTrigger {
            env.execSql("INSERT INTO sessions (activityId, startMs, endMs, zoneId, logicalDay) VALUES ($work, 2, NULL, 'UTC', 0)")
        }
    }

    @Test
    fun `database refuses reopening a session while another is open`() = test {
        env.execSql("INSERT INTO sessions (id, activityId, startMs, endMs, zoneId, logicalDay) VALUES (1, $work, 1, 2, 'UTC', 0)")
        env.execSql("INSERT INTO sessions (id, activityId, startMs, endMs, zoneId, logicalDay) VALUES (2, $eat, 2, NULL, 'UTC', 0)")
        assertRefusedByTrigger {
            env.execSql("UPDATE sessions SET endMs = NULL WHERE id = 1")
        }
    }

    @Test
    fun `reopening is allowed when nothing else is open`() = test {
        env.execSql("INSERT INTO sessions (id, activityId, startMs, endMs, zoneId, logicalDay) VALUES (1, $work, 1, 2, 'UTC', 0)")
        env.execSql("UPDATE sessions SET endMs = NULL WHERE id = 1")
        assertNull(env.sessions().single().endMs)
    }

    @Test
    fun `waking up moves the night sleep into the new day`() = test {
        clock.set(env.at("2026-10-08T22:00"))
        tracking.switchTo(work)
        clock.set(env.at("2026-10-08T23:00"))
        tracking.switchTo(sleep)
        clock.set(env.at("2026-10-09T07:00"))
        tracking.switchTo(eat)

        // Временный день при вставке сна — 8-е; только пересчёт переносит его в 9-е
        val days = env.sessions().map { epochDay(it.logicalDay) }
        assertEquals(listOf(LocalDate(2026, 10, 8), LocalDate(2026, 10, 9), LocalDate(2026, 10, 9)), days)
    }

    @Test
    fun `activity after midnight stays in the previous day`() = test {
        clock.set(env.at("2026-10-08T23:30"))
        tracking.switchTo(work)
        clock.set(env.at("2026-10-09T01:00"))
        tracking.switchTo(eat)

        // Временный день при вставке — 9-е; пересчёт по запасному часу 04:00 возвращает в 8-е
        assertEquals(LocalDate(2026, 10, 8), epochDay(env.sessions()[1].logicalDay))
    }

    @Test
    fun `recompute all days applies a new fallback hour to old history`() = test {
        clock.set(env.at("2026-10-01T03:00"))
        tracking.switchTo(work)
        clock.set(env.at("2026-10-01T05:00"))
        tracking.switchTo(eat)
        clock.set(env.at("2026-10-08T12:00"))
        tracking.switchTo(sleep)
        val oct1 = LocalDate(2026, 10, 1)
        assertEquals(oct1.minusDays(1), epochDay(env.sessions()[0].logicalDay))
        assertEquals(oct1, epochDay(env.sessions()[1].logicalDay))

        env.settings.setDayFallbackHour(6)
        tracking.recomputeAllDays()

        // Неделя назад — за пределами обычного окна пересчёта: обе сессии сдвинулись во 30.09
        val days = env.sessions().map { epochDay(it.logicalDay) }
        assertEquals(oct1.minusDays(1), days[0])
        assertEquals(oct1.minusDays(1), days[1])
    }

    @Test
    fun `session remembers the time zone at the moment it started`() = test {
        tracking.switchTo(work)
        clock.zoneOverride = TimeZone.of("Asia/Tokyo")
        clock.advance(1.hours)
        tracking.switchTo(eat)
        assertEquals(listOf("Europe/Moscow", "Asia/Tokyo"), env.sessions().map { it.zoneId })
    }

    @Test
    fun `go free switches to the freedom activity`() = test {
        tracking.switchTo(work)
        clock.advance(1.minutes)
        tracking.goFree()
        assertEquals(env.activities.freedom().id, env.sessions().last().activityId)
    }

    @Test
    fun `new day rules - history recounted once at start - not again`() = test {
        // Дни записаны по старому правилу (неверно): после обновления пересчитываются один раз
        env.execSql("INSERT INTO sessions (id, activityId, startMs, endMs, zoneId, logicalDay) VALUES (1, $work, 1000, 2000, 'UTC', 99)")
        env.execSql("INSERT INTO sessions (id, activityId, startMs, endMs, zoneId, logicalDay) VALUES (2, $eat, 2000, NULL, 'UTC', 99)")
        env.tracking.recomputeIfRulesChanged()
        assertEquals(listOf(-1L, -1L), env.sessions().map { it.logicalDay }) // 1 января 1970, 00:00 − 4 часа
        env.execSql("UPDATE sessions SET logicalDay = 77")
        env.tracking.recomputeIfRulesChanged()
        assertEquals(listOf(77L, 77L), env.sessions().map { it.logicalDay }, "already recounted for these rules")
    }
}
