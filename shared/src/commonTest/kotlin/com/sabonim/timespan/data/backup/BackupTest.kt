package com.sabonim.timespan.data.backup

import com.sabonim.timespan.data.files.systemFileSystem
import com.sabonim.timespan.data.files.touch
import com.sabonim.timespan.data.settings.PomodoroLength
import com.sabonim.timespan.data.settings.PomodoroSound
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.data.settings.TimerStyle
import com.sabonim.timespan.domain.model.ActivityDraft
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.model.DoNotDisturb
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.platform.audio.PomodoroMelody
import com.sabonim.timespan.testing.TestEnvironment
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import okio.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

/** Бэкап: всё уходит в файл и возвращается тем же; чужой или испорченный файл ничего не меняет. */
class BackupTest {

    private lateinit var env: TestEnvironment
    private lateinit var icons: Path
    private lateinit var backup: BackupRepository
    private val fs = systemFileSystem
    private val zone = TimeZone.of("Europe/Berlin")
    private val sticker = byteArrayOf(1, 2, 3, 4, 5)
    private val photo = byteArrayOf(9, 8, 7)
    private val desk = byteArrayOf(4, 4, 2)

    @BeforeTest
    fun setUp() = runTest {
        env = TestEnvironment(zone)
        icons = env.iconStore.dir.also { fs.createDirectories(it) }
        backup = BackupRepository(env.db, env.db.backupDao(), env.settings, env.notificationState, env.iconStore, env.iconUsage)
        write("mix.webp", sticker)
        write("me.jpg", photo)
        val ids = env.activities.createAll(
            listOf(
                env.draft("💼"),
                ActivityDraft("Микс", ActivityIcon.Sticker("mix.webp"), "pink", isSleep = false, needsSupport = true),
                ActivityDraft("Сон", ActivityIcon.Photo("me.jpg"), "indigo", isSleep = true, needsSupport = false),
                // Иконка пака — не файл: в бэкап картинкой не идёт
                ActivityDraft("Бег", ActivityIcon.Pack("run"), "green", isSleep = false, needsSupport = false, tracksStreak = true),
            ),
        )
        env.clock.set(env.at("2026-10-07T23:00"))
        env.tracking.switchTo(ids[2])
        env.clock.set(env.at("2026-10-08T07:00"))
        env.tracking.switchTo(ids[0])
        // Помодоро с паузой и законченным фокусом, потом ещё идущий
        env.pomodoro.start()
        env.clock.advance(5.minutes)
        env.pomodoro.pause()
        env.clock.advance(3.minutes)
        env.pomodoro.resume()
        env.clock.advance(20.minutes)
        env.pomodoro.current()
        env.clock.set(env.at("2026-10-08T12:00"))
        env.tracking.switchTo(ids[1])
        env.settings.setTimerStyle(TimerStyle.FLIP)
        env.settings.setPomodoroLength(PomodoroLength.FOCUS, 45)
        env.settings.setPomodoroSwitch(PomodoroSwitch.STRICT_MODE, true)
        write("desk.jpg", desk)
        env.settings.setPomodoroPicture("desk.jpg")
    }

    @AfterTest
    fun tearDown() = env.close()

    private fun write(name: String, bytes: ByteArray) {
        fs.write(icons / name) { write(bytes) }
    }

    private fun read(name: String): ByteArray = fs.read(icons / name) { readByteArray() }

    private suspend fun snapshot() = Triple(env.db.backupDao().activities(), env.db.backupDao().sessions(), env.db.backupDao().segments())

    private suspend fun roundTrip(): BackupFile = BackupCodec.decode(BackupCodec.encode(backup.export(env.clock.millis(), "ru", zone).file))

    private suspend fun restore(file: BackupFile) = backup.restore(backup.prepare(file, zone, env.clock.millis()))

    private suspend fun refusal(file: BackupFile): BackupException.Reason? = try {
        restore(file)
        null
    } catch (e: BackupException) {
        e.reason
    }

