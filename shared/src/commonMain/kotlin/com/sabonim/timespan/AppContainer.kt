package com.sabonim.timespan

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.sabonim.timespan.core.Log
import com.sabonim.timespan.core.time.AppClock
import com.sabonim.timespan.core.time.LiveZoneClock
import com.sabonim.timespan.core.ui.AppForeground
import com.sabonim.timespan.core.ui.FreedomName
import com.sabonim.timespan.core.ui.PomodoroOverlay
import com.sabonim.timespan.core.ui.PraiseOverlay
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.core.ui.components.PackSvgs
import com.sabonim.timespan.data.backup.BackupRepository
import com.sabonim.timespan.data.db.TimespanDatabase
import com.sabonim.timespan.data.files.ICONS_DIR
import com.sabonim.timespan.data.files.IconStore
import com.sabonim.timespan.data.files.IconUsage
import com.sabonim.timespan.data.repo.ActivityRepository
import com.sabonim.timespan.data.repo.PomodoroStore
import com.sabonim.timespan.data.repo.SessionRepository
import com.sabonim.timespan.data.repo.SessionStore
import com.sabonim.timespan.data.repo.StatsRepository
import com.sabonim.timespan.data.settings.NotificationStateRepository
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.domain.pomodoro.PomodoroService
import com.sabonim.timespan.domain.tracking.TrackingService
import com.sabonim.timespan.feature.tracker.AppOpenController
import com.sabonim.timespan.platform.audio.NoAudio
import com.sabonim.timespan.platform.audio.PhoneAudio
import com.sabonim.timespan.platform.backup.BackupService
import com.sabonim.timespan.platform.icons.IconImages
import com.sabonim.timespan.platform.noise.NoiseController
import com.sabonim.timespan.platform.noise.NoiseFiles
import com.sabonim.timespan.platform.notifications.LiveActivityPort
import com.sabonim.timespan.platform.notifications.NoLiveActivity
import com.sabonim.timespan.platform.notifications.NoNotifications
import com.sabonim.timespan.platform.notifications.NotificationAccess
import com.sabonim.timespan.platform.notifications.NotificationActionHandler
import com.sabonim.timespan.platform.notifications.NotificationSystem
import com.sabonim.timespan.platform.notifications.PomodoroAlerts
import com.sabonim.timespan.platform.sync.BackgroundTime
import com.sabonim.timespan.platform.sync.SystemSync
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.backup_restore_interrupted
import com.sabonim.timespan.resources.error_days_recompute_failed
import com.sabonim.timespan.resources.settings_reset_notice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okio.Path

/** Папка готового файла бэкапа, пока его не забрало окно «Файлы». */
private const val BACKUP_DIR = "backup"

/** Папка шума: свой файл человека и посчитанный готовый шум. */
private const val NOISE_DIR = "noise"

/**
 * Связывание частей приложения — вручную, без Koin (решение блока 2): частей около двадцати, все
 * живут столько же, сколько приложение, и создаются один раз здесь. Так нет ещё одной библиотеки,
 * которую надо сверять с нашей версией Kotlin, а ошибка связывания видна при сборке, а не при запуске.
 * На Android то же делал Hilt (core/di). Экраны получают ViewModel через `viewModel { … }` с частями отсюда.
 */
class AppContainer(
    val db: TimespanDatabase,
    dataStore: DataStore<Preferences>,
    /** Папка файлов приложения: в ней папка картинок дел. */
    filesDir: Path,
    val clock: AppClock = LiveZoneClock,
    /** Уведомления и живой таймер системы; в тестах — пустые. */
    notificationSystem: NotificationSystem = NoNotifications,
    liveActivity: LiveActivityPort = NoLiveActivity,
    val audio: PhoneAudio = NoAudio,
    backgroundTime: BackgroundTime = BackgroundTime { {} },
) {
    /** Как ApplicationScope Android-версии: наблюдатели уровня приложения. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings = SettingsRepository(dataStore)
    val notificationState = NotificationStateRepository(dataStore)
    val iconStore = IconStore(filesDir / ICONS_DIR, clock)
    val iconUsage = IconUsage(iconStore, db.activityDao(), settings)
    val activities = ActivityRepository(db, db.activityDao(), db.sessionDao(), clock, iconUsage)
    val sessions = SessionRepository(db.sessionDao())
    val stats = StatsRepository(db.sessionDao(), db.pomodoroDao(), settings, clock)
    val tracking = TrackingService(SessionStore(db, db.sessionDao()), activities, settings, clock)

    val foreground = AppForeground()
    val messages = UserMessages()
    val praise = PraiseOverlay()
    val pomodoroOverlay = PomodoroOverlay()
    val iconImages = IconImages(iconStore)
    val noiseFiles = NoiseFiles(filesDir / NOISE_DIR)
    val noise = NoiseController(audio, noiseFiles, foreground, messages, scope)
    val pomodoro = PomodoroService(
        PomodoroStore(db, db.pomodoroDao()), settings,
        PomodoroAlerts(settings, notificationState, foreground, pomodoroOverlay, audio, messages, clock),
        notificationState, clock,
    )
    val notificationAccess = NotificationAccess(notificationSystem, foreground)
    val freedomName = FreedomName(activities)
    private val appOpen = AppOpenController(tracking, messages, foreground, freedomName, scope)
    val systemSync = SystemSync(
        sessions, stats, activities, settings, notificationState, foreground, notificationAccess,
        notificationSystem, liveActivity, pomodoro, noise, backgroundTime, messages, clock, scope,
    )
    val notificationActions = NotificationActionHandler(tracking, activities, pomodoro, notificationSystem, systemSync, messages)
    val backup = BackupService(
        filesDir / BACKUP_DIR,
        BackupRepository(db, db.backupDao(), settings, notificationState, iconStore, iconUsage),
        notificationState, tracking, systemSync, messages, freedomName, backgroundTime, clock, scope,
    )

    private var started = false

    /** Как TimespanApp.onCreate Android-версии: один раз при запуске. */
    fun start() {
        if (started) return
        started = true
        appOpen.start()
        systemSync.start()
        scope.launch { PackSvgs.preload() }
        scope.launch {
            try {
                tracking.recomputeIfRulesChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Не пересчиталось — человек узнаёт (беда с данными видна); попробуем при следующем запуске
                messages.reportError(Res.string.error_days_recompute_failed, e)
            }
        }
        scope.launch {
            try {
                // Настройки сброшены из-за испорченного файла — сказать. Картинка помодоро при этом
                // уходит вместе с остальными лишними: ссылка на неё пропала, вернуть её нечем
                if (settings.takeResetNotice()) messages.inform(Res.string.settings_reset_notice)
                if (notificationState.takeRestoreUnfinished()) messages.inform(Res.string.backup_restore_interrupted)
                iconUsage.sweep()
                noiseFiles.sweep(settings.current().pomodoro.noiseFile)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Лишние картинки ничему не мешают — попробуем при следующем запуске
                Log.w("Timespan", "icon files not swept", e)
            }
        }
    }
}
