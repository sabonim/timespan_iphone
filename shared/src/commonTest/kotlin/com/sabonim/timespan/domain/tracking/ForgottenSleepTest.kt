package com.sabonim.timespan.domain.tracking

import com.sabonim.timespan.core.ui.AppForeground
import com.sabonim.timespan.core.ui.FreedomName
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.feature.tracker.AppOpenController
import com.sabonim.timespan.testing.TestEnvironment
import com.sabonim.timespan.testing.awaitReal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours

/**
 * Забытый сон (SPEC.md, «Граница дня»; решение пользователя 2026-11-24): сон дольше суток — сном
 * остаётся «Норма сна» от начала, остальное становится «Свободой». Время — берлинское, ночь
 * перевода часов (25 октября 2026): норма — прошедшие часы, а не циферблат.
 */
class ForgottenSleepTest {

    private lateinit var env: TestEnvironment
    private var work = 0L
    private var sleep = 0L
    private var freedom = 0L

    @BeforeTest
    fun createEnv() {
        env = TestEnvironment(TimeZone.of("Europe/Berlin"))
    }

    /** Как @Before Android-версии; там setUp был runTest, здесь — начало каждого теста. */
    private suspend fun setUp() {
        val ids = env.activities.createAll(listOf(env.draft("💼"), env.draft("😴", isSleep = true)))
        work = ids[0]
        sleep = ids[1]
        freedom = env.activities.freedom().id
    }

    private fun test(body: suspend TestScope.() -> Unit) = runTest {
        setUp()
        body()
    }

    @AfterTest
    fun tearDown() = env.close()

    /** Легли 24 октября в 23:00 (ночь перевода часов). */
    private suspend fun fellAsleep() {
        env.clock.set(env.at("2026-10-24T23:00"))
        env.tracking.switchTo(sleep)
    }

    private suspend fun rows() = env.sessions().map { Triple(it.activityId, it.startMs, it.endMs) }

    @Test
    fun `switching after three days - sleep keeps the goal - the rest is freedom`() = test {
        fellAsleep()
        env.clock.set(env.at("2026-10-27T09:00"))
        env.tracking.switchTo(work)

        // Норма 7 ч — прошедших: из-за перевода часов на циферблате 05:00
        val woke = env.at("2026-10-24T23:00").plus(7.hours)
        assertEquals(env.at("2026-10-25T05:00"), woke)
        assertEquals(
            listOf(
                Triple(sleep, env.at("2026-10-24T23:00").toEpochMilliseconds(), woke.toEpochMilliseconds()),
                Triple(freedom, woke.toEpochMilliseconds(), env.at("2026-10-27T09:00").toEpochMilliseconds()),
                Triple(work, env.at("2026-10-27T09:00").toEpochMilliseconds(), null),
            ),
            rows(),
        )
    }

    @Test
    fun `running sleep over a day - the goal from settings - freedom goes on with the same id`() = test {
        env.settings.setSleepGoal(8 * 60)
        fellAsleep()
        val sleepId = env.sessions().single().id
        env.clock.set(env.at("2026-10-26T06:00"))
        env.tracking.trimForgottenSleep()

        val woke = env.at("2026-10-24T23:00").plus(8.hours)
        val list = env.sessions()
        assertEquals(
            listOf(Triple(sleep, env.at("2026-10-24T23:00").toEpochMilliseconds(), woke.toEpochMilliseconds()), Triple(freedom, woke.toEpochMilliseconds(), null)),
            rows(),
        )
        // Напоминание в шторке и тишина «до смены» держатся на id идущей сессии
        assertEquals(sleepId, list.last().id)
    }

    @Test
    fun `a day of sleep or less stays sleep`() = test {
        fellAsleep()
        // Ровно сутки прошедшего времени (по циферблату 22:00)
        env.clock.set(env.at("2026-10-24T23:00").plus(TrackingRules.LONGEST_SLEEP))
        env.tracking.trimForgottenSleep()
        env.tracking.switchTo(work)

        assertEquals(listOf(sleep, work), env.sessions().map { it.activityId })
    }