    @Test
    fun `everything comes back as it was - rows - pictures - settings - language`() = runTest {
        val before = snapshot()
        val file = roundTrip()
        assertEquals(file.language, "ru")

        // Всё поменялось после сохранения: новое дело, другие настройки, картинки
        env.activities.createAll(listOf(env.draft("🎸")))
        env.tracking.switchTo(env.db.backupDao().activities().last().id)
        env.settings.setTimerStyle(TimerStyle.WORDS)
        env.settings.setPomodoroLength(PomodoroLength.FOCUS, 25)
        env.settings.setWeekStart(DayOfWeek.WEDNESDAY) // не было в бэкапе — станет «по умолчанию»
        fs.delete(icons / "mix.webp")
        write("me.jpg", byteArrayOf(0))
        write("stale.png", byteArrayOf(9))
        // Свежий по часам приложения: восстановление убирает и «черновики» — история заменена целиком
        touch(icons / "stale.png", env.clock.millis())
        fs.delete(icons / "desk.jpg")
        env.settings.setPomodoroPicture(null)

        val report = restore(file)
        assertEquals(RestoreReport(), report)
        assertEquals(before, snapshot())
        assertContentEquals(sticker, read("mix.webp"))
        assertContentEquals(photo, read("me.jpg"), "a same-named picture is replaced")
        assertFalse(fs.exists(icons / "stale.png"), "a picture no activity uses is gone")
        assertContentEquals(desk, read("desk.jpg"), "the pomodoro picture comes back")
        val settings = env.settings.settings.first()
        assertEquals(TimerStyle.FLIP, settings.timerStyle)
        assertEquals(45, settings.pomodoro[PomodoroLength.FOCUS])
        assertTrue(settings.pomodoro[PomodoroSwitch.STRICT_MODE])
        assertEquals(settings.pomodoro.picture, "desk.jpg")
        assertNull(settings.weekStart)
    }

    @Test
    fun `the streak switch travels under the old field name and comes back`() = runTest {
        val text = BackupCodec.encode(backup.export(env.clock.millis(), "ru", zone).file)
        // Имя поля в файле прежнее: старая версия приложения прочитает новый бэкап
        assertTrue(text.contains("\"blocksApps\":true"))
        assertFalse(text.contains("tracksStreak"))
        val id = env.activities.observeAllNormal().first().single { it.name == "Бег" }.id
        env.activities.edit(id, { it.copy(tracksStreak = false) })
        assertTrue(env.activities.observeAllNormal().first().none { it.tracksStreak })
        restore(BackupCodec.decode(text))
        assertEquals(listOf("Бег"), env.activities.observeAllNormal().first().filter { it.tracksStreak }.map { it.name })
    }

    @Test
    fun `a pack icon is not a picture file - nothing missing - key comes back - unknown key is kept`() = runTest {
        val export = backup.export(env.clock.millis(), "ru", zone)
        assertEquals(0, export.missingIcons, "the pack key is not looked up as a file")
        assertEquals(setOf("mix.webp", "me.jpg", "desk.jpg"), export.file.icons.map { it.fileName }.toSet())
        // Ключ из более новой версии пака — допустим (нарисуется сердце), дело не теряется
        val newer = export.file.copy(activities = export.file.activities.map { if (it.iconType == "PACK") it.copy(iconValue = "rocket") else it })
        restore(BackupCodec.decode(BackupCodec.encode(newer)))
        val restored = env.activities.observeAllNormal().first().single { it.name == "Бег" }
        assertEquals(ActivityIcon.Pack("rocket"), restored.icon)
    }

    @Test
    fun `marks pointing at the old database are reset - old series not praised again`() = runTest {
        val file = roundTrip()
        env.notificationState.setDoNotDisturb(DoNotDisturb.UntilSwitch(777))
        env.notificationState.setEveningSummarySleep(888)
        restore(file)
        assertNull(env.notificationState.currentReminderState().doNotDisturb)
        assertNull(env.notificationState.eveningSummarySleep())
        val lastFocus = env.db.backupDao().segments().filter { it.phase.name == "FOCUS" }.maxOf { it.id }
        assertEquals(lastFocus, env.notificationState.praisedFocus.first())
    }

    @Test
    fun `not a backup - a newer format - told why`() = runTest {
        fun reason(block: () -> Unit): BackupException.Reason = try {
            block()
            error("must refuse")
        } catch (e: BackupException) {
            e.reason
        }
        assertEquals(BackupException.Reason.NOT_BACKUP, reason { BackupCodec.decode("""{"hello":"world"}""") })
        assertEquals(BackupException.Reason.NOT_BACKUP, reason { BackupCodec.decode("not json at all") })
        assertEquals(BackupException.Reason.NEWER, reason { BackupCodec.decode("""{"app":"timespan","format":99,"whatever":[]}""") })
    }

