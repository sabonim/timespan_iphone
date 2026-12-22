package com.sabonim.timespan.feature.pomodoro

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.sabonim.timespan.data.settings.PomodoroFace
import com.sabonim.timespan.data.settings.PomodoroLength
import com.sabonim.timespan.data.settings.TimerStyle
import com.sabonim.timespan.data.settings.PomodoroSound
import com.sabonim.timespan.data.settings.PomodoroSwitch
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.sabonim.timespan.platform.audio.PomodoroMelody
import com.sabonim.timespan.testing.TestEnvironment
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Настройки помодоро: значения по умолчанию (решение пользователя), шаги и края. */
class PomodoroSettingsTest {

    private val env = TestEnvironment()

    @AfterTest
    fun tearDown() = env.close()

    @Test
    fun `defaults are 25 - 5 - 15 minutes and a long break every 3 cycles`() = runTest {
        val pomodoro = env.settings.current().pomodoro
        assertEquals(25, pomodoro[PomodoroLength.FOCUS])
        assertEquals(5, pomodoro[PomodoroLength.SHORT_BREAK])
        assertEquals(15, pomodoro[PomodoroLength.LONG_BREAK])
        assertEquals(3, pomodoro[PomodoroLength.LONG_BREAK_EVERY])
        assertFalse(pomodoro[PomodoroSwitch.AUTO_START_BREAKS])
        assertFalse(pomodoro[PomodoroSwitch.AUTO_START_FOCUS])
        assertTrue(pomodoro[PomodoroSwitch.SOUND])
        assertTrue(pomodoro[PomodoroSwitch.VIBRATION])
        assertTrue(pomodoro[PomodoroSwitch.NOTIFICATIONS])
        assertFalse(pomodoro[PomodoroSwitch.KEEP_SCREEN_ON])
        assertTrue(pomodoro.sounds.isEmpty(), "default sounds")
    }

    @Test
    fun `each length is stored on its own`() = runTest {
        val settings = env.settings
        settings.setPomodoroLength(PomodoroLength.FOCUS, 50)
        settings.setPomodoroLength(PomodoroLength.LONG_BREAK_EVERY, 4)
        settings.setPomodoroSwitch(PomodoroSwitch.AUTO_START_FOCUS, true)
        settings.setPomodoroSwitch(PomodoroSwitch.NOTIFICATIONS, false)

        val pomodoro = settings.current().pomodoro
        assertEquals(50, pomodoro[PomodoroLength.FOCUS])
        assertEquals(5, pomodoro[PomodoroLength.SHORT_BREAK])
        assertEquals(4, pomodoro[PomodoroLength.LONG_BREAK_EVERY])
        assertTrue(pomodoro[PomodoroSwitch.AUTO_START_FOCUS])
        assertFalse(pomodoro[PomodoroSwitch.AUTO_START_BREAKS], "each switch on its own")
        assertFalse(pomodoro[PomodoroSwitch.NOTIFICATIONS])
    }

    @Test
    fun `views removed by the update - already stored on the phone - read as the default views`() = runTest {
        // До обновления на телефоне могли остаться убранные виды таймера и помодоро
        env.dataStore.edit {
            it[stringPreferencesKey("timer_style")] = "BIG"
            it[stringPreferencesKey("pomodoro_face")] = "TIDE"
        }
        val settings = env.settings.current()
        assertEquals(TimerStyle.DOTS, settings.timerStyle)
        assertEquals(PomodoroFace.ARC, settings.pomodoro.face)
        env.dataStore.edit { it[stringPreferencesKey("timer_style")] = "DIGITS" }
        assertEquals(TimerStyle.DOTS, env.settings.current().timerStyle)
    }

    @Test
    fun `a stored value off the steps falls back to the default`() = runTest {
        // 27 — внутри 5..120, но не на шаге 5: так записать мог только старый или испорченный файл
        env.dataStore.edit { it[intPreferencesKey("pomodoro_focus_min")] = 27 }
        assertEquals(25, env.settings.current().pomodoro[PomodoroLength.FOCUS])
    }

    @Test
    fun `steps follow the range and stop at its edges`() {
        assertEquals(30, PomodoroSettingsViewModel.stepped(PomodoroLength.FOCUS, 25, up = true))
        assertEquals(4, PomodoroSettingsViewModel.stepped(PomodoroLength.SHORT_BREAK, 5, up = false))
        assertNull(PomodoroSettingsViewModel.stepped(PomodoroLength.FOCUS, 5, up = false))
        assertNull(PomodoroSettingsViewModel.stepped(PomodoroLength.LONG_BREAK_EVERY, 20, up = true))
    }

