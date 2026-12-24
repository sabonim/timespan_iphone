package com.sabonim.timespan.data.backup

import com.sabonim.timespan.core.Log
import com.sabonim.timespan.data.db.TimespanDatabase
import com.sabonim.timespan.data.db.dao.BackupDao
import com.sabonim.timespan.data.db.entity.ActivityEntity
import com.sabonim.timespan.data.db.entity.IconType
import com.sabonim.timespan.data.db.entity.PomodoroSegmentEntity
import com.sabonim.timespan.data.db.entity.SessionEntity
import com.sabonim.timespan.data.files.ICONS_DIR
import com.sabonim.timespan.data.files.IconStore
import com.sabonim.timespan.data.files.IconUsage
import com.sabonim.timespan.data.files.isSafeIconName
import com.sabonim.timespan.data.files.systemFileSystem
import com.sabonim.timespan.data.settings.NotificationStateRepository
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.model.ActivityKind
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.SegmentStatus
import com.sabonim.timespan.platform.audio.PomodoroMelody
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.datetime.IllegalTimeZoneException
import kotlinx.datetime.TimeZone
import okio.IOException
import okio.Path
import kotlin.io.encoding.Base64

/** Почему файл нельзя восстановить — словами для человека решает экран. */
class BackupException(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) {
    enum class Reason {
        /** Не бэкап Timespan (другой файл, испорчен JSON). */
        NOT_BACKUP,

        /** Слишком большой для бэкапа — выбрали видео или архив по ошибке. */
        TOO_BIG,

        /** Бэкап из более новой версии приложения — его формат этой версии не известен. */
        NEWER,

        /** Похоже на бэкап, но данные в нём противоречат себе. */
        BROKEN,
    }
}

/**
 * Файл, проверенный целиком и готовый к записи: строки БД, расшифрованные
 * картинки. Всё, что может не сойтись, уже не сошлось здесь — до первой записи.
 */
class PreparedBackup internal constructor(
    internal val activities: List<ActivityEntity>,
    internal val sessions: List<SessionEntity>,
    internal val segments: List<PomodoroSegmentEntity>,
    internal val icons: List<Pair<String, ByteArray>>,
    val settings: List<BackupSetting>,
    val language: String?,
    /** У скольких сессий пояс, которого этот телефон не знает (новые данные о поясах), — взят пояс телефона. */
    val replacedZones: Int,
    /** Настройки, отброшенные проверкой (картинка помодоро без своего файла), — человек узнает. */
    val droppedSettings: Int = 0,
)

/** Что вышло после записи истории: она уже заменена — остальное по шагам. */
data class RestoreReport(
    val skippedSettings: Int = 0,
    val replacedZones: Int = 0,
    val failed: Set<Step> = emptySet(),
    /** В файле мелодии помодоро с Android-телефона — на iPhone их нет, стоят мелодии по умолчанию. */
    val soundsToChoose: Boolean = false,
    /** Был выбран свой файл шума — его адрес в бэкап не входит. */
    val noiseFileToChoose: Boolean = false,
) {
    enum class Step { ICONS, MARKS, SETTINGS, DAYS, LANGUAGE }
}

/**
 * Сохранённое: файл; сколько картинок дел не нашлось (у этих дел будет сердце —
 * иконка по умолчанию); не нашлась картинка помодоро (в файле её нет — будет помидорка).
 */
data class Export(val file: BackupFile, val missingIcons: Int, val missingPicture: Boolean = false)

/**
 * Бэкап целиком (SPEC.md, «Данные»). Восстановление: [prepare] проверяет всё
 * до первой записи → картинки во временную папку → одна транзакция БД (не
 * удалась — временная папка убирается, и правда «ничего не изменено») → после
 * неё каждый шаг отдельно, сбой шага — в [RestoreReport], а не «ничего не
 * изменено».
 *
 * Перенесено с Android-версии (коммит `e9f6f3f`); формат файла общий, поэтому файл с Android-телефона читается здесь же.
 */