    @Test
    fun `freedom right after the forgotten sleep joins it`() = test {
        fellAsleep()
        env.clock.set(env.at("2026-10-26T20:00"))
        // Из шторки — «Свобода»: сон сначала обрезается, и она уже идёт
        assertEquals(SwitchResult.ALREADY_CURRENT, env.tracking.goFree())

        val woke = env.at("2026-10-25T05:00")
        assertEquals(
            listOf(Triple(sleep, env.at("2026-10-24T23:00").toEpochMilliseconds(), woke.toEpochMilliseconds()), Triple(freedom, woke.toEpochMilliseconds(), null)),
            rows(),
        )
    }

    @Test
    fun `an activity becoming sleep - its long sessions are trimmed too`() = test {
        env.clock.set(env.at("2026-10-24T23:00"))
        env.tracking.switchTo(work)
        env.clock.set(env.at("2026-10-26T09:00"))
        env.tracking.switchTo(sleep)
        env.clock.advance(1.hours)

        env.tracking.setFlags(work, isSleep = true)

        val woke = env.at("2026-10-25T05:00")
        assertEquals(
            listOf(
                Triple(work, env.at("2026-10-24T23:00").toEpochMilliseconds(), woke.toEpochMilliseconds()),
                Triple(freedom, woke.toEpochMilliseconds(), env.at("2026-10-26T09:00").toEpochMilliseconds()),
                Triple(sleep, env.at("2026-10-26T09:00").toEpochMilliseconds(), null),
            ),
            rows(),
        )
    }

    @Test
    fun `a timeline edit that stretches sleep past a day - the tail becomes freedom`() = test {
        fellAsleep()
        env.clock.set(env.at("2026-10-25T21:00"))
        env.tracking.switchTo(work)
        env.clock.set(env.at("2026-10-26T12:00"))
        val sleepId = env.sessions().first().id

        env.tracking.apply(TimelineEdit.MoveEnd(sleepId, env.at("2026-10-26T01:00")))

        val woke = env.at("2026-10-25T05:00")
        assertEquals(
            listOf(
                Triple(sleep, env.at("2026-10-24T23:00").toEpochMilliseconds(), woke.toEpochMilliseconds()),
                Triple(freedom, woke.toEpochMilliseconds(), env.at("2026-10-26T01:00").toEpochMilliseconds()),
                Triple(work, env.at("2026-10-26T01:00").toEpochMilliseconds(), null),
            ),
            rows(),
        )
    }

    @Test
    fun `closed freedom right after a closed forgotten sleep joins it`() = test {
        env.clock.set(env.at("2026-10-24T23:00"))
        env.tracking.switchTo(work)
        env.clock.set(env.at("2026-10-26T09:00"))
        env.tracking.goFree()
        env.clock.set(env.at("2026-10-26T10:00"))
        env.tracking.switchTo(sleep)
        env.clock.advance(1.hours)

        env.tracking.setFlags(work, isSleep = true)

        val woke = env.at("2026-10-25T05:00")
        assertEquals(
            listOf(
                Triple(work, env.at("2026-10-24T23:00").toEpochMilliseconds(), woke.toEpochMilliseconds()),
                Triple(freedom, woke.toEpochMilliseconds(), env.at("2026-10-26T10:00").toEpochMilliseconds()),
                Triple(sleep, env.at("2026-10-26T10:00").toEpochMilliseconds(), null),
            ),
            rows(),
        )
    }

    @Test
    fun `phone clock set back before the end of a long sleep - it is left alone - switching still works`() = test {
        env.clock.set(env.at("2026-10-24T23:00"))
        env.tracking.switchTo(work)
        env.clock.set(env.at("2026-10-26T09:00"))
        env.tracking.switchTo(sleep)
        val before = rows()
        // Часы телефона ушли назад — конец долгой сессии теперь «в будущем»
        env.clock.set(env.at("2026-10-26T08:00"))

        env.tracking.setFlags(work, isSleep = true)
        env.tracking.trimForgottenSleep()

        assertEquals(before, rows())
    }

    @Test
    fun `opening the app trims the running sleep`() = test {
        fellAsleep()
        env.clock.set(env.at("2026-10-26T06:00"))
        val foreground = AppForeground()
        AppOpenController(env.tracking, UserMessages(), foreground, FreedomName(env.activities), env.scope).start()
        foreground.setVisible(true)

        awaitReal { env.sessions.observeCurrent().first { it?.activity?.isFreedom == true } }
        assertEquals(freedom, env.sessions().last().activityId)
        assertNull(env.sessions().last().endMs)
    }
}
