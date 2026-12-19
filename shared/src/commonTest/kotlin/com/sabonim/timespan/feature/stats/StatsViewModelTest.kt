package com.sabonim.timespan.feature.stats

import androidx.lifecycle.SavedStateHandle
import com.sabonim.timespan.core.time.minusDays
import com.sabonim.timespan.core.time.toEpochDay
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.domain.stats.DayTimeline
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.edit_rejected_gone
import com.sabonim.timespan.resources.edit_rejected_outside
import com.sabonim.timespan.testing.MainDispatcher
import com.sabonim.timespan.testing.TestEnvironment
import com.sabonim.timespan.testing.awaitReal
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** Статистика: дни, лента, «назад» внутри неё, правка ленты — как в Android-версии (сверено на коммите `da6a4d5`). */
@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModelTest {

    private val main = MainDispatcher()
    private val messages = UserMessages()

    private lateinit var env: TestEnvironment
    private var work = 0L
    private var sleep = 0L

    @BeforeTest
    fun setUp() {
        main.start()
        env = main.closing(TestEnvironment(TimeZone.of("Europe/Berlin")))
    }

    @AfterTest
    fun tearDown() = main.finish()

    private fun vm(saved: SavedStateHandle = SavedStateHandle()) =
        main.keep(StatsViewModel(saved, env.stats, env.activities, env.tracking, messages, env.settings, env.clock))

    /** Три дня истории: 6, 7 и 8 октября (по дню на сессию работы, ночью — сон). */
    private suspend fun threeDays() {
        val ids = env.activities.createAll(listOf(env.draft("💼"), env.draft("😴", isSleep = true)))
        work = ids[0]
        sleep = ids[1]
        for (day in listOf("2026-10-06", "2026-10-07", "2026-10-08")) {
            env.clock.set(env.at("${day}T00:30"))
            env.tracking.switchTo(sleep)
            env.clock.set(env.at("${day}T08:00"))
            env.tracking.switchTo(work)
        }
        env.clock.set(env.at("2026-10-08T12:00"))
    }

    @Test
    fun `day tab follows today and walks back and forth`() = runTest {
        threeDays()
        val vm = vm()
        backgroundScope.launch { vm.day.collect {} }
        val today = LocalDate.parse("2026-10-08")
        assertEquals(today, awaitReal { vm.day.first { it.day != null } }.day)

        vm.previousDay()
        assertEquals(today.minusDays(1), awaitReal { vm.day.first { it.day == today.minusDays(1) } }.day)
        assertTrue(vm.day.value.canGoForward)

        vm.nextDay()
        val back = awaitReal { vm.day.first { it.day == today } }
        assertFalse(back.canGoForward)
    }

    @Test
    fun `sleep forgotten for days - today is the calendar date and the day holds only sleep`() = runTest {
        threeDays()
        // Легли 8 октября в 23:00 и забыли переключить до 12 октября
        env.clock.set(env.at("2026-10-08T23:00"))
        env.tracking.switchTo(sleep)
        env.clock.set(env.at("2026-10-12T15:00"))
        val vm = vm()
        backgroundScope.launch { vm.day.collect {} }
        val today = LocalDate.parse("2026-10-12")
        val day = awaitReal { vm.day.first { it.day == today } }
        val piece = day.entries.single()
        assertEquals(sleep, piece.activity.id)
        assertEquals(env.at("2026-10-12T04:00"), piece.from)
        assertEquals(null, piece.to)

        // 10 октября — целые сутки сна, с 4:00 до 4:00
        vm.openDay(LocalDate.parse("2026-10-10"))
        val middle = awaitReal { vm.day.first { it.day == LocalDate.parse("2026-10-10") } }.entries.single()
        assertEquals(env.at("2026-10-10T04:00"), middle.from)
        assertEquals(env.at("2026-10-11T04:00"), middle.to)
    }

    @Test
    fun `opening a day from the list of days switches to the day`() = runTest {
        threeDays()
        val vm = vm()
        backgroundScope.launch { vm.day.collect {} }
        backgroundScope.launch { vm.today.collect {} }
        awaitReal { vm.today.first { it != null } }
        vm.selectGeneralView(GeneralView.ALL_DAYS)

        vm.openDay(LocalDate.parse("2026-10-06"))
        assertEquals(GeneralView.DAY, vm.generalView.value)
        assertEquals(LocalDate.parse("2026-10-06"), awaitReal { vm.day.first { it.day == LocalDate.parse("2026-10-06") } }.day)
    }

    @Test
    fun `feed groups sessions by logical day - newest first`() = runTest {
        threeDays()
        val vm = vm()
        backgroundScope.launch { vm.feed.collect {} }
        val feed = awaitReal { vm.feed.first { it.days.size == 3 } }
        assertEquals(
            listOf("2026-10-08", "2026-10-07", "2026-10-06").map { LocalDate.parse(it) },
            feed.days.map { it.day },
        )
        assertFalse(feed.canLoadMore)
    }

    @Test
    fun `timeline finds a session by time - even one that started days before its logical day`() = runTest {
        work = env.activities.createAll(listOf(env.draft("💼"))).single()
        env.clock.set(env.at("2026-10-06T08:00"))
        env.tracking.switchTo(work)
        env.clock.set(env.at("2026-10-09T12:00"))
        val vm = vm()
        val day = LocalDate.parse("2026-10-09")
        val found = awaitReal { vm.observeTimeline(day, day).first { it != null } }.orEmpty()
        assertEquals(listOf(work), found.map { it.activity.id })
    }

    @Test
    fun `timeline - a session recorded far west is still found - old ones are not`() = runTest {
        val ids = env.activities.createAll(listOf(env.draft("💼"), env.draft("🚶"), env.draft("🛋")))
        work = ids[0]
        val walk = ids[1]
        val rest = ids[2]
        // Прогулка 1–2 октября — окну 9-го не нужна
        env.clock.set(env.at("2026-10-01T08:00"))
        env.tracking.switchTo(walk)
        env.clock.set(env.at("2026-10-02T08:00"))
        env.tracking.switchTo(rest)
        // В Лос-Анджелесе 9-го 20:00–22:00 — в поясе телефона это уже 10-е
        val la = TimeZone.of("America/Los_Angeles")
        env.clock.zoneOverride = la
        env.clock.set(LocalDateTime.parse("2026-10-09T20:00").toInstant(la))
        env.tracking.switchTo(work)
        env.clock.set(LocalDateTime.parse("2026-10-09T22:00").toInstant(la))
        env.tracking.switchTo(rest)
        env.clock.zoneOverride = null
        env.clock.set(env.at("2026-10-11T12:00"))

        val vm = vm()
        val day = LocalDate.parse("2026-10-09")
        val found = awaitReal { vm.observeTimeline(day, day).first { it != null } }.orEmpty()
        assertEquals(setOf(rest, work), found.map { it.activity.id }.toSet())
        val atWork = DayTimeline.pieces(found, day, day, env.clock.instant())[day].orEmpty().single { it.activity.id == work }
        assertEquals(20 / 24f, atWork.from, 0.0005f)
        assertEquals(22 / 24f, atWork.to, 0.0005f)
    }

    @Test
    fun `chosen activity and its view survive process death`() = runTest {
        val saved = SavedStateHandle()
        val first = vm(saved)
        first.selectActivity(42)
        first.selectActivityView(ActivityView.YEAR)

        val restored = vm(saved)
        assertEquals(42L, restored.selectedActivity.value)
        assertEquals(ActivityView.YEAR, restored.activityView.value)
    }

    @Test
    fun `opening a day from another section returns to the general one`() = runTest {
        threeDays()
        val vm = vm()
        backgroundScope.launch { vm.day.collect {} }
        backgroundScope.launch { vm.today.collect {} }
        awaitReal { vm.today.first { it != null } }
        vm.selectSection(StatsSection.SLEEP)
        vm.selectGeneralView(GeneralView.MONTH)

        vm.openDay(LocalDate.parse("2026-10-07"))
        assertEquals(StatsSection.GENERAL, vm.section.value)
        assertEquals(GeneralView.DAY, vm.generalView.value)
    }

    @Test
    fun `back returns step by step to where the day and the activity were opened from - even after process death`() = runTest {
        threeDays()
        val saved = SavedStateHandle()
        val first = vm(saved)
        first.selectGeneralView(GeneralView.WEEK)
        first.openActivity(7)
        first.selectActivityView(ActivityView.MONTH)
        first.openDay(LocalDate.parse("2026-10-07"))
        assertEquals(GeneralView.DAY, first.generalView.value)

        val vm = vm(saved)
        assertTrue(vm.canGoBack.value)
        assertTrue(vm.goBack())
        assertEquals(StatsSection.ACTIVITY, vm.section.value)
        assertEquals(ActivityView.MONTH, vm.activityView.value)
        assertEquals(7L, vm.selectedActivity.value)
        assertTrue(vm.goBack())
        assertEquals(StatsSection.GENERAL, vm.section.value)
        assertEquals(GeneralView.WEEK, vm.generalView.value)
        assertFalse(vm.goBack())
        assertFalse(vm.canGoBack.value)
    }

    @Test
    fun `choosing a section in the menu forgets the way back`() = runTest {
        val vm = vm()
        vm.selectGeneralView(GeneralView.MONTH)
        vm.openDay(LocalDate.parse("2026-10-07"))
        vm.selectSection(StatsSection.SLEEP)

        assertFalse(vm.goBack())
        assertEquals(StatsSection.SLEEP, vm.section.value)
    }

    @Test
    fun `choosing a view in the second menu row forgets the way back too`() = runTest {
        val vm = vm()
        vm.selectGeneralView(GeneralView.MONTH)
        vm.openDay(LocalDate.parse("2026-10-07"))
        vm.selectGeneralView(GeneralView.WEEK)

        assertFalse(vm.goBack())
        assertEquals(GeneralView.WEEK, vm.generalView.value)
    }

    @Test
    fun `chosen day and menu survive process death`() = runTest {
        threeDays()
        val saved = SavedStateHandle()
        val first = vm(saved)
        backgroundScope.launch { first.day.collect {} }
        backgroundScope.launch { first.today.collect {} }
        awaitReal { first.today.first { it != null } }
        first.openDay(LocalDate.parse("2026-10-07"))
        first.selectGeneralView(GeneralView.MONTH)
        first.selectSection(StatsSection.ACTIVITY)

        val restored = vm(saved)
        backgroundScope.launch { restored.day.collect {} }
        assertEquals(StatsSection.ACTIVITY, restored.section.value)
        assertEquals(GeneralView.MONTH, restored.generalView.value)
        assertEquals(LocalDate.parse("2026-10-07"), awaitReal { restored.day.first { it.day != null } }.day)
    }

    @Test
    fun `a menu saved in a form this version does not know falls back to the day`() = runTest {
        val saved = SavedStateHandle(mapOf("stats_section" to "\"CALENDAR\"", "stats_general_view" to "\"CHART\"", "stats_activity_view" to "\"WEEKS\""))
        val vm = vm(saved)
        assertEquals(StatsSection.GENERAL, vm.section.value)
        assertEquals(GeneralView.DAY, vm.generalView.value)
        assertEquals(ActivityView.SUMMARY, vm.activityView.value)
    }

    @Test
    fun `streaks - only activities with the switch - archived ones leave - a switch turned on joins`() = runTest {
        val ids = env.activities.createAll(
            listOf(env.draft("🏃").copy(tracksStreak = true), env.draft("💼"), env.draft("🎸").copy(tracksStreak = true), env.draft("📚").copy(tracksStreak = true)),
        )
        env.clock.set(env.at("2026-10-08T08:00"))
        for (id in listOf(ids[0], ids[1], ids[2], ids[1])) {
            env.tracking.switchTo(id)
            env.clock.advance(30.minutes)
        }
        env.activities.setArchived(ids[2], true)
        val vm = vm()
        backgroundScope.launch { vm.streaks.collect {} }
        val first = awaitReal { vm.streaks.first { it != null } }!!
        // «📚» ещё ни разу не шла — всё равно в списке: строка с нулём, а не «Серий пока нет.»
        assertEquals(listOf(ids[0], ids[3]), first.activities.map { it.id })
        assertEquals(listOf(ids[0]), first.sessions.map { it.activity.id })

        env.activities.edit(ids[1], { it.copy(tracksStreak = true) })
        // Список дел и их история обновляются по отдельности: ждём обоих (на симуляторе iPhone история приходит позже)
        val joined = awaitReal { vm.streaks.first { h -> h?.activities?.any { it.id == ids[1] } == true && h.sessions.any { it.activity.id == ids[1] } } }!!
        assertEquals(listOf(ids[0], ids[1], ids[3]), joined.activities.map { it.id })
        assertEquals(listOf(ids[0], ids[1], ids[1]), joined.sessions.map { it.activity.id })
    }

    @Test
    fun `the history of one activity - all its sessions with the running one - and the first day of all history`() = runTest {
        threeDays()
        val vm = vm()
        val mine = awaitReal { vm.observeActivitySessions(work).first() }!!
        assertEquals(listOf(work, work, work), mine.map { it.activity.id })
        assertNull(mine.last().session.end, "the last one is still running")
        // Сон в 00:30 шестого — ещё логический день пятого. Без фоновой подписки: first сам её держит
        // (с ней на маке раз упала уборка после теста — CompletionHandlerException, 19.12.2026)
        val first = awaitReal { vm.firstDay.first { it != null } }!!
        assertEquals(awaitReal { env.sessions() }.minOf { it.logicalDay }, first.toEpochDay())
    }

    @Test
    fun `no history - nothing to show`() = runTest {
        val vm = vm()
        backgroundScope.launch { vm.day.collect {} }
        val state = awaitReal { vm.day.first { !it.loading } }
        assertNull(state.day)
    }

    @Test
    fun `moving a start that covers nothing applies at once`() = runTest {
        threeDays()
        val vm = vm()
        backgroundScope.launch { vm.day.collect {} }
        val day = awaitReal { vm.day.first { it.entries.isNotEmpty() } }
        // Сегодня: сон 00:30–08:00, работа с 08:00. Работа «началась» в 07:30
        val workSession = day.entries.first { it.activity.id == work }.session
        vm.startEdit(workSession.id, EditAction.MOVE_START)
        vm.onTimePicked(LocalTime(7, 30))

        val edited = awaitReal { vm.day.first { s -> s.entries.any { it.activity.id == work && it.session.start == env.at("2026-10-08T07:30") } } }
        assertEquals(env.at("2026-10-08T07:30"), edited.entries.first { it.activity.id == sleep }.session.end)
        assertNull(vm.edit.value)
    }

    @Test
    fun `an edit that covers a whole activity asks first`() = runTest {
        threeDays()
        val vm = vm()
        backgroundScope.launch { vm.day.collect {} }
        val day = awaitReal { vm.day.first { it.entries.isNotEmpty() } }
        val workSession = day.entries.first { it.activity.id == work }.session
        // Начало работы — в 00:00 сегодняшнего дня: сон 00:30–08:00 накроется целиком
        vm.startEdit(workSession.id, EditAction.MOVE_START)
        vm.onTimePicked(LocalTime(0, 0))

        val confirm = awaitReal { vm.edit.first { it is EditStep.Confirm } } as EditStep.Confirm
        assertEquals(listOf(sleep), confirm.removed.map { it.activityId })
        // До подтверждения ничего не изменилось
        assertTrue(vm.day.value.entries.any { it.activity.id == sleep })

        vm.confirmEdit()
        awaitReal { vm.day.first { s -> s.entries.none { it.activity.id == sleep && it.session.logicalDay == LocalDate.parse("2026-10-08") } } }
    }

    @Test
    fun `half-done insert survives process death`() = runTest {
        threeDays()
        val saved = SavedStateHandle()
        val first = vm(saved)
        backgroundScope.launch { first.day.collect {} }
        val day = awaitReal { first.day.first { it.entries.isNotEmpty() } }
        val workSession = day.entries.first { it.activity.id == work }.session
        first.startEdit(workSession.id, EditAction.INSERT)
        first.onActivityChosen(sleep)
        first.onTimePicked(LocalTime(9, 0))

        val restored = vm(saved)
        val step = restored.edit.value as EditStep.PickTime
        assertEquals(TimeTarget.INSERT_TO, step.target)
        assertEquals(env.at("2026-10-08T09:00").toEpochMilliseconds(), step.fromMs)
    }

    @Test
    fun `an edit of a vanished activity closes with a plain message`() = runTest {
        threeDays()
        val vm = vm()
        backgroundScope.launch { vm.day.collect {} }
        awaitReal { vm.day.first { it.entries.isNotEmpty() } }
        vm.startEdit(9_999, EditAction.CHANGE_ACTIVITY)
        assertNull(vm.edit.value)
        assertEquals(Res.string.edit_rejected_gone, awaitReal { messages.messages.first() }.text)
    }

    @Test
    fun `OK without changing the minute changes nothing and shows no error`() = runTest {
        threeDays()
        val vm = vm()
        backgroundScope.launch { vm.day.collect {} }
        val day = awaitReal { vm.day.first { it.entries.isNotEmpty() } }
        val workSession = day.entries.first { it.activity.id == work }.session
        val before = env.sessions()
        vm.startEdit(workSession.id, EditAction.MOVE_START)
        vm.onTimePicked(LocalTime(8, 0))
        awaitReal { vm.edit.first { it == null } }
        assertEquals(before, env.sessions())
    }

    @Test
    fun `insert into a piece of a days-long activity lands in that day - not near its start or end`() = runTest {
        val ids = env.activities.createAll(listOf(env.draft("💼"), env.draft("🍽️")))
        work = ids[0]
        val eat = ids[1]
        // Работу забыли переключить с 6 по 9 октября: 8-е — кусок с 4:00 до 4:00
        env.clock.set(env.at("2026-10-06T08:00"))
        env.tracking.switchTo(work)
        env.clock.set(env.at("2026-10-09T12:00"))
        val vm = vm()
        backgroundScope.launch { vm.day.collect {} }
        val day8 = LocalDate.parse("2026-10-08")
        vm.openDay(day8)
        val piece = awaitReal { vm.day.first { it.day == day8 && it.entries.isNotEmpty() } }.entries.single()
        assertFalse(piece.startsSession)

        vm.startEdit(piece.session.id, EditAction.INSERT)
        vm.onActivityChosen(eat)
        vm.onTimePicked(LocalTime(10, 0))
        vm.onTimePicked(LocalTime(12, 0))

        awaitReal { vm.edit.first { it == null } }
        val inserted = env.sessions().single { it.activityId == eat }
        assertEquals(env.at("2026-10-08T10:00").toEpochMilliseconds(), inserted.startMs)
        assertEquals(env.at("2026-10-08T12:00").toEpochMilliseconds(), inserted.endMs)
    }

    @Test
    fun `insert outside its activity names the allowed bounds`() = runTest {
        threeDays()
        val vm = vm()
        backgroundScope.launch { vm.day.collect {} }
        val day = awaitReal { vm.day.first { it.entries.isNotEmpty() } }
        // Сегодня сон 00:30–08:00: вставка «с 07:00 до 09:00» выходит за конец сна
        val sleepSession = day.entries.first { it.activity.id == sleep }.session
        vm.startEdit(sleepSession.id, EditAction.INSERT)
        vm.onActivityChosen(work)
        vm.onTimePicked(LocalTime(7, 0))
        vm.onTimePicked(LocalTime(9, 0))

        val message = awaitReal { messages.messages.first() }
        assertEquals(Res.string.edit_rejected_outside, message.text)
        assertEquals(2, message.args.size)
        assertTrue(message.args[0].contains("30") && message.args[1].contains("8"))
    }

    @Test
    fun `pomodoros reach the day timeline and the feed`() = runTest {
        threeDays()
        env.pomodoro.start()
        env.clock.advance(25.minutes)
        env.pomodoro.current() // фаза закрылась

        val vm = vm()
        backgroundScope.launch { vm.day.collect {} }
        backgroundScope.launch { vm.feed.collect {} }
        val day = awaitReal { vm.day.first { it.focus.isNotEmpty() } }
        assertEquals(1, day.focus.size)
        val today = awaitReal { vm.feed.first { feed -> feed.days.any { it.pomodoros > 0 } } }.days.first()
        assertEquals(LocalDate.parse("2026-10-08") to 1, today.day to today.pomodoros)
        assertEquals(0, vm.feed.value.days[1].pomodoros, "yesterday has none")
    }
}
