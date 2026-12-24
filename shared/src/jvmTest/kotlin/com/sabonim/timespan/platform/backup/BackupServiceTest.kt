package com.sabonim.timespan.platform.backup

import androidx.datastore.preferences.core.edit
import com.sabonim.timespan.AppContainer
import com.sabonim.timespan.core.ui.AppLanguage
import com.sabonim.timespan.core.ui.LanguageController
import com.sabonim.timespan.core.ui.UserMessage
import com.sabonim.timespan.data.backup.BackupCodec
import com.sabonim.timespan.data.backup.BackupRepository
import com.sabonim.timespan.data.backup.BackupSetting
import com.sabonim.timespan.data.files.systemFileSystem
import com.sabonim.timespan.data.settings.AppSettings
import com.sabonim.timespan.data.settings.PomodoroFace
import com.sabonim.timespan.data.settings.PomodoroLength
import com.sabonim.timespan.data.settings.PomodoroNoise
import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.PomodoroSound
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.data.settings.ThemeMode
import com.sabonim.timespan.data.settings.TimerStyle
import com.sabonim.timespan.platform.audio.PomodoroMelody
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.backup_note_sounds_and_noise
import com.sabonim.timespan.resources.backup_not_backup
import com.sabonim.timespan.resources.backup_restore_interrupted
import com.sabonim.timespan.resources.backup_restored
import com.sabonim.timespan.resources.backup_restored_notes
import com.sabonim.timespan.resources.backup_saved
import com.sabonim.timespan.resources.backup_too_big
import com.sabonim.timespan.resources.error_backup_unreadable
import com.sabonim.timespan.testing.MainDispatcher
import com.sabonim.timespan.testing.TestEnvironment
import com.sabonim.timespan.testing.awaitReal
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import okio.Path
import org.jetbrains.compose.resources.getString
import java.io.RandomAccessFile
import java.lang.reflect.Modifier
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

/** Бэкап через настоящие части приложения; на JVM — нужны тексты из ресурсов и отражение Java. */
class BackupServiceTest {

    private val main = MainDispatcher()
    private val fs = systemFileSystem
    private lateinit var env: TestEnvironment
    private lateinit var app: AppContainer

    @BeforeTest
    fun setUp() {
        main.start()
        env = TestEnvironment()
        app = AppContainer(env.db, env.dataStore, env.dir / "files", env.clock)
    }

    @AfterTest
    fun tearDown() {
        app.scope.cancel()
        env.close()
        LanguageController.set(AppLanguage.SYSTEM)
        main.finish()
    }

    private suspend fun told(): UserMessage = awaitReal { app.messages.messages.first() }

    private suspend fun rows() = Triple(env.db.backupDao().activities(), env.db.backupDao().sessions(), env.db.backupDao().segments())

    /** Как окно «Файлы»: временная копия, которую приложение потом убирает. */
    private fun picked(text: String): Path = (env.dir / "picked.json").also { path -> fs.write(path) { writeUtf8(text) } }

    @Test
    fun `saves to a file and restores from it, the outcome is told, copies are cleaned up`() = runTest {
        val work = app.activities.create(env.draft("💼"))
        app.tracking.switchTo(work)
        env.clock.set(env.at("2026-10-08T16:53"))
        val before = rows()
        val saved = assertNotNull(app.backup.prepareFile())
        assertEquals("timespan-2026-10-08_16-53.json", saved.path.name, "with the time, no colons")
        val text = fs.read(saved.path) { readUtf8() }
        app.backup.saved(saved)
        assertEquals(Res.string.backup_saved, told().text)

        app.activities.create(env.draft("🎸"))
        val copy = picked(text)
        app.backup.restore(copy)
        assertEquals(Res.string.backup_restored, told().text)
        assertEquals(before, rows())
        assertFalse(app.notificationState.takeRestoreUnfinished(), "finished")
        assertFalse(fs.exists(copy))
        awaitReal { while (fs.exists(saved.path)) kotlinx.coroutines.delay(10) }
        awaitReal { app.backup.busy.first { !it } }

        app.backup.restore(picked("""{"hello":1}"""))
        assertEquals(Res.string.backup_not_backup, told().text)
        assertEquals(before, rows())
    }

    @Test
    fun `the app was killed in the middle of restoring - the next start says so once`() = runTest {
        app.notificationState.setRestoreUnfinished(true)
        app.start()
        assertEquals(Res.string.backup_restore_interrupted, told().text)
        assertFalse(app.notificationState.takeRestoreUnfinished())
    }

