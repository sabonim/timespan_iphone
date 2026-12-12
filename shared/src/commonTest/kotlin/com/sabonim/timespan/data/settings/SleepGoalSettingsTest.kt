package com.sabonim.timespan.data.settings

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.sabonim.timespan.data.backup.BackupSetting
import com.sabonim.timespan.testing.TestEnvironment
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** «Норма сна» (решения пользователя 2026-11-24): от получаса до 24 часов шагом полчаса, по умолчанию 7, входит в бэкап. */
class SleepGoalSettingsTest {

    @Test
    fun `seven hours by default - half-hour steps from half an hour to a whole day are stored`() = runTest {
        TestEnvironment().use { env ->
            val settings = env.settings
            assertEquals(7.hours, settings.current().sleepGoal)
            settings.setSleepGoal(510)
            assertEquals(510.minutes, settings.current().sleepGoal)
            settings.setSleepGoal(30)
            assertEquals(30.minutes, settings.current().sleepGoal)
            settings.setSleepGoal(1440)
            assertEquals(24.hours, settings.current().sleepGoal)
            settings.setSleepGoal(150)
            assertEquals(150.minutes, settings.current().sleepGoal)
            settings.setSleepGoal(720)
            assertEquals(12.hours, settings.current().sleepGoal)
        }
    }

    @Test
    fun `a value off the steps is refused`() = runTest {
        TestEnvironment().use { env ->
            val settings = env.settings
            listOf(0, 15, 315, 1470).forEach { minutes ->
                val error = runCatching { settings.setSleepGoal(minutes) }.exceptionOrNull()
                assertTrue(error is IllegalArgumentException, "$minutes refused")
            }
        }
    }

    @Test
    fun `an odd stored value - from a hand-edited backup - reads as the default`() = runTest {
        TestEnvironment().use { env ->
            env.dataStore.edit { it[intPreferencesKey("sleep_goal_min")] = 425 }
            assertEquals(7.hours, env.settings.current().sleepGoal)
            env.dataStore.edit { it[intPreferencesKey("sleep_goal_min")] = 1500 }
            assertEquals(7.hours, env.settings.current().sleepGoal)
        }
    }

    @Test
    fun `steps go by half an hour and stop at half an hour and a whole day`() = runTest {
        TestEnvironment().use { env ->
            val settings = env.settings
            settings.stepSleepGoal(1)
            settings.stepSleepGoal(1)
            assertEquals(8.hours, settings.current().sleepGoal)
            settings.stepSleepGoal(10)
            assertEquals(13.hours, settings.current().sleepGoal)
            settings.stepSleepGoal(100)
            assertEquals(24.hours, settings.current().sleepGoal)
            settings.stepSleepGoal(-100)
            assertEquals(30.minutes, settings.current().sleepGoal)
        }
    }

    @Test
    fun `an off-step goal in a backup is reported as skipped`() = runTest {
        TestEnvironment().use { env ->
            val settings = env.settings
            settings.setSleepGoal(540)
            val skipped = settings.restoreBackup(listOf(BackupSetting("sleep_goal_min", BackupSetting.INT, "425")))
            // Человек узнает «восстановлено не всё», а не увидит молча 7 часов
            assertEquals(1, skipped)
            assertEquals(7.hours, settings.current().sleepGoal)
        }
    }

    @Test
    fun `the goal goes into the backup and comes back`() = runTest {
        TestEnvironment().use { firstEnv ->
            TestEnvironment().use { secondEnv ->
                val first = firstEnv.settings
                first.setSleepGoal(480)
                val backup = first.exportBackup()
                assertEquals(BackupSetting("sleep_goal_min", BackupSetting.INT, "480"), backup.single { it.key == "sleep_goal_min" })
                val second = secondEnv.settings
                assertEquals(0, second.restoreBackup(backup))
                assertEquals(8.hours, second.current().sleepGoal)
            }
        }
    }
}
