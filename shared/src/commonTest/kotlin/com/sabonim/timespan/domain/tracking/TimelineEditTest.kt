package com.sabonim.timespan.domain.tracking

import com.sabonim.timespan.core.time.toEpochDay
import com.sabonim.timespan.core.time.toTime
import com.sabonim.timespan.data.db.entity.SessionEntity
import com.sabonim.timespan.domain.model.DoNotDisturb
import com.sabonim.timespan.testing.TestEnvironment
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Правка ленты дня через TrackingService на настоящей БД. После каждой правки —
 * инвариант: сессии встык, без дыр и наложений, идущая — одна и последняя.
 */
class TimelineEditTest {

    private lateinit var env: TestEnvironment
    private var work = 0L
    private var eat = 0L
    private var read = 0L

    @BeforeTest
    fun createEnv() {
        env = TestEnvironment(TimeZone.of("Europe/Berlin"))
    }

    /** Как @Before Android-версии; там setUp был runTest, здесь — начало каждого теста. */
    private suspend fun setUp() {
        val ids = env.activities.createAll(listOf(env.draft("💼"), env.draft("🍽️"), env.draft("📚")))
        work = ids[0]
        eat = ids[1]
        read = ids[2]
        // 09:00 работа · 10:00 еда · 10:30 чтение · 11:00 работа (идёт), сейчас 12:00
        switchAt("2026-10-08T09:00", work)
        switchAt("2026-10-08T10:00", eat)
        switchAt("2026-10-08T10:30", read)
        switchAt("2026-10-08T11:00", work)
        env.clock.set(env.at("2026-10-08T12:00"))
    }

    private fun test(body: suspend TestScope.() -> Unit) = runTest {
        setUp()
        body()
    }

    @AfterTest
    fun tearDown() = env.close()

    private suspend fun switchAt(local: String, activityId: Long) {
        env.clock.set(env.at(local))
        env.tracking.switchTo(activityId)
    }

    private fun t(local: String) = env.at("2026-10-08T$local")

    /** «💼 09:00–10:00» — чтобы сравнивать ленту целиком и видеть разницу в сообщении. */
    private suspend fun timeline(): List<String> {
        val names = mapOf(work to "💼", eat to "🍽️", read to "📚")
        val rows = env.sessions()
        assertInvariant(rows)
        return rows.map { s ->
            val from = Instant.fromEpochMilliseconds(s.startMs).toTime(env.zone)
            val to = s.endMs?.let { Instant.fromEpochMilliseconds(it).toTime(env.zone).toString() } ?: "…"
            "${names[s.activityId]} $from–$to"
        }
    }

    private fun assertInvariant(rows: List<SessionEntity>) {
        rows.zipWithNext().forEach { (a, b) -> assertEquals(a.endMs, b.startMs, "gap or overlap after ${a.id}") }
        assertEquals(1, rows.count { it.endMs == null }, "exactly one running session")
        assertNull(rows.last().endMs, "running session is the last")
        rows.zipWithNext().forEach { (a, b) -> assertTrue(a.activityId != b.activityId, "same activity twice in a row") }
    }

    private suspend fun idOf(local: String): Long = env.sessions().first { it.startMs == t(local).toEpochMilliseconds() }.id

    private suspend fun expectRejected(reason: TimelineEditException.Reason, edit: TimelineEdit) {
        val error = runCatching { env.tracking.apply(edit) }.exceptionOrNull()
        assertEquals(reason, (error as? TimelineEditException)?.reason)
    }

    @Test
    fun `changing an activity merges it with the same neighbours`() = test {
        env.tracking.apply(TimelineEdit.ChangeActivity(idOf("10:00"), read))
        assertEquals(listOf("💼 09:00–10:00", "📚 10:00–11:00", "💼 11:00–…"), timeline())
    }

    @Test
    fun `changing the running activity keeps it running`() = test {
        env.tracking.apply(TimelineEdit.ChangeActivity(idOf("11:00"), eat))
        assertEquals(listOf("💼 09:00–10:00", "🍽️ 10:00–10:30", "📚 10:30–11:00", "🍽️ 11:00–…"), timeline())
    }

    @Test
    fun `earlier start trims the previous activity`() = test {
        env.tracking.apply(TimelineEdit.MoveStart(idOf("10:30"), t("10:15")))
        assertEquals(listOf("💼 09:00–10:00", "🍽️ 10:00–10:15", "📚 10:15–11:00", "💼 11:00–…"), timeline())
    }