    @Test
    fun `a huge file and a vanished one are refused with words`() = runTest {
        val huge = env.dir / "video.mov"
        RandomAccessFile(huge.toFile(), "rw").use { it.setLength(51L * 1024 * 1024) }
        app.backup.restore(huge)
        assertEquals(Res.string.backup_too_big, told().text)
        awaitReal { app.backup.busy.first { !it } }
        app.backup.restore(env.dir / "gone.json")
        assertEquals(Res.string.error_backup_unreadable, told().text)
    }

    @Test
    fun `an Android file - its language comes, its sounds and noise file are to be chosen again`() = runTest {
        app.activities.create(env.draft("💼"))
        val file = BackupCodec.decode(fs.read(assertNotNull(app.backup.prepareFile()).path) { readUtf8() })
        val android = file.copy(
            language = "de",
            settings = file.settings +
                BackupSetting("pomodoro_focus_sound", BackupSetting.STRING, "content://media/internal/audio/media/7") +
                BackupSetting("pomodoro_noise", BackupSetting.STRING, PomodoroNoise.FILE.name),
        )
        app.backup.restore(picked(BackupCodec.encode(android)))
        val message = told()
        assertEquals(Res.string.backup_restored_notes, message.text)
        assertEquals(listOf(getString(Res.string.backup_note_sounds_and_noise)), message.args)
        assertEquals(AppLanguage.DE, LanguageController.current())
    }

    /**
     * Каждая настройка — не по умолчанию, после сохранения хранилище стирается целиком: настройка,
     * которую забыли внести в бэкап, вернётся «по умолчанию» и тест упадёт. Новое поле в AppSettings
     * без строчки здесь роняет проверку «всё не по умолчанию».
     */
    @Test
    fun `every setting survives the round trip`() = runTest {
        val settings = env.settings
        saving { settings.setThemeMode(ThemeMode.DARK) }
        saving { settings.setTimerStyle(TimerStyle.WORDS) }
        saving { settings.setDayFallbackHour(SettingsRepository.FALLBACK_HOUR_RANGE.last) }
        saving { settings.setReminderInterval(null) }
        saving { settings.setWakeTime(LocalTime(6, 30)) }
        saving { settings.setMorningPromptEnabled(false) }
        saving { settings.setWeekStart(DayOfWeek.SUNDAY) }
        saving { settings.setSleepGoal(AppSettings.SLEEP_GOAL_MINUTES.last) }
        PomodoroSwitch.entries.forEach { switch -> saving { settings.setPomodoroSwitch(switch, !switch.default) } }
        PomodoroLength.entries.forEach { length -> saving { settings.setPomodoroLength(length, length.range.last) } }
        PomodoroSound.entries.forEach { sound -> saving { settings.setPomodoroSound(sound, PomodoroMelody.GONG.key) } }
        saving { settings.setPomodoroFace(PomodoroFace.HOURGLASS) }
        saving { settings.setPomodoroNoise(PomodoroNoise.BROWN) }
        fs.createDirectories(env.iconStore.dir)
        fs.write(env.iconStore.dir / "desk.jpg") { writeByte(4) }
        saving { settings.setPomodoroPicture("desk.jpg") }
        val expected = settings.settings.first()
        // Свой файл шума лежит только на этом телефоне — в бэкап не входит
        assertEquals(emptyList(), fieldsAtDefault(expected, AppSettings()) - "pomodoro")
        assertEquals(listOf("noiseFile", "noiseFileName"), fieldsAtDefault(expected.pomodoro, PomodoroSettings()))

        val backup = BackupRepository(env.db, env.db.backupDao(), settings, env.notificationState, env.iconStore, env.iconUsage)
        val file = BackupCodec.decode(BackupCodec.encode(backup.export(env.clock.millis(), null, env.zone).file))
        saving { env.dataStore.edit { it.clear() } }
        backup.restore(backup.prepare(file, env.zone, env.clock.millis()))
        assertEquals(expected, settings.settings.first())
    }

    /**
     * Записей здесь больше двадцати подряд, и Windows изредка не даёт DataStore переименовать временный файл
     * («Unable to rename», docs/perenos-android-iphone.md, «Тесты») — такую запись повторить.
     */
    private suspend fun saving(write: suspend () -> Unit) {
        repeat(5) {
            try {
                return write()
            } catch (_: java.io.IOException) {
                awaitReal { kotlinx.coroutines.delay(50) }
            }
        }
        write()
    }

    /** Поля data class, равные значению по умолчанию (Java-отражение: kotlin-reflect в проекте нет). */
    private fun <T : Any> fieldsAtDefault(value: T, default: T): List<String> =
        value.javaClass.declaredFields.filterNot { Modifier.isStatic(it.modifiers) }.onEach { it.isAccessible = true }
            .filter { it.get(value) == it.get(default) }.map { it.name }.sorted()
}
