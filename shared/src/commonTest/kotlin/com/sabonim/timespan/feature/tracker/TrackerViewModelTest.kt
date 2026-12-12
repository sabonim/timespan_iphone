package com.sabonim.timespan.feature.tracker

import com.sabonim.timespan.core.ui.PraiseOverlay
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.domain.model.ActivityDraft
import com.sabonim.timespan.domain.model.DoNotDisturb
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.domain.praise.Praise
import com.sabonim.timespan.platform.notifications.NotificationAccess
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_load_failed
import com.sabonim.timespan.testing.MainDispatcher
import com.sabonim.timespan.testing.TestEnvironment
import com.sabonim.timespan.testing.awaitReal
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Вопрос «оставить тишину?» при смене активности (решение пользователя). */
@OptIn(ExperimentalCoroutinesApi::class)
class TrackerViewModelTest {

    private val main = MainDispatcher()

    private lateinit var env: TestEnvironment
    private lateinit var vm: TrackerViewModel

    // В Android-версии — части TestEnvironment (там они завязаны на уведомления); здесь у них нет зависимостей
    private val praiseOverlay = PraiseOverlay()
    private val messages = UserMessages()
    private var work = 0L
    private var eat = 0L
    private var sleep = 0L

    @BeforeTest
    fun createEnv() {
        main.start()
        env = main.closing(TestEnvironment())
    }

    @AfterTest
    fun tearDown() = main.finish()

    /** Как @Before Android-версии; там setUp был runTest, здесь — начало каждого теста. */
    private suspend fun setUp() {
        val ids = env.activities.createAll(listOf(env.draft("💼"), env.draft("🍽️"), env.draft("😴", isSleep = true)))
        work = ids[0]
        eat = ids[1]
        sleep = ids[2]
        env.tracking.switchTo(work)
        env.clock.advance(20.minutes)
        vm = main.keep(TrackerViewModel(
            activities = env.activities,
            sessions = env.sessions,
            stats = env.stats,
            settings = env.settings,
            notificationState = env.notificationState,
            access = NotificationAccess(),
            tracking = env.tracking,
            pomodoro = env.pomodoro,
            praise = praiseOverlay,
            messages = messages,
            clock = env.clock,
        ))
    }

    private fun test(body: suspend TestScope.() -> Unit) = runTest {
        setUp()
        body()
    }

    /** Переключиться с экрана: дождаться и самого действия (вопрос задаётся в нём), и нового состояния. */
    private suspend fun switchFromScreen(activityId: Long) {
        vm.onActivityClick(activityId).join()
        awaitReal { vm.state.first { it.current?.activity?.id == activityId } }
    }

    @Test
    fun `waking up after a long sleep into an activity with support - two praises in order`() = test {
        backgroundScope.launch { vm.state.collect {} }
        val support = env.activities.createAll(listOf(env.draft("📚").copy(needsSupport = true))).single()
        awaitReal { vm.state.first { list -> list.activities.any { it.id == support } } }
        switchFromScreen(sleep)
        assertEquals(listOf(Praise.GoodNight::class), praiseOverlay.current.value.map { it::class }, "lying down - good night")
        praiseOverlay.dismissFirst()
        env.clock.advance(8.hours)
        switchFromScreen(support)
        val queue = praiseOverlay.current.value
        assertEquals(listOf(Praise.Slept::class, Praise.Support::class), queue.map { it::class })
        assertEquals(8.hours, (queue[0] as Praise.Slept).slept)

        praiseOverlay.dismissFirst()
        switchFromScreen(eat)
        assertEquals(1, praiseOverlay.current.value.size, "nothing new for an ordinary activity")
    }

    @Test
    fun `the freedom button follows a renamed freedom`() = test {
        backgroundScope.launch { vm.state.collect {} }
        val freedom = env.activities.freedom()
        env.tracking.updateActivity(freedom.id, ActivityDraft("Отдых", freedom.icon, freedom.colorKey, false, false))
        val shown = vm.state.first { it.freedom?.name == "Отдых" }.freedom!!
        assertEquals(freedom.id, shown.id)
    }

