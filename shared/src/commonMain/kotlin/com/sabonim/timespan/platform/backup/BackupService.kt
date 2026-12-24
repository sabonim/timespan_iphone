package com.sabonim.timespan.platform.backup

import com.sabonim.timespan.core.Log
import com.sabonim.timespan.core.time.AppClock
import com.sabonim.timespan.core.time.Digits
import com.sabonim.timespan.core.ui.AppLanguage
import com.sabonim.timespan.core.ui.FreedomName
import com.sabonim.timespan.core.ui.LanguageController
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.core.ui.resourceLanguageTag
import com.sabonim.timespan.core.ui.spokenLocale
import com.sabonim.timespan.data.backup.BackupCodec
import com.sabonim.timespan.data.backup.BackupException
import com.sabonim.timespan.data.backup.BackupRepository
import com.sabonim.timespan.data.backup.Export
import com.sabonim.timespan.data.backup.RestoreReport
import com.sabonim.timespan.data.files.systemFileSystem
import com.sabonim.timespan.data.settings.NotificationStateRepository
import com.sabonim.timespan.domain.tracking.TrackingService
import com.sabonim.timespan.platform.sync.BackgroundTime
import com.sabonim.timespan.platform.sync.SystemSync
import com.sabonim.timespan.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import okio.IOException
import okio.Path
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/** Готовый файл бэкапа во временной папке: его осталось положить туда, куда укажет человек. */
class SavedBackup(val path: Path, internal val export: Export)

/**
 * Бэкап в файл и из файла, который человек выбрал сам в окне «Файлы» (BackupPicker). Данные уходят с
 * телефона только так — по кнопке, в место, которое выбрал человек.
 *
 * Отличие от Android: там окно давало адрес, и приложение писало в него само. Окно iPhone копирует готовый
 * файл, поэтому сначала файл ([prepareFile]), потом окно, потом ответ — [saved] или [discard].
 *
 * Восстановление идёт в области приложения, а не экрана: ушли с настроек посреди
 * восстановления — оно всё равно доходит до конца и говорит, чем кончилось. [background] просит iPhone
 * не усыплять приложение, пока оно идёт.
 */