    @Test
    fun `a broken file of every kind is refused before anything is touched`() = runTest {
        val before = snapshot()
        val good = roundTrip()
        val freedom = good.activities.single { it.kind == "FREEDOM" }
        val first = good.sessions.first()
        val cases = mapOf(
            "two open sessions" to good.copy(sessions = good.sessions.map { it.copy(endMs = null) }),
            "no freedom" to good.copy(activities = good.activities - freedom),
            "two freedoms" to good.copy(activities = good.activities + freedom.copy(id = 9_999)),
            "duplicate activity ids" to good.copy(activities = good.activities + good.activities.first().copy(name = "x")),
            "session of a missing activity" to good.copy(sessions = good.sessions.map { it.copy(activityId = 9_999) }),
            "duplicate session ids" to good.copy(sessions = good.sessions + first.copy(startMs = first.startMs - 1)),
            "end before start" to good.copy(sessions = listOf(first.copy(endMs = first.startMs - 1)) + good.sessions.drop(1)),
            "overlapping sessions" to good.copy(sessions = good.sessions + first.copy(id = 9_999, startMs = first.startMs + 1)),
            "unknown icon type" to good.copy(activities = good.activities.map { if (it.iconType == "STICKER") it.copy(iconType = "GIF") else it }),
            "unknown phase" to good.copy(pomodoro = good.pomodoro.map { it.copy(phase = "NAP") }),
            "duplicate segment ids" to good.copy(pomodoro = good.pomodoro + good.pomodoro.first()),
            "path in a picture name" to good.copy(
                activities = good.activities.map { if (it.iconType == "STICKER") it.copy(iconValue = "../../escape.png") else it },
                icons = listOf(BackupIcon("../../escape.png", "AQI=")),
            ),
            "path in a pack icon key" to good.copy(
                activities = good.activities.map { if (it.iconType == "PACK") it.copy(iconValue = "../../escape") else it },
            ),
            "bad picture after a good one" to good.copy(icons = listOf(BackupIcon("new.png", "AQI="), BackupIcon("bad.png", "%%% not base64"))),
        )
        cases.forEach { (name, file) ->
            assertEquals(BackupException.Reason.BROKEN, refusal(file), name)
            assertEquals(before, snapshot(), name)
            assertContentEquals(sticker, read("mix.webp"), name)
            assertFalse(fs.exists(icons / "new.png"), name)
            assertFalse(fs.exists(env.dir / "escape.png"), name)
        }
    }

    @Test
    fun `restored a week later - the running activity and pomodoro end at the save - then freedom`() = runTest {
        env.pomodoro.start() // помодоро идёт: открытый отрезок
        val savedAt = env.clock.instant()
        val file = roundTrip()
        env.clock.advance(7.days)
        restore(file)
        val sessions = env.db.backupDao().sessions()
        val freedom = env.db.backupDao().activities().single { it.kind.name == "FREEDOM" }
        assertEquals(savedAt.toEpochMilliseconds(), sessions[sessions.size - 2].endMs)
        assertEquals(freedom.id, sessions.last().activityId)
        assertEquals(savedAt.toEpochMilliseconds(), sessions.last().startMs)
        assertNull(sessions.last().endMs)
        val last = env.db.backupDao().segments().last()
        assertEquals(savedAt.toEpochMilliseconds(), last.endMs)
        assertTrue(last.closesRun, "the series is over")
        assertEquals(PomodoroState.Idle, env.pomodoro.current())
    }

    @Test
    fun `restored a week later - a phase that waited for a tap does not come back`() = runTest {
        env.pomodoro.start()
        env.clock.advance(25.minutes)
        assertTrue(env.pomodoro.current() is PomodoroState.Awaiting)
        val file = roundTrip()
        env.clock.advance(7.days)
        restore(file)
        assertEquals(PomodoroState.Idle, env.pomodoro.current())
    }

    @Test
    fun `a time zone this phone does not know - the phone's zone - and the person is told`() = runTest {
        val good = roundTrip()
        val report = restore(good.copy(sessions = good.sessions.map { it.copy(zoneId = "Mars/Olympus") }))
        assertEquals(good.sessions.size, report.replacedZones)
        assertTrue(env.db.backupDao().sessions().all { it.zoneId == zone.id })
    }