    @Test
    fun `freedom row gone - its button disappears and the person is told - once`() = test {
        // Приложение открыто — сообщение снизу экрана, а не уведомлением.
        // (На iPhone до блока 5 сообщение всегда идёт снизу экрана — AppForeground не нужен.)
        backgroundScope.launch { vm.state.collect {} }
        awaitReal { vm.state.first { it.freedom != null } }
        // Порча данных, которую приложение само не делает: строки «Свободы» больше нет
        env.execSql("UPDATE activities SET kind = 'NORMAL' WHERE kind = 'FREEDOM'")
        awaitReal { vm.state.first { !it.loading && it.freedom == null } }
        assertEquals(Res.string.error_load_failed, awaitReal { messages.messages.first() }.text)
    }

    @Test
    fun `switching during quiet for a time asks whether to keep it`() = test {
        backgroundScope.launch { vm.state.collect {} }
        val end = env.clock.instant().plus(1.hours)
        env.notificationState.setDoNotDisturb(DoNotDisturb.Until(end))

        switchFromScreen(eat)
        assertEquals(end, awaitReal { vm.state.first { it.keepQuietQuestion != null } }.keepQuietQuestion)

        vm.onKeepQuietAnswer(keep = false)?.join()
        assertNull(env.notificationState.currentReminderState().doNotDisturb)
        assertNull(vm.state.value.keepQuietQuestion)
    }

    @Test
    fun `quiet until switch ends by itself without a question`() = test {
        backgroundScope.launch { vm.state.collect {} }
        val sessionId = checkNotNull(env.sessions.observeCurrent().first()).session.id
        env.notificationState.setDoNotDisturb(DoNotDisturb.UntilSwitch(sessionId))

        switchFromScreen(eat)
        assertNull(vm.state.value.keepQuietQuestion)
    }

    @Test
    fun `no question when reminders are off`() = test {
        backgroundScope.launch { vm.state.collect {} }
        env.settings.setReminderInterval(null)
        env.notificationState.setDoNotDisturb(DoNotDisturb.Until(env.clock.instant().plus(1.hours)))

        switchFromScreen(eat)
        assertNull(vm.state.value.keepQuietQuestion)
    }

    @Test
    fun `expired quiet asks nothing`() = test {
        backgroundScope.launch { vm.state.collect {} }
        env.notificationState.setDoNotDisturb(DoNotDisturb.Until(env.clock.instant().minus(1.minutes)))

        switchFromScreen(eat)
        assertNull(vm.state.value.keepQuietQuestion)
    }

    @Test
    fun `going to sleep asks nothing - there are no reminders in sleep anyway`() = test {
        backgroundScope.launch { vm.state.collect {} }
        env.notificationState.setDoNotDisturb(DoNotDisturb.Until(env.clock.instant().plus(1.hours)))

        switchFromScreen(sleep)
        assertNull(vm.state.value.keepQuietQuestion)
    }

    @Test
    fun `switching mid-focus asks about the pomodoro - interrupt ends it`() = test {
        backgroundScope.launch { vm.state.collect {} }
        env.pomodoro.start()

        switchFromScreen(eat)
        awaitReal { vm.state.first { it.pomodoroQuestion != null } }

        vm.onPomodoroAnswer(interrupt = true)?.join()
        assertEquals(PomodoroState.Idle, env.pomodoro.current())
        assertNull(vm.state.value.pomodoroQuestion)
    }

    @Test
    fun `answering continue keeps the same focus running`() = test {
        backgroundScope.launch { vm.state.collect {} }
        env.pomodoro.start()
        val focus = (env.pomodoro.current() as PomodoroState.Active).segment.id
        switchFromScreen(eat)
        awaitReal { vm.state.first { it.pomodoroQuestion != null } }

        assertNull(vm.onPomodoroAnswer(interrupt = false))
        assertEquals(focus, (env.pomodoro.current() as PomodoroState.Active).segment.id)
        assertNull(vm.state.value.pomodoroQuestion)
    }

    @Test
    fun `a focus that already ran out is not asked about`() = test {
        backgroundScope.launch { vm.state.collect {} }
        env.pomodoro.start()
        // Будильник опоздал: фокус по времени кончился, но ещё не закрыт
        env.clock.advance(26.minutes)
        switchFromScreen(eat)
        assertNull(vm.state.value.pomodoroQuestion)
    }

    @Test
    fun `going free mid-focus asks about the pomodoro`() = test {
        backgroundScope.launch { vm.state.collect {} }
        env.pomodoro.start()
        vm.onFreedom().join()
        awaitReal { vm.state.first { it.pomodoroQuestion != null } }
    }