    @Test
    fun `the old single auto-start carries over to both new switches`() = runTest {
        // Так прежняя версия хранила «автостарт следующей фазы»
        env.dataStore.edit { it[booleanPreferencesKey("pomodoro_auto_start")] = true }
        val pomodoro = env.settings.current().pomodoro
        assertTrue(pomodoro[PomodoroSwitch.AUTO_START_BREAKS])
        assertTrue(pomodoro[PomodoroSwitch.AUTO_START_FOCUS])

        // Дальше каждый сам по себе: выключили перерывы — помодоро остаётся, как было
        env.settings.setPomodoroSwitch(PomodoroSwitch.AUTO_START_BREAKS, false)
        assertFalse(env.settings.current().pomodoro[PomodoroSwitch.AUTO_START_BREAKS])
        assertTrue(env.settings.current().pomodoro[PomodoroSwitch.AUTO_START_FOCUS])
    }

    @Test
    fun `phase melodies are stored apart - an Android sound address reads as our default`() = runTest {
        val settings = env.settings
        assertEquals(PomodoroMelody.HARP, PomodoroMelody.of(PomodoroSound.FOCUS, settings.current().pomodoro))
        settings.setPomodoroSound(PomodoroSound.FOCUS, PomodoroMelody.PIANO.key)
        assertEquals(PomodoroMelody.PIANO, PomodoroMelody.of(PomodoroSound.FOCUS, settings.current().pomodoro))
        assertEquals(PomodoroMelody.GUITAR, PomodoroMelody.of(PomodoroSound.BREAK, settings.current().pomodoro))
        // Так выбор хранил Android — придёт из бэкапа (блок 7)
        settings.setPomodoroSound(PomodoroSound.FOCUS, "content://media/internal/audio/media/7")
        assertEquals(PomodoroMelody.HARP, PomodoroMelody.of(PomodoroSound.FOCUS, settings.current().pomodoro))
        settings.setPomodoroSound(PomodoroSound.FOCUS, null)
        assertTrue(settings.current().pomodoro.sounds.isEmpty())
    }

    @Test
    fun `timer face is stored - arc by default`() = runTest {
        val settings = env.settings
        assertEquals(PomodoroFace.ARC, settings.current().pomodoro.face)
        settings.setPomodoroFace(PomodoroFace.DRUMS)
        assertEquals(PomodoroFace.DRUMS, settings.current().pomodoro.face)
    }

    @Test
    fun `retired faces from an old backup are reported as skipped and read as the default`() = runTest {
        val settings = env.settings
        // «Прилив» и «Крупный» убраны (решение пользователя): старый файл бэкапа их ещё помнит
        val skipped = settings.restoreBackup(
            listOf(
                com.sabonim.timespan.data.backup.BackupSetting("pomodoro_face", com.sabonim.timespan.data.backup.BackupSetting.STRING, "TIDE"),
                com.sabonim.timespan.data.backup.BackupSetting("timer_style", com.sabonim.timespan.data.backup.BackupSetting.STRING, "BIG"),
            ),
        )
        // Человек узнает «часть настроек не подошла», а не увидит молча вид по умолчанию
        assertEquals(2, skipped)
        assertEquals(PomodoroFace.ARC, settings.current().pomodoro.face)
        assertEquals(TimerStyle.DOTS, settings.current().timerStyle)
    }

    @Test
    fun `fresh install - turning on breaks only leaves the next pomodoro off`() = runTest {
        val settings = env.settings
        settings.setPomodoroSwitch(PomodoroSwitch.AUTO_START_BREAKS, true)
        assertFalse(settings.current().pomodoro[PomodoroSwitch.AUTO_START_FOCUS])
    }

    @Test
    fun `signals silenced in the old version stay silent - until chosen on their own`() = runTest {
        // Прежняя версия: один переключатель «уведомления» выключал и звук
        env.dataStore.edit { it[booleanPreferencesKey("pomodoro_notifications")] = false }
        var pomodoro = env.settings.current().pomodoro
        assertFalse(pomodoro[PomodoroSwitch.SOUND])
        assertFalse(pomodoro[PomodoroSwitch.VIBRATION])

        // Включили уведомления обратно — звук и вибрация остались, как были
        env.settings.setPomodoroSwitch(PomodoroSwitch.NOTIFICATIONS, true)
        pomodoro = env.settings.current().pomodoro
        assertTrue(pomodoro[PomodoroSwitch.NOTIFICATIONS])
        assertFalse(pomodoro[PomodoroSwitch.SOUND])
        assertFalse(pomodoro[PomodoroSwitch.VIBRATION])
    }
}
