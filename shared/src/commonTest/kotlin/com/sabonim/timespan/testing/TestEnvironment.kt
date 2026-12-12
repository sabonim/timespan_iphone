package com.sabonim.timespan.testing

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.RoomDatabase
import androidx.room.execSQL
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import com.sabonim.timespan.core.time.AppClock
import com.sabonim.timespan.data.db.TimespanDatabase
import com.sabonim.timespan.data.db.entity.SessionEntity
import com.sabonim.timespan.data.files.IconStore
import com.sabonim.timespan.data.files.IconUsage
import com.sabonim.timespan.data.repo.ActivityRepository
import com.sabonim.timespan.data.repo.PomodoroStore
import com.sabonim.timespan.data.repo.SessionRepository
import com.sabonim.timespan.data.repo.SessionStore
import com.sabonim.timespan.data.repo.StatsRepository
import com.sabonim.timespan.data.settings.NotificationStateRepository
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.domain.model.ActivityDraft
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.pomodoro.PomodoroService
import com.sabonim.timespan.domain.pomodoro.PomodoroTransition
import com.sabonim.timespan.domain.tracking.TrackingService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Duration
import kotlin.time.Instant

/** БД в памяти для тестов: на каждой платформе свой построитель Room. */
expect fun inMemoryDatabaseBuilder(): RoomDatabase.Builder<TimespanDatabase>

/** Новая пустая временная папка. */
expect fun newTempDir(): okio.Path

/** Часы для тестов: время и пояс меняются только вручную (как переезд в другой пояс). */
class MutableClock(private var now: Instant, private val baseZone: TimeZone) : AppClock() {
    /** Пояс телефона сменился (перелёт). */
    var zoneOverride: TimeZone? = null

    override val zone: TimeZone get() = zoneOverride ?: baseZone
    override fun instant(): Instant = now

    fun advance(by: Duration) {
        now += by
    }

    fun set(instant: Instant) {
        now = instant
    }
}

/**
 * Настоящая БД (той же фабрикой, что в приложении, — с триггерами и «Свободой»),
 * настоящие репозитории и ручные часы. Закрывать через [close].
 * Как TestEnvironment Android-версии, без системных частей (уведомления, звук) — их нет до блоков 5–6.
 */
class TestEnvironment(val zone: TimeZone = TimeZone.of("Europe/Moscow")) : AutoCloseable {
    val dir: okio.Path = newTempDir()
    val clock = MutableClock(LocalDateTime.parse("2026-10-08T09:00").toInstant(zone), zone)
    val db: TimespanDatabase = TimespanDatabase.create(inMemoryDatabaseBuilder())
    private val storeScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /** Как ApplicationScope в приложении: живёт до [close]. */
    val scope: CoroutineScope get() = storeScope
    val dataStore = PreferenceDataStoreFactory.createWithPath(scope = storeScope) { dir.resolve("settings.preferences_pb") }
    val settings = SettingsRepository(dataStore)
    val iconStore = IconStore(dir.resolve("files").resolve("icons"), clock)
    val iconUsage = IconUsage(iconStore, db.activityDao(), settings)
    val activities = ActivityRepository(db, db.activityDao(), db.sessionDao(), clock, iconUsage)
    val sessions = SessionRepository(db.sessionDao())
    val tracking = TrackingService(SessionStore(db, db.sessionDao()), activities, settings, clock)
    val notificationState = NotificationStateRepository(dataStore)

    /** Сигналы конца фазы помодоро записываются — тесты видят, что фаза закрылась. */
    val pomodoroSignals = mutableListOf<PomodoroTransition>()
    val pomodoroStore = PomodoroStore(db, db.pomodoroDao())
    val pomodoro = PomodoroService(pomodoroStore, settings, { transition -> pomodoroSignals += transition }, notificationState, clock)
    val stats = StatsRepository(db.sessionDao(), db.pomodoroDao(), settings, clock)

    fun at(local: String): Instant = LocalDateTime.parse(local).toInstant(zone)

    fun draft(emoji: String, isSleep: Boolean = false) =
        ActivityDraft(name = emoji, icon = ActivityIcon.Emoji(emoji), colorKey = "indigo", isSleep = isSleep, needsSupport = false)

    /** Сырые строки `sessions` по порядку начала — проверять то, что реально лежит в БД. */
    suspend fun sessions(): List<SessionEntity> = db.useReaderConnection { connection ->
        connection.usePrepared("SELECT id, activityId, startMs, endMs, zoneId, logicalDay FROM sessions ORDER BY startMs, id") { st ->
            buildList {
                while (st.step()) {
                    add(
                        SessionEntity(
                            id = st.getLong(0),
                            activityId = st.getLong(1),
                            startMs = st.getLong(2),
                            endMs = if (st.isNull(3)) null else st.getLong(3),
                            zoneId = st.getText(4),
                            logicalDay = st.getLong(5),
                        ),
                    )
                }
            }
        }
    }

    suspend fun execSql(sql: String) = db.useWriterConnection { it.execSQL(sql) }

    override fun close() {
        db.close()
        storeScope.cancel()
    }
}

/**
 * Дождаться условия в реальном времени: Room и DataStore работают в своих
 * потоках, виртуальное время runTest их не ускоряет.
 */
suspend fun <T> awaitReal(block: suspend () -> T): T =
    withContext(Dispatchers.Default) { withTimeout(5_000) { block() } }