    @Test
    fun `covering a whole activity asks first and writes nothing until confirmed`() = test {
        val before = timeline()
        val edit = TimelineEdit.MoveStart(idOf("10:30"), t("09:30"))
        val outcome = env.tracking.apply(edit) as EditOutcome.NeedsConfirm
        assertEquals(listOf(eat), outcome.removed.map { it.activity.id })
        assertEquals(before, timeline())

        assertEquals(EditOutcome.Applied, env.tracking.apply(edit, outcome.removed.map { it.session.id }.toSet()))
        assertEquals(listOf("💼 09:00–09:30", "📚 09:30–11:00", "💼 11:00–…"), timeline())
    }

    @Test
    fun `a confirmation for an older picture of the day asks again`() = test {
        val edit = TimelineEdit.MoveStart(idOf("10:30"), t("09:30"))
        val first = env.tracking.apply(edit) as EditOutcome.NeedsConfirm
        // Пока окно было открыто, в накрываемый отрезок вставили ещё одно дело
        env.tracking.apply(TimelineEdit.InsertInside(idOf("09:00"), read, t("09:40"), t("09:50")))

        val second = env.tracking.apply(edit, first.removed.map { it.session.id }.toSet())
        assertTrue(second is EditOutcome.NeedsConfirm, "must ask again, got $second")
    }

    @Test
    fun `nothing changes - nothing is written and nothing fails`() = test {
        val before = timeline()
        assertEquals(EditOutcome.Unchanged, env.tracking.apply(TimelineEdit.MoveStart(idOf("10:30"), t("10:30"))))
        assertEquals(EditOutcome.Unchanged, env.tracking.apply(TimelineEdit.MoveEnd(idOf("10:30"), t("11:00"))))
        assertEquals(EditOutcome.Unchanged, env.tracking.apply(TimelineEdit.ChangeActivity(idOf("10:30"), read)))
        assertEquals(before, timeline())
    }

    @Test
    fun `changing an activity applies at once - it is not reported as removed`() = test {
        assertEquals(EditOutcome.Applied, env.tracking.apply(TimelineEdit.ChangeActivity(idOf("10:00"), work)))
    }

    @Test
    fun `later start gives the time to the previous activity`() = test {
        env.tracking.apply(TimelineEdit.MoveStart(idOf("10:30"), t("10:45")))
        assertEquals(listOf("💼 09:00–10:00", "🍽️ 10:00–10:45", "📚 10:45–11:00", "💼 11:00–…"), timeline())
    }

    @Test
    fun `the very first start cannot move later - nothing would fill the time`() = test {
        expectRejected(TimelineEditException.Reason.NO_PREVIOUS, TimelineEdit.MoveStart(idOf("09:00"), t("09:20")))
    }

    @Test
    fun `later end eats into the running activity - which stays running with its id`() = test {
        val runningId = idOf("11:00")
        env.tracking.apply(TimelineEdit.MoveEnd(idOf("10:30"), t("11:20")))
        assertEquals(listOf("💼 09:00–10:00", "🍽️ 10:00–10:30", "📚 10:30–11:20", "💼 11:20–…"), timeline())
        assertEquals(runningId, env.sessions().last().id)
    }

    @Test
    fun `later end across several activities lists the covered one`() = test {
        val runningId = idOf("11:00")
        val edit = TimelineEdit.MoveEnd(idOf("10:00"), t("11:30"))
        val ask = env.tracking.apply(edit) as EditOutcome.NeedsConfirm
        assertEquals(listOf(read), ask.removed.map { it.activity.id })
        env.tracking.apply(edit, ask.removed.map { it.session.id }.toSet())
        assertEquals(listOf("💼 09:00–10:00", "🍽️ 10:00–11:30", "💼 11:30–…"), timeline())
        assertEquals(runningId, env.sessions().last().id)
    }

    @Test
    fun `editing the running activity keeps its id - quiet until switch survives`() = test {
        val runningId = idOf("11:00")
        env.notificationState.setDoNotDisturb(DoNotDisturb.UntilSwitch(runningId))
        env.tracking.apply(TimelineEdit.InsertInside(runningId, read, t("11:10"), t("11:20")))
        env.tracking.apply(TimelineEdit.ChangeActivity(env.sessions().last().id, eat))

        assertEquals(runningId, env.sessions().last().id)
        val dnd = env.notificationState.currentReminderState().doNotDisturb
        assertTrue(checkNotNull(dnd).isActive(env.sessions().last().id, env.clock.instant()))
    }