class BackupService(
    /** Своя папка для готового файла: перед каждым сохранением очищается. */
    private val outDir: Path,
    private val repository: BackupRepository,
    private val state: NotificationStateRepository,
    private val tracking: TrackingService,
    private val sync: SystemSync,
    private val messages: UserMessages,
    private val freedomName: FreedomName,
    private val background: BackgroundTime,
    private val clock: AppClock,
    private val scope: CoroutineScope,
) {
    private val fs = systemFileSystem
    private val _busy = MutableStateFlow(false)

    /** Идёт сохранение или восстановление — второе не начинать. */
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /**
     * Имя файла: «timespan-2026-10-10_16-53.json» — с временем (решение пользователя), чтобы
     * несколько бэкапов за день различались. Без двоеточий: часть облаков их в именах не принимает.
     */
    fun suggestedName(): String {
        val now = clock.instant().toLocalDateTime(clock.zone)
        fun two(n: Int) = n.toString().padStart(2, '0')
        return "$FILE_PREFIX${now.year}-${two(now.month.number)}-${two(now.day)}_${two(now.hour)}-${two(now.minute)}$FILE_SUFFIX"
    }

    /** Собрать всё в файл. null — не вышло (человеку уже сказано) или другое сохранение ещё идёт. */
    suspend fun prepareFile(): SavedBackup? {
        if (!_busy.compareAndSet(expect = false, update = true)) return null
        return try {
            withContext(Dispatchers.Default) { export() }
        } finally {
            _busy.value = false
        }
    }

    private suspend fun export(): SavedBackup? {
        val export = try {
            repository.export(clock.millis(), LanguageController.current().tag.ifEmpty { null }, clock.zone)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            messages.reportError(Res.string.error_backup_export_failed, e)
            return null
        }
        return try {
            val text = BackupCodec.encode(export.file)
            withContext(Dispatchers.IO) {
                fs.deleteRecursively(outDir, mustExist = false)
                fs.createDirectories(outDir)
                val path = outDir / suggestedName()
                fs.write(path) { writeUtf8(text) }
                SavedBackup(path, export)
            }
        } catch (e: IOException) {
            messages.reportError(Res.string.error_backup_export_failed, e)
            null
        }
    }

    /** Окно «Файлы» положило копию на место: сказать об этом, свою копию убрать. */
    fun saved(backup: SavedBackup) {
        val export = backup.export
        when {
            export.missingIcons > 0 ->
                messages.inform(Res.string.backup_saved_missing_icons, Digits.of(export.missingIcons, spokenLocale(resourceLanguageTag())))
            !export.missingPicture -> messages.inform(Res.string.backup_saved)
        }
        if (export.missingPicture) messages.inform(Res.string.backup_saved_missing_picture)
        discard(backup.path)
    }

    /** Файл больше не нужен (передумали, уже прочитан). Не удалился — не беда: он в папке приложения. */
    fun discard(path: Path) {
        scope.launch(Dispatchers.IO) { delete(path) }
    }

    private fun delete(path: Path) {
        try {
            fs.delete(path, mustExist = false)
        } catch (e: IOException) {
            Log.w(TAG, "backup copy not deleted", e)
        }
    }

    /** Заменить всё данными из файла ([picked] — временная копия от окна «Файлы»); уведомления — по новой истории. */
    fun restore(picked: Path) {
        if (!_busy.compareAndSet(expect = false, update = true)) return
        scope.launch {
            val release = background.hold()
            try {
                restoreFrom(picked)
            } finally {
                release()
                _busy.value = false
            }
        }
    }

    private suspend fun restoreFrom(picked: Path) {
        val prepared = try {
            repository.prepare(BackupCodec.decode(read(picked)), clock.zone, clock.millis())
        } catch (e: BackupException) {
            // Файл не тот — это не сбой приложения: сказать, что не так с файлом
            messages.inform(reasonText(e.reason))
            return
        } catch (e: IOException) {
            messages.reportError(Res.string.error_backup_unreadable, e)
            return
        }
        markUnfinished(true)
        val report = try {
            repository.restore(prepared)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            markUnfinished(false)
            messages.reportError(Res.string.error_backup_restore_failed, e)
            return
        }
        sync.historyReplaced()
        val failed = report.failed.toMutableSet()
        // Логический день — по границе дня из восстановленных настроек (одно правило — DayAssigner)
        try {
            tracking.recomputeAllDays()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "days not recomputed after restore", e)
            failed += RestoreReport.Step.DAYS
        }
        // Забытый сон из старой копии — по «Норме сна» из неё же; не вышло — своё сообщение, повтор при входе
        try {
            tracking.trimForgottenSleep()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            messages.reportError(Res.string.error_sleep_trim_failed, e, freedomName.get())
        }
        try {
            applyLanguage(prepared.language)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "language not restored", e)
            failed += RestoreReport.Step.LANGUAGE
        }
        markUnfinished(false)
        sync.syncNowReporting()
        tell(report.copy(failed = failed))
    }

    /** Приложение могут закрыть посреди восстановления — тогда об этом скажет следующий запуск (AppContainer). */
    private suspend fun markUnfinished(unfinished: Boolean) {
        try {
            state.setRestoreUnfinished(unfinished)
        } catch (e: IOException) {
            // Отметка — только для сообщения, восстановлению не мешает
            Log.w(TAG, "restore mark not written", e)
        }
    }

    /** Не больше [MAX_BYTES]: выбрали по ошибке видео — отказ, а не нехватка памяти и падение. */
    private suspend fun read(picked: Path): String = withContext(Dispatchers.IO) {
        try {
            val size = fs.metadata(picked).size ?: throw IOException("backup size unknown")
            if (size > MAX_BYTES) throw BackupException(BackupException.Reason.TOO_BIG)
            fs.read(picked) { readUtf8() }
        } finally {
            delete(picked)
        }
    }

    private suspend fun applyLanguage(tag: String?) {
        val language = AppLanguage.entries.firstOrNull { it.tag == (tag ?: "") } ?: return
        if (language == LanguageController.current()) return
        withContext(Dispatchers.Main) { LanguageController.set(language) }
    }

    /** Итог одним сообщением: всё ли, с какими оговорками, что не удалось после записи истории. */
    private suspend fun tell(report: RestoreReport) {
        if (report.failed.isNotEmpty()) {
            val parts = report.failed.sorted().map { getString(partText(it)) }.joinToString(getString(Res.string.list_separator))
            // Сбой виден человеку — сообщением с тем, что именно не удалось; в лог — какие шаги
            Log.w(TAG, "restore steps failed: ${report.failed}")
            messages.inform(Res.string.backup_restored_partial, parts)
            return
        }
        val notes = buildList {
            if (report.skippedSettings > 0) add(getString(Res.string.backup_note_settings))
            if (report.replacedZones > 0) {
                val count = Digits.of(report.replacedZones, spokenLocale(resourceLanguageTag()))
                add(getPluralString(Res.plurals.backup_note_zones, report.replacedZones, count))
            }
            when {
                report.soundsToChoose && report.noiseFileToChoose -> add(getString(Res.string.backup_note_sounds_and_noise))
                report.soundsToChoose -> add(getString(Res.string.backup_note_sounds))
                report.noiseFileToChoose -> add(getString(Res.string.backup_note_noise))
            }
        }
        if (notes.isEmpty()) messages.inform(Res.string.backup_restored) else messages.inform(Res.string.backup_restored_notes, notes.joinToString(" "))
    }

    private fun reasonText(reason: BackupException.Reason): StringResource = when (reason) {
        BackupException.Reason.NOT_BACKUP -> Res.string.backup_not_backup
        BackupException.Reason.TOO_BIG -> Res.string.backup_too_big
        BackupException.Reason.NEWER -> Res.string.backup_newer
        BackupException.Reason.BROKEN -> Res.string.backup_broken
    }

    private fun partText(step: RestoreReport.Step): StringResource = when (step) {
        RestoreReport.Step.ICONS -> Res.string.backup_part_icons
        RestoreReport.Step.MARKS -> Res.string.backup_part_marks
        RestoreReport.Step.SETTINGS -> Res.string.backup_part_settings
        RestoreReport.Step.DAYS -> Res.string.backup_part_days
        RestoreReport.Step.LANGUAGE -> Res.string.backup_part_language
    }

    private companion object {
        const val FILE_PREFIX = "timespan-"
        const val FILE_SUFFIX = ".json"
        const val TAG = "Timespan"

        /** Бэкап с картинками-иконками умещается с запасом; больше — точно не наш файл. */
        const val MAX_BYTES = 50L * 1024 * 1024
    }
}