class BackupRepository(
    private val database: TimespanDatabase,
    private val dao: BackupDao,
    private val settings: SettingsRepository,
    private val state: NotificationStateRepository,
    private val icons: IconStore,
    private val usage: IconUsage,
) {
    private val fs = systemFileSystem
    private val iconsDir: Path get() = icons.dir

    /**
     * Снимок одной транзакцией: переключение из шторки посреди чтения не даст
     * сессию без её дела. Свой же файл сразу проверяется так же, как при
     * восстановлении: бэкап, который приложение потом не примет, не сохраняется.
     */
    suspend fun export(nowMs: Long, language: String?, deviceZone: TimeZone): Export {
        val (activities, sessions, segments) = database.withTransaction { Triple(dao.activities(), dao.sessions(), dao.segments()) }
        var exportedSettings = settings.exportBackup()
        val picture = SettingsRepository.pomodoroPictureIn(exportedSettings)
        // Всё, на что есть ссылки, — по тому же правилу, что уборка (IconUsage)
        val names = IconUsage.referenced(activities.filter { it.iconType.hasFile }.map { it.iconValue }, picture)
        val found = withContext(Dispatchers.IO) { names.filter { isSafeIconName(it) && fs.metadataOrNull(iconsDir / it)?.isRegularFile == true }.toSet() }
        val icons = withContext(Dispatchers.IO) {
            found.map { name -> BackupIcon(name, Base64.encode(fs.read(iconsDir / name) { readByteArray() })) }
        }
        // Картинки помодоро нет — в файл и ссылку на неё не кладём: после восстановления будет помидорка
        val missingPicture = picture != null && picture !in found
        if (missingPicture) exportedSettings = exportedSettings.filterNot(SettingsRepository::isPomodoroPicture)
        val missing = (names - found - listOfNotNull(picture)).size
        val file = BackupFile(
            exportedAtMs = nowMs,
            activities = activities.map { it.toBackup() },
            sessions = sessions.map { it.toBackup() },
            pomodoro = segments.map { it.toBackup() },
            settings = exportedSettings,
            icons = icons,
            language = language,
        )
        try {
            prepare(file, deviceZone, nowMs)
        } catch (e: BackupException) {
            throw IllegalStateException("own export does not pass validation", e)
        }
        return Export(file, missing, missingPicture)
    }

    /**
     * Файл не противоречит себе: иначе БД откажет на полпути, а человек не поймёт
     * почему. Восстанавливают позже, чем сохраняли ([nowMs]), — идущее дело и
     * помодоро кончаются в момент сохранения, дальше «Свобода» (решение
     * пользователя: время между сохранением и восстановлением не отслеживалось).
     */
    fun prepare(file: BackupFile, deviceZone: TimeZone, nowMs: Long): PreparedBackup {
        if (file.app != BackupFile.APP) throw BackupException(BackupException.Reason.NOT_BACKUP)
        if (file.format > BackupFile.FORMAT) throw BackupException(BackupException.Reason.NEWER)
        try {
            val activities = file.activities.map { it.toEntity() }
            val activityIds = activities.map { it.id }.toSet()
            broken(activityIds.size == activities.size, "activity ids")
            broken(activities.count { it.kind == ActivityKind.FREEDOM } == 1, "freedom")
            broken(
                activities.all {
                    when {
                        it.iconType.hasFile -> isSafeIconName(it.iconValue)
                        // Незнакомый пакету ключ (бэкап новее) допустим — нарисуется сердце
                        it.iconType == IconType.PACK -> ActivityIcon.isPackKey(it.iconValue)
                        else -> true
                    }
                },
                "icon names",
            )

            var replacedZones = 0
            val sessions = file.sessions.sortedWith(compareBy({ it.startMs }, { it.id })).map { session ->
                val zone = try {
                    TimeZone.of(session.zoneId).id
                } catch (_: IllegalTimeZoneException) {
                    replacedZones++
                    deviceZone.id
                }
                session.toEntity().copy(zoneId = zone)
            }
            broken(sessions.map { it.id }.toSet().size == sessions.size, "session ids")
            broken(sessions.all { it.activityId in activityIds }, "session activity")
            broken(sessions.all { it.endMs == null || it.endMs >= it.startMs }, "session order")
            // Инвариант трекинга: без пересечений, идущая — только последняя
            broken(sessions.zipWithNext().all { (a, b) -> a.endMs != null && a.endMs <= b.startMs }, "sessions overlap")

            val segments = file.pomodoro.sortedBy { it.id }.map { it.toEntity() }
            broken(segments.map { it.id }.toSet().size == segments.size, "segment ids")
            broken(segments.count { it.endMs == null } <= 1, "open segments")
            broken(segments.all { it.lengthMs > 0 && (it.endMs == null || it.endMs >= it.startMs) }, "segment times")

            // Два значения одной настройки: проверили бы одно, а записалось другое
            broken(file.settings.map { it.key }.toSet().size == file.settings.size, "setting keys")
            val icons = file.icons.map { icon ->
                broken(isSafeIconName(icon.fileName), "icon file name")
                icon.fileName to Base64.decode(icon.base64)
            }
            // Картинка помодоро — только вместе со своим файлом; иначе настройка отброшена, человек узнает
            val picture = SettingsRepository.pomodoroPictureIn(file.settings)
            val pictureOk = picture == null || (isSafeIconName(picture) && icons.any { it.first == picture })
            val restoredSettings = if (pictureOk) file.settings else file.settings.filterNot(SettingsRepository::isPomodoroPicture)
            val freedom = activities.single { it.kind == ActivityKind.FREEDOM }
            return PreparedBackup(
                activities = activities,
                sessions = closeAtExport(sessions, freedom.id, file.exportedAtMs, nowMs, deviceZone),
                segments = stopAtExport(segments, file.exportedAtMs, nowMs),
                icons = icons,
                settings = restoredSettings,
                language = file.language,
                replacedZones = replacedZones,
                droppedSettings = if (pictureOk) 0 else 1,
            )
        } catch (e: IllegalArgumentException) {
            // Незнакомое имя (valueOf), испорченный Base64
            throw BackupException(BackupException.Reason.BROKEN, e)
        }
    }

    /** Идущее дело кончается в момент сохранения, с него до «сейчас» — «Свобода» (день пересчитает DayAssigner). */
    private fun closeAtExport(sessions: List<SessionEntity>, freedomId: Long, exportedAt: Long, now: Long, zone: TimeZone): List<SessionEntity> {
        val open = sessions.lastOrNull()?.takeIf { it.endMs == null } ?: return sessions
        if (now <= exportedAt) return sessions
        val end = maxOf(exportedAt, open.startMs)
        val free = SessionEntity(
            id = sessions.maxOf { it.id } + 1,
            activityId = freedomId,
            startMs = end,
            endMs = null,
            zoneId = zone.id,
            logicalDay = open.logicalDay,
        )
        return sessions.dropLast(1) + open.copy(endMs = end) + free
    }

    /** Идущий отрезок помодоро — остановлен в момент сохранения; серия закончена, даже если ждала кнопки. */
    private fun stopAtExport(segments: List<PomodoroSegmentEntity>, exportedAt: Long, now: Long): List<PomodoroSegmentEntity> {
        if (now <= exportedAt) return segments
        val lastId = segments.maxOfOrNull { it.id }
        return segments.map { segment ->
            if (segment.endMs != null) return@map if (segment.id == lastId) segment.copy(closesRun = true) else segment
            val end = maxOf(exportedAt, segment.startMs)
            val paused = segment.pausedMs + (segment.pausedAtMs?.let { (end - it).coerceAtLeast(0) } ?: 0)
            segment.copy(endMs = end, status = SegmentStatus.STOPPED, closesRun = true, pausedAtMs = null, pausedMs = paused)
        }
    }

    /** Заменить всё данными из проверенного файла. */
    suspend fun restore(prepared: PreparedBackup): RestoreReport {
        val incoming = checkNotNull(iconsDir.parent) / "$ICONS_DIR-incoming"
        try {
            withContext(Dispatchers.IO) {
                fs.deleteRecursively(incoming, mustExist = false)
                fs.createDirectories(incoming)
                prepared.icons.forEach { (name, bytes) -> fs.write(incoming / name) { write(bytes) } }
            }
            database.withTransaction {
                dao.deleteSegments()
                dao.deleteSessions()
                dao.deleteActivities()
                dao.insertActivities(prepared.activities)
                dao.insertSessions(prepared.sessions)
                dao.insertSegments(prepared.segments)
            }
        } catch (e: Exception) {
            withContext(NonCancellable + Dispatchers.IO) {
                try {
                    fs.deleteRecursively(incoming, mustExist = false)
                } catch (cleanup: IOException) {
                    // Главный сбой — [e]; временную папку очистит следующее восстановление
                    Log.w(TAG, "incoming icons not deleted", cleanup)
                }
            }
            throw e
        }
        // Мелодии Android — адреса звуков того телефона, здесь таких нет: не записываем, человек выберет заново.
        // Мелодии iPhone — ключи своих звуков, они есть на любом iPhone
        val (foreignSounds, ownSettings) = prepared.settings.partition { SettingsRepository.isPomodoroSound(it) && it.value !in MELODIES }
        // История заменена. Дальше — каждый шаг сам по себе
        val failed = mutableSetOf<RestoreReport.Step>()
        var skipped = 0
        // Картинки и настройка картинки помодоро — одним изменением ссылок (IconUsage): смена
        // картинки в это же время не потеряет файл
        usage.changing {
            step(failed, RestoreReport.Step.ICONS) {
                install(
                    incoming,
                    IconUsage.referenced(
                        prepared.activities.filter { it.iconType.hasFile }.map { it.iconValue },
                        SettingsRepository.pomodoroPictureIn(prepared.settings),
                    ),
                )
            }
            // «Похвала за серию уже была» — до последнего фокуса из файла: давняя серия не похвалится заново
            val maxFocus = prepared.segments.filter { it.phase == PomodoroPhase.FOCUS }.maxOfOrNull { it.id }
            step(failed, RestoreReport.Step.MARKS) { state.resetAfterRestore(maxFocus) }
            step(failed, RestoreReport.Step.SETTINGS) { skipped = settings.restoreBackup(ownSettings) }
        }
        // Настройки не записались — о мелодиях молчим: сообщение и так скажет, что настройки не восстановлены
        val settingsRestored = RestoreReport.Step.SETTINGS !in failed
        val noiseFileToChoose = settingsRestored && SettingsRepository.hasNoiseFileIn(prepared.settings) && !noiseFileKept()
        return RestoreReport(
            skippedSettings = skipped + prepared.droppedSettings,
            replacedZones = prepared.replacedZones,
            failed = failed,
            soundsToChoose = settingsRestored && foreignSounds.isNotEmpty(),
            noiseFileToChoose = noiseFileToChoose,
        )
    }

    private suspend fun step(failed: MutableSet<RestoreReport.Step>, step: RestoreReport.Step, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "restore step $step failed", e)
            failed += step
        }
    }

    /**
     * Свой файл шума на телефоне остался после восстановления. Не прочиталось — считаем, что нет:
     * лишняя просьба выбрать файл лучше, чем молча не играющий шум.
     */
    private suspend fun noiseFileKept(): Boolean = try {
        settings.hasNoiseFile()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "noise file check failed", e)
        false
    }

    private fun broken(ok: Boolean, what: String) {
        if (!ok) throw BackupException(BackupException.Reason.BROKEN, IllegalStateException(what))
    }

    private companion object {
        const val TAG = "Timespan"
        val MELODIES = PomodoroMelody.entries.map { it.key }.toSet()
    }
}