    @Test
    fun `an activity left with a few seconds disappears - and is listed first`() = test {
        // Чтение 10:30–11:00; новое начало — за 5 секунд до его конца: от чтения ничего не осталось бы
        val edit = TimelineEdit.MoveStart(idOf("11:00"), t("10:30") + 5.seconds)
        val ask = env.tracking.apply(edit) as EditOutcome.NeedsConfirm
        assertEquals(listOf(read), ask.removed.map { it.activity.id })
        env.tracking.apply(edit, ask.removed.map { it.session.id }.toSet())
        assertEquals(listOf("💼 09:00–10:00", "🍽️ 10:00–10:30", "💼 10:30–…"), timeline())
    }

    @Test
    fun `chosen activity deleted meanwhile is a plain reason - not a failure`() = test {
        expectRejected(TimelineEditException.Reason.GONE, TimelineEdit.ChangeActivity(idOf("10:00"), 9_999))
        expectRejected(TimelineEditException.Reason.GONE, TimelineEdit.MoveStart(9_999, t("10:00")))
    }

    @Test
    fun `earlier end gives the time to the next activity`() = test {
        env.tracking.apply(TimelineEdit.MoveEnd(idOf("10:00"), t("10:20")))
        assertEquals(listOf("💼 09:00–10:00", "🍽️ 10:00–10:20", "📚 10:20–11:00", "💼 11:00–…"), timeline())
    }

    @Test
    fun `running activity has no end to move`() = test {
        expectRejected(TimelineEditException.Reason.RUNNING, TimelineEdit.MoveEnd(idOf("11:00"), t("11:30")))
    }

    @Test
    fun `inserting a missed activity splits the one it is inside`() = test {
        val workId = idOf("09:00")
        env.tracking.apply(TimelineEdit.InsertInside(workId, eat, t("09:20"), t("09:40")))
        assertEquals(listOf("💼 09:00–09:20", "🍽️ 09:20–09:40", "💼 09:40–10:00", "🍽️ 10:00–10:30", "📚 10:30–11:00", "💼 11:00–…"), timeline())
        // Первая часть — та же сессия (её id не меняется)
        assertEquals(workId, idOf("09:00"))
    }

    @Test
    fun `insert reaching almost now takes over the running activity`() = test {
        // До «сейчас» осталось бы 5 секунд работы — случайный хвост, его забирает вставленное дело
        env.clock.set(t("11:30") + 5.seconds)
        env.tracking.apply(TimelineEdit.InsertInside(idOf("11:00"), read, t("11:10"), t("11:30")))
        assertEquals(listOf("💼 09:00–10:00", "🍽️ 10:00–10:30", "📚 10:30–11:00", "💼 11:00–11:10", "📚 11:10–…"), timeline())
    }

    @Test
    fun `insert outside the activity and future times are rejected`() = test {
        expectRejected(TimelineEditException.Reason.OUTSIDE_SESSION, TimelineEdit.InsertInside(idOf("10:00"), read, t("09:50"), t("10:10")))
        expectRejected(TimelineEditException.Reason.IN_FUTURE, TimelineEdit.MoveEnd(idOf("10:30"), t("12:30")))
        expectRejected(TimelineEditException.Reason.EMPTY, TimelineEdit.MoveEnd(idOf("10:30"), t("10:30")))
    }

    @Test
    fun `logical days are recomputed after an edit across midnight`() = test {
        // Работа растягивается на «вчера»: её начало теперь 23:30 7 октября
        env.tracking.apply(TimelineEdit.MoveStart(idOf("09:00"), env.at("2026-10-07T23:30")))
        val first = env.sessions().first()
        assertEquals(env.at("2026-10-07T23:30").toEpochMilliseconds(), first.startMs)
        // Работа с 23:30 до 09:00 — не сон: день по запасной границе 04:00 → 7 октября
        assertEquals(LocalDate.parse("2026-10-07").toEpochDay(), first.logicalDay)
    }

    @Test
    fun `edit across the autumn clock change keeps real durations`() = test {
        // 25 октября в 03:00 часы переводят назад: 01:00–04:00 по циферблату — это 4 часа
        env.clock.set(env.at("2026-10-25T01:00"))
        env.tracking.switchTo(eat)
        env.clock.set(env.at("2026-10-25T05:00"))
        env.tracking.switchTo(read)
        env.clock.set(env.at("2026-10-25T06:00"))
        val eatId = env.sessions().first { it.startMs == env.at("2026-10-25T01:00").toEpochMilliseconds() }.id

        env.tracking.apply(TimelineEdit.MoveEnd(eatId, env.at("2026-10-25T04:00")))
        val eatRow = env.sessions().first { it.id == eatId }
        assertEquals(4.hours, (checkNotNull(eatRow.endMs) - eatRow.startMs).milliseconds)
        assertInvariant(env.sessions())
    }
}