    @Test
    fun `switching during a break or without a pomodoro asks nothing`() = test {
        backgroundScope.launch { vm.state.collect {} }
        switchFromScreen(eat)
        assertNull(vm.state.value.pomodoroQuestion)

        env.pomodoro.start()
        env.clock.advance(25.minutes)
        env.pomodoro.current()
        env.pomodoro.start() // перерыв
        switchFromScreen(work)
        assertNull(vm.state.value.pomodoroQuestion)
    }

    @Test
    fun `going to sleep during a break asks about the pomodoro - in sleep words`() = test {
        backgroundScope.launch { vm.state.collect {} }
        env.pomodoro.start()
        env.clock.advance(25.minutes)
        env.pomodoro.current()
        env.pomodoro.start() // перерыв
        switchFromScreen(sleep)
        val question = checkNotNull(awaitReal { vm.state.first { it.pomodoroQuestion != null } }.pomodoroQuestion)
        assertTrue(question.toSleep)

        vm.onPomodoroAnswer(interrupt = true)?.join()
        assertEquals(PomodoroState.Idle, env.pomodoro.current())
    }

    @Test
    fun `the third day in a row of an activity with a streak - praised once - other activities are not`() = test {
        backgroundScope.launch { vm.state.collect {} }
        val run = env.activities.createAll(listOf(env.draft("🏃").copy(tracksStreak = true))).single()
        awaitReal { vm.state.first { list -> list.activities.any { it.id == run } } }
        // Два дня подряд: полчаса бега, остальное — работа (у неё «Серии» нет)
        repeat(2) {
            env.tracking.switchTo(run)
            env.clock.advance(30.minutes)
            env.tracking.switchTo(work)
            env.clock.advance(24.hours - 30.minutes)
        }
        switchFromScreen(run)
        val praise = praiseOverlay.current.value.single() as Praise.StreakDay
        assertEquals(3, praise.ordinal)
        assertEquals(2, praise.record)
        assertEquals(run, praise.activity.id)

        praiseOverlay.dismissFirst()
        env.clock.advance(30.minutes)
        // Работа тоже шла три дня подряд, но «Серия» у неё выключена
        switchFromScreen(work)
        assertTrue(praiseOverlay.current.value.isEmpty(), "no streak praise without the switch")
        env.clock.advance(30.minutes)
        switchFromScreen(run)
        assertTrue(praiseOverlay.current.value.isEmpty(), "the second start of the day is not praised again")
    }

    @Test
    fun `back from a mis-tap - the session goes on - its windows are not shown a second time`() = test {
        backgroundScope.launch { vm.state.collect {} }
        val run = env.activities.createAll(listOf(env.draft("🏃").copy(tracksStreak = true, needsSupport = true))).single()
        awaitReal { vm.state.first { list -> list.activities.any { it.id == run } } }
        repeat(2) {
            env.tracking.switchTo(run)
            env.clock.advance(30.minutes)
            env.tracking.switchTo(work)
            env.clock.advance(24.hours - 30.minutes)
        }
        switchFromScreen(run)
        assertEquals(listOf(Praise.StreakDay::class, Praise.Support::class), praiseOverlay.current.value.map { it::class })
        praiseOverlay.dismissFirst()
        praiseOverlay.dismissFirst()
        // Через полчаса задели «Еду» и через пару секунд вернулись: «Еда» стёрта, бег идёт дальше одной сессией
        env.clock.advance(30.minutes)
        switchFromScreen(eat)
        env.clock.advance(3.seconds)
        switchFromScreen(run)
        assertTrue(praiseOverlay.current.value.isEmpty(), "neither the streak nor the wish again")
        assertEquals(1, env.sessions().count { it.activityId == run && it.endMs == null }, "one session of today")
    }

    @Test
    fun `a backdated wake-up - the sleep is counted up to the chosen start`() = test {
        backgroundScope.launch { vm.state.collect {} }
        switchFromScreen(sleep)
        // Закрываем именно «Спокойной ночи» — иначе пустая очередь ниже ничего не доказывала бы
        assertEquals(listOf(Praise.GoodNight::class), praiseOverlay.current.value.map { it::class })
        praiseOverlay.dismissFirst()
        env.clock.advance(450.minutes)
        vm.onBackdate(eat, 60).join()
        awaitReal { vm.state.first { it.current?.activity?.id == eat } }
        // Сон посчитан до выбранного начала: 6,5 часа, а не 7,5 — не «Вы выспались!»; новый день он не начал
        assertTrue(praiseOverlay.current.value.isEmpty(), "slept 6.5 hours, same day - no window")
    }
}
