package com.sabonim.timespan.data.db

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.immediateTransaction
import androidx.room.migration.Migration
import androidx.room.useWriterConnection
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.sabonim.timespan.data.db.dao.ActivityDao
import com.sabonim.timespan.data.db.dao.BackupDao
import com.sabonim.timespan.data.db.dao.PomodoroDao
import com.sabonim.timespan.data.db.dao.SessionDao
import com.sabonim.timespan.data.db.entity.ActivityEntity
import com.sabonim.timespan.data.db.entity.PomodoroSegmentEntity
import com.sabonim.timespan.data.db.entity.SessionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * Любое изменение схемы = новая версия + миграция + тест миграции. Триггеры и служебные
 * строки миграция обязана сохранить. Схема — та же, что у Android-версии (бэкап переносится
 * между ними); `schemas/` — её снимки.
 *
 * Room в KMP — developer.android.com/kotlin/multiplatform/room: `@ConstructedBy`, свой
 * драйвер SQLite (BundledSQLiteDriver), транзакции — `useWriterConnection { immediateTransaction }`
 * (`withTransaction` в Room 2.x есть только на Android).
 */
@Database(
    entities = [ActivityEntity::class, SessionEntity::class, PomodoroSegmentEntity::class],
    version = 2,
    exportSchema = true,
)
@ConstructedBy(TimespanDatabaseConstructor::class)
abstract class TimespanDatabase : RoomDatabase() {
    abstract fun activityDao(): ActivityDao
    abstract fun sessionDao(): SessionDao
    abstract fun pomodoroDao(): PomodoroDao
    abstract fun backupDao(): BackupDao

    /** Всё в [block] — одной транзакцией записи (как `withTransaction` Android-версии). */
    suspend fun <T> withTransaction(block: suspend () -> T): T =
        useWriterConnection { connection -> connection.immediateTransaction { block() } }

    companion object {
        const val NAME = "timespan.db"

        /**
         * Единственный способ открыть БД — и в приложении, и в тестах: триггеры и «Свобода»
         * не могут потеряться в одном из мест. [builder] — файл на телефоне или БД в памяти
         * для тестов. fallbackToDestructiveMigration запрещён: это данные пользователя.
         */
        fun create(builder: Builder<TimespanDatabase>): TimespanDatabase =
            builder
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .addCallback(DatabaseTriggers)
                .addMigrations(MIGRATION_1_2)
                .build()

        /** v2: помодоро. Таблица — как её создаёт Room (schemas/…/2.json), плюс свой триггер. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pomodoro_segments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`runStartMs` INTEGER NOT NULL, `phase` TEXT NOT NULL, `cycle` INTEGER NOT NULL, " +
                        "`startMs` INTEGER NOT NULL, `lengthMs` INTEGER NOT NULL, `pausedMs` INTEGER NOT NULL, " +
                        "`pausedAtMs` INTEGER, `endMs` INTEGER, `status` TEXT NOT NULL, `closesRun` INTEGER NOT NULL)",
                )
                connection.execSQL("CREATE INDEX IF NOT EXISTS `index_pomodoro_segments_startMs` ON `pomodoro_segments` (`startMs`)")
                connection.execSQL("CREATE INDEX IF NOT EXISTS `index_pomodoro_segments_runStartMs` ON `pomodoro_segments` (`runStartMs`)")
                DatabaseTriggers.createPomodoroTriggers(connection)
            }
        }
    }
}

/** Room создаёт его сам (KSP) на каждой платформе. */
@Suppress("KotlinNoActualForExpect")
expect object TimespanDatabaseConstructor : RoomDatabaseConstructor<TimespanDatabase> {
    override fun initialize(): TimespanDatabase
}

/** Защита инварианта на уровне SQLite и служебная «Свобода». */
object DatabaseTriggers : RoomDatabase.Callback() {

    override fun onCreate(connection: SQLiteConnection) {
        createPomodoroTriggers(connection)
        // Вторая открытая сессия — ошибка в коде, а не в данных: падаем сразу
        connection.execSQL(
            """
            CREATE TRIGGER sessions_single_open_insert BEFORE INSERT ON sessions
            WHEN NEW.endMs IS NULL AND EXISTS (SELECT 1 FROM sessions WHERE endMs IS NULL)
            BEGIN SELECT RAISE(ABORT, 'second open session'); END
            """.trimIndent(),
        )
        connection.execSQL(
            """
            CREATE TRIGGER sessions_single_open_update BEFORE UPDATE OF endMs ON sessions
            WHEN NEW.endMs IS NULL AND OLD.endMs IS NOT NULL
                AND EXISTS (SELECT 1 FROM sessions WHERE endMs IS NULL AND id != NEW.id)
            BEGIN SELECT RAISE(ABORT, 'second open session'); END
            """.trimIndent(),
        )
        connection.execSQL(
            """
            INSERT INTO activities
                (name, iconType, iconValue, colorKey, sortOrder, kind,
                 isSleep, isWork, blocksApps, isArchived, createdAtMs)
            VALUES ('', 'EMOJI', '$FREEDOM_EMOJI', 'sky', -1, 'FREEDOM', 0, 0, 0, 0, 0)
            """.trimIndent(),
        )
    }

    /** Один идущий отрезок помодоро. Общий код для новой БД и миграции — не разойдутся. */
    fun createPomodoroTriggers(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TRIGGER pomodoro_single_open_insert BEFORE INSERT ON pomodoro_segments
            WHEN NEW.endMs IS NULL AND EXISTS (SELECT 1 FROM pomodoro_segments WHERE endMs IS NULL)
            BEGIN SELECT RAISE(ABORT, 'second open pomodoro segment'); END
            """.trimIndent(),
        )
    }

    const val FREEDOM_EMOJI = "🕊️"
}
