package com.sabonim.timespan.platform.sync

import com.sabonim.timespan.AppContainer
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.platform.audio.PomodoroMelody
import com.sabonim.timespan.platform.notifications.LiveActivityPort
import com.sabonim.timespan.platform.notifications.LiveContent
import com.sabonim.timespan.platform.notifications.NotificationAuth
import com.sabonim.timespan.platform.notifications.NotificationIds
import com.sabonim.timespan.platform.notifications.NotificationSound
import com.sabonim.timespan.platform.notifications.NotificationSystem
import com.sabonim.timespan.platform.notifications.ScheduledNotification
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.pomodoro_strict_cancelled_text
import com.sabonim.timespan.testing.FakeAudio
import com.sabonim.timespan.testing.TestEnvironment
import com.sabonim.timespan.testing.awaitReal
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Помодоро через настоящие части приложения: уведомления заранее, кнопки, строгий режим, живой
 * таймер. На JVM: тексты уведомлений берутся из ресурсов.
 */
class PomodoroSyncTest {

    private class FakeNotifications : NotificationSystem {
        var pending = emptyList<ScheduledNotification>()
        val delivered = mutableListOf<ScheduledNotification>()

        override suspend fun authorization() = NotificationAuth.AUTHORIZED
        override suspend fun requestAuthorization() = Unit
        override suspend fun openSettings() = false
        override suspend fun replacePending(list: List<ScheduledNotification>) {
            pending = list
        }

        override suspend fun showNow(item: ScheduledNotification) {
            delivered += item
        }

        override suspend fun delivered() = delivered.map { it.id }

        override suspend fun removeDelivered(remove: (String) -> Boolean) {
            delivered.removeAll { remove(it.id) }
        }

        fun pomodoro() = pending.filter { NotificationIds.isPhaseEnd(it.id) || NotificationIds.isStrict(it.id) }
    }

    private class FakeLive : LiveActivityPort {
        var content: LiveContent? = null
        override fun show(content: LiveContent?) {
            this.content = content
        }
    }

    private val env = TestEnvironment()
    private val notifications = FakeNotifications()
    private val live = FakeLive()
    private val audio = FakeAudio()
    private val app = AppContainer(env.db, env.dataStore, env.dir / "files", env.clock, notifications, live, audio)

    @AfterTest
    fun tearDown() {
        app.scope.cancel()
        env.close()
    }

    private suspend fun leave() {
        app.foreground.setVisible(false)
        app.systemSync.syncNow()
    }

    private suspend fun back() {
        app.foreground.setVisible(true)
        app.systemSync.syncNow()
    }

    @Test
    fun `the end of a phase is scheduled with its melody and buttons`() = runTest {
        back()
        app.pomodoro.start()
        app.systemSync.syncNow()
        val alert = notifications.pomodoro().single()
        assertEquals(env.clock.instant() + 25.minutes, alert.at)
        assertEquals(listOf(NotificationIds.ACTION_POMODORO_NEXT, NotificationIds.ACTION_POMODORO_STOP), alert.buttons.map { it.action })
        assertEquals(NotificationSound.File(PomodoroMelody.GUITAR.fileName), alert.sound)

        app.settings.setPomodoroSwitch(PomodoroSwitch.SOUND, false)
        app.systemSync.syncNow()
        assertEquals(NotificationSound.VIBRATION_ONLY, notifications.pomodoro().single().sound)
        app.settings.setPomodoroSwitch(PomodoroSwitch.VIBRATION, false)
        app.systemSync.syncNow()
        assertEquals(NotificationSound.Silent, notifications.pomodoro().single().sound)
        app.settings.setPomodoroSwitch(PomodoroSwitch.NOTIFICATIONS, false)
        app.systemSync.syncNow()
        assertTrue(notifications.pomodoro().isEmpty())
    }

    @Test
    fun `buttons of the notification work without opening the app - never start a new round`() = runTest {
        app.pomodoro.start()
        env.clock.advance(25.minutes)
        app.notificationActions.handle(NotificationIds.ACTION_POMODORO_NEXT)
        assertIs<PomodoroState.Active>(app.pomodoro.current())
        app.notificationActions.handle(NotificationIds.ACTION_POMODORO_STOP)
        assertEquals(PomodoroState.Idle, app.pomodoro.current())
        assertNull(app.pomodoroOverlay.summary.value, "no summary to surprise later")
        app.notificationActions.handle(NotificationIds.ACTION_POMODORO_NEXT)
        assertEquals(PomodoroState.Idle, app.pomodoro.current())
    }