    @Test
    fun `settings this version does not know are counted - the rest restored`() = runTest {
        val good = roundTrip()
        val odd = good.copy(
            settings = good.settings + listOf(
                BackupSetting("from_the_future", BackupSetting.STRING, "x"),
                BackupSetting("pomodoro_long_break_every", BackupSetting.INT, "abc"),
                BackupSetting("morning_prompt", "float", "1.0"),
            ),
        )
        val report = restore(odd)
        assertEquals(3, report.skippedSettings)
        assertEquals(TimerStyle.FLIP, env.settings.settings.first().timerStyle)
    }

    @Test
    fun `a format 1 file of an earlier version still restores`() = runTest {
        val text = FORMAT_1
        restore(BackupCodec.decode(text))
        assertEquals(listOf("", "Работа"), env.db.backupDao().activities().map { it.name })
        assertEquals(1, env.db.backupDao().sessions().size)
    }

    @Test
    fun `pomodoro picture file lost - the backup does not point at it - the person is told`() = runTest {
        fs.delete(icons / "desk.jpg")
        val export = backup.export(env.clock.millis(), "ru", zone)
        assertTrue(export.missingPicture)
        assertEquals(0, export.missingIcons) // картинки дел на месте — про дела не говорим
        assertTrue(export.file.settings.none { it.key == "pomodoro_picture" })
    }

    @Test
    fun `a picture setting without its file is dropped and counted - the rest restored`() = runTest {
        val good = roundTrip()
        env.settings.setPomodoroPicture(null)
        val report = restore(good.copy(icons = good.icons.filterNot { it.fileName == "desk.jpg" }))
        assertEquals(1, report.skippedSettings)
        assertNull(env.settings.settings.first().pomodoro.picture)
        assertEquals(TimerStyle.FLIP, env.settings.settings.first().timerStyle)
    }

    @Test
    fun `the same setting twice is refused - one would be checked - the other written`() = runTest {
        val good = roundTrip()
        val twice = good.copy(settings = good.settings + BackupSetting("pomodoro_picture", BackupSetting.STRING, "../x"))
        assertEquals(BackupException.Reason.BROKEN, refusal(twice))
    }

    @Test
    fun `sounds of an Android phone and its noise file - defaults here - the person is told to choose`() = runTest {
        assertEquals(RestoreReport(), restore(roundTrip()), "nothing phone-only - nothing to choose")

        // Мелодия iPhone — свой звук приложения, он есть на любом iPhone
        env.settings.setPomodoroSound(PomodoroSound.BREAK, PomodoroMelody.FLUTE.key)
        val own = roundTrip()
        env.settings.setPomodoroSound(PomodoroSound.BREAK, null)
        assertEquals(RestoreReport(), restore(own))
        assertEquals(PomodoroMelody.FLUTE.key, env.settings.current().pomodoro.sounds[PomodoroSound.BREAK])

        val android = own.copy(
            settings = own.settings.filterNot(SettingsRepository::isPomodoroSound) +
                BackupSetting("pomodoro_break_sound", BackupSetting.STRING, "content://media/internal/audio/media/42") +
                BackupSetting("pomodoro_noise", BackupSetting.STRING, "FILE"),
        )
        assertEquals(RestoreReport(soundsToChoose = true, noiseFileToChoose = true), restore(android))
        assertNull(env.settings.current().pomodoro.sounds[PomodoroSound.BREAK], "a foreign address is not kept")

        // Свой файл шума на этом телефоне уже выбран — о нём не просим
        env.settings.setNoiseFile("own-rain.mp3", "rain.mp3")
        assertEquals(RestoreReport(soundsToChoose = true), restore(android))
    }
}

/** Файл прежней версии Android-приложения, как есть. */
private const val FORMAT_1 = """
{"app":"timespan","format":1,"exportedAtMs":1791460800000,
"activities":[
{"id":1,"name":"","iconType":"EMOJI","iconValue":"🕊️","colorKey":"sky","sortOrder":-1,"kind":"FREEDOM","isSleep":false,"needsSupport":false,"blocksApps":false,"isArchived":false,"createdAtMs":0},
{"id":2,"name":"Работа","iconType":"EMOJI","iconValue":"💼","colorKey":"indigo","sortOrder":0,"kind":"NORMAL","isSleep":false,"needsSupport":true,"blocksApps":false,"isArchived":false,"createdAtMs":1791450000000}],
"sessions":[{"id":1,"activityId":2,"startMs":1791450000000,"endMs":null,"zoneId":"Europe/Berlin","logicalDay":20734}],
"pomodoro":[],
"settings":[{"key":"timer_style","type":"string","value":"WORDS"}],
"icons":[]}
"""
