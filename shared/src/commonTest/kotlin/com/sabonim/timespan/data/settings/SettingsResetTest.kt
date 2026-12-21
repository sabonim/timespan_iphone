package com.sabonim.timespan.data.settings

import com.sabonim.timespan.data.files.systemFileSystem
import com.sabonim.timespan.testing.awaitReal
import com.sabonim.timespan.testing.newTempDir
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.encodeUtf8
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Испорченный файл настроек: заменяется пустым, а человеку один раз говорят, что настройки сброшены. */
class SettingsResetTest {

    @Test
    fun `a damaged settings file is replaced and the reset is told once`() = runTest {
        val file = newTempDir().resolve("settings.preferences_pb")
        systemFileSystem.write(file) { write("not a settings file".encodeUtf8()) }
        val settings = SettingsRepository(createSettingsDataStore { file })

        assertEquals(AppSettings.DEFAULT_REMINDER_INTERVAL_MIN, awaitReal { settings.current() }.reminderIntervalMin)
        assertTrue(awaitReal { settings.takeResetNotice() })
        assertFalse(awaitReal { settings.takeResetNotice() })
    }

    @Test
    fun `a healthy file gives no reset notice`() = runTest {
        val file = newTempDir().resolve("settings.preferences_pb")
        val settings = SettingsRepository(createSettingsDataStore { file })
        awaitReal { settings.setReminderInterval(null) }

        assertFalse(awaitReal { settings.takeResetNotice() })
        assertEquals(null, awaitReal { settings.current() }.reminderIntervalMin)
    }
}