private fun ActivityEntity.toBackup() = BackupActivity(
    id = id,
    name = name,
    iconType = iconType.name,
    iconValue = iconValue,
    colorKey = colorKey,
    sortOrder = sortOrder,
    kind = kind.name,
    isSleep = isSleep,
    needsSupport = needsSupport,
    tracksStreak = tracksStreak,
    isArchived = isArchived,
    createdAtMs = createdAtMs,
)

private fun BackupActivity.toEntity() = ActivityEntity(
    id = id,
    name = name,
    iconType = IconType.valueOf(iconType),
    iconValue = iconValue,
    colorKey = colorKey,
    sortOrder = sortOrder,
    kind = ActivityKind.valueOf(kind),
    isSleep = isSleep,
    needsSupport = needsSupport,
    tracksStreak = tracksStreak,
    isArchived = isArchived,
    createdAtMs = createdAtMs,
)

private fun SessionEntity.toBackup() = BackupSession(id, activityId, startMs, endMs, zoneId, logicalDay)

private fun BackupSession.toEntity() = SessionEntity(id = id, activityId = activityId, startMs = startMs, endMs = endMs, zoneId = zoneId, logicalDay = logicalDay)

private fun PomodoroSegmentEntity.toBackup() =
    BackupSegment(id, runStartMs, phase.name, cycle, startMs, lengthMs, pausedMs, pausedAtMs, endMs, status.name, closesRun)

private fun BackupSegment.toEntity() = PomodoroSegmentEntity(
    id = id,
    runStartMs = runStartMs,
    phase = PomodoroPhase.valueOf(phase),
    cycle = cycle,
    startMs = startMs,
    lengthMs = lengthMs,
    pausedMs = pausedMs,
    pausedAtMs = pausedAtMs,
    endMs = endMs,
    status = SegmentStatus.valueOf(status),
    closesRun = closesRun,
)
