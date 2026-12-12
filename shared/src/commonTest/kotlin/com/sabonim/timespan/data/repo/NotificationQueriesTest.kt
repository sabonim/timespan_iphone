package com.sabonim.timespan.data.repo

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.sabonim.timespan.data.settings.AppSettings
import com.sabonim.timespan.testing.TestEnvironment
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Запросы для уведомлений: кнопки «недавних» и «с чего начинается утро». */
class NotificationQueriesTest {

    private lateinit var env: TestEnvironment
    private var work = 0L
    private var eat = 0L
    private var read = 0L
    private var walk = 0L
    private var sleep = 0L

    @BeforeTest
    fun createEnv() {
        env = TestEnvironment(TimeZone.of("Europe/Berlin"))
    }

    /** Как @Before Android-версии; там setUp был runTest, здесь — начало каждого теста. */
    private suspend fun setUp() {
        val ids = env.activities.createAll(
            listOf(env.draft("💼"), env.draft("🍽️"), env.draft("📚"), env.draft("🚶"), env.draft("😴", isSleep = true)),
        )
        work = ids[0]
        eat = ids[1]
        read = ids[2]
        walk = ids[3]
        sleep = ids[4]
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

    @Test
    fun `recent first - then the rest in screen order - without archive`() = test {
        switchAt("2026-10-08T09:00", read)
        switchAt("2026-10-08T10:00", walk)
        env.activities.setArchived(eat, true)

        val ids = env.activities.recentFirst(5).map { it.id }
        // 🚶 и 📚 — недавние; дальше по порядку на главном: 💼, 😴; 🍽️ в архиве
        assertEquals(listOf(walk, read, work, sleep), ids)
    }

    @Test
    fun `morning list counts the first non-sleep activity of each day`() = test {
        // Два утра начинаются с 🚶, одно — с 📚; 💼 бывает часто, но не первым
        for (day in listOf("2026-10-05", "2026-10-06")) {
            switchAt("${day}T00:30", sleep)
            switchAt("${day}T07:30", walk)
            switchAt("${day}T09:00", work)
            switchAt("${day}T13:00", eat)
            switchAt("${day}T14:00", work)
        }
        switchAt("2026-10-07T00:30", sleep)
        switchAt("2026-10-07T07:40", read)
        switchAt("2026-10-07T09:00", work)

        val ids = env.activities.morningFirst(LocalDate.parse("2026-09-07"), 3).map { it.id }
        assertEquals(listOf(walk, read, work), ids)
    }

    @Test
    fun `morning list without history falls back to screen order and skips sleep`() = test {
        val ids = env.activities.morningFirst(LocalDate.parse("2026-09-07"), 3).map { it.id }
        assertEquals(listOf(work, eat, read), ids)
    }

    @Test
    fun `reminder interval can be switched off and survives a reread`() = test {
        assertEquals(AppSettings.DEFAULT_REMINDER_INTERVAL_MIN, env.settings.current().reminderIntervalMin)
        env.settings.setReminderInterval(null)
        assertNull(env.settings.current().reminderIntervalMin)
        env.settings.setReminderInterval(30)
        assertEquals(30, env.settings.current().reminderIntervalMin)
        env.settings.setWakeTime(LocalTime(6, 45))
        assertEquals(LocalTime(6, 45), env.settings.current().wakeTime)
    }

    @Test
    fun `damaged stored values fall back instead of breaking the settings`() = test {
        // Ключи — как в SettingsRepository; 1440 — ровно «за краем» суток
        env.dataStore.edit {
            it[intPreferencesKey("reminder_interval_min")] = 7
            it[intPreferencesKey("wake_minute_of_day")] = 1440
        }
        assertEquals(AppSettings.DEFAULT_REMINDER_INTERVAL_MIN, env.settings.current().reminderIntervalMin)
        assertEquals(AppSettings.DEFAULT_WAKE_TIME, env.settings.current().wakeTime)

        env.dataStore.edit {
            it[intPreferencesKey("reminder_interval_min")] = 0
            it[intPreferencesKey("wake_minute_of_day")] = -1
        }
        assertNull(env.settings.current().reminderIntervalMin)
        assertEquals(AppSettings.DEFAULT_WAKE_TIME, env.settings.current().wakeTime)
    }
}