    @Test
    fun `strict focus - left - warned and cancelled - said on return`() = runTest {
        back()
        app.settings.setPomodoroSwitch(PomodoroSwitch.STRICT_MODE, true)
        app.pomodoro.start()
        env.clock.advance(1.minutes)
        leave()
        assertEquals(listOf(NotificationIds.STRICT_WARNING, NotificationIds.STRICT_CANCELLED), notifications.pomodoro().map { it.id })

        env.clock.advance(5.seconds)
        back()
        assertTrue(notifications.pomodoro().none { NotificationIds.isStrict(it.id) }, "back in time")
        assertIs<PomodoroState.Active>(app.pomodoro.current())

        leave()
        env.clock.advance(1.minutes)
        back()
        assertEquals(PomodoroState.Idle, app.pomodoro.current())
        assertEquals(Res.string.pomodoro_strict_cancelled_text, awaitReal { app.messages.messages.first() }.text)
        assertNull(app.notificationState.strictAwaySince())
    }

    @Test
    fun `put to sleep before the leaving was written - still cancelled at its time`() = runTest {
        back()
        app.settings.setPomodoroSwitch(PomodoroSwitch.STRICT_MODE, true)
        app.pomodoro.start()
        env.clock.advance(1.minutes)
        // Синхронизации между уходом и возвращением не было: приложение спало
        app.scope.cancel()
        app.foreground.setVisible(false)
        env.clock.advance(5.minutes)
        back()
        assertEquals(PomodoroState.Idle, app.pomodoro.current())
        assertNull(app.notificationState.strictAwaySince())
    }

    @Test
    fun `in the background only the last phase notification stays`() = runTest {
        app.pomodoro.start()
        val segment = assertIs<PomodoroState.Active>(app.pomodoro.current()).segment.id
        listOf(NotificationIds.phaseEnd(segment, 9), NotificationIds.phaseEnd(segment, 10), NotificationIds.phaseEnd(segment - 1, 11)).forEach {
            notifications.delivered += ScheduledNotification(it, null, "", "")
        }
        app.systemSync.syncNow()
        assertEquals(listOf(NotificationIds.phaseEnd(segment, 10)), notifications.delivered.map { it.id })
    }

    @Test
    fun `settings opened by the app itself are not leaving`() = runTest {
        back()
        app.settings.setPomodoroSwitch(PomodoroSwitch.STRICT_MODE, true)
        app.pomodoro.start()
        app.foreground.leavingForOwnScreen()
        leave()
        assertNull(app.notificationState.strictAwaySince())
        env.clock.advance(1.minutes)
        assertIs<PomodoroState.Active>(app.pomodoro.current())
    }

    @Test
    fun `switching from the lock screen in a focus asks about it - the answer stops it`() = runTest {
        val work = app.activities.create(env.draft("\uD83D\uDCBC"))
        app.pomodoro.start()
        app.notificationActions.handleLive(work)
        val question = notifications.delivered.single { NotificationIds.isQuestion(it.id) }
        assertEquals("\uD83C\uDF45", assertNotNull(live.content?.pomodoro).label.take(2))
        app.notificationActions.handle(question.buttons.first().action)
        assertEquals(PomodoroState.Idle, app.pomodoro.current())
        assertTrue(notifications.delivered.isEmpty())
        assertNull(live.content?.pomodoro)
    }

    @Test
    fun `on screen the phase end plays its melody once - long ago it is quiet`() = runTest {
        back()
        app.pomodoro.start()
        env.clock.advance(25.minutes)
        app.pomodoro.current()
        assertEquals(listOf(PomodoroMelody.GUITAR), audio.melodies)
        assertEquals(1, audio.vibrations)
        app.pomodoro.start()
        env.clock.advance(20.minutes)
        app.pomodoro.current()
        assertEquals(1, audio.melodies.size, "ended while the app was closed - the notification has said it")
    }

    @Test
    fun `every melody has its file in the app`() {
        val sounds = java.io.File("../iosApp/App/Sounds").walk().map { it.name }.toList()
        PomodoroMelody.entries.forEach { assertEquals(1, sounds.count { name -> name == it.fileName }, it.fileName) }
    }
}
