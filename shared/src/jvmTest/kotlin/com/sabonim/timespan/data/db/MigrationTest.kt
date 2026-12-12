package com.sabonim.timespan.data.db

import androidx.room.Room
import androidx.room.execSQL
import androidx.room.useWriterConnection
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteException
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.sabonim.timespan.testing.inMemoryDatabaseBuilder
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Миграции на настоящей схеме прошлой версии (shared/schemas): данные пользователя
 * переживают обновление, Room принимает итоговую схему (иначе упал бы при открытии).
 *
 * Только JVM: БД — файл во временной папке. Room KMP: на JVM `Room.databaseBuilder<T>(name = путь)`,
 * SQLite напрямую — `BundledSQLiteDriver().open(путь)` + `execSQL`
 * (developer.android.com/kotlin/multiplatform/room и developer.android.com/kotlin/multiplatform/sqlite).
 * Отказ триггера RAISE(ABORT) у драйвера androidx.sqlite — SQLiteException (на Android был SQLiteConstraintException).
 */
class MigrationTest {

    @Test
    fun `1 to 2 keeps sessions and adds pomodoro with its guard`() = runTest {
        val path = File(Files.createTempDirectory("timespan-migration").toFile(), TimespanDatabase.NAME).absolutePath
        createVersion1(path) { db ->
            db.execSQL(
                "INSERT INTO activities (id, name, iconType, iconValue, colorKey, sortOrder, kind, isSleep, isWork, blocksApps, isArchived, createdAtMs) " +
                    "VALUES (7, 'Работа', 'EMOJI', '💼', 'indigo', 0, 'NORMAL', 0, 0, 0, 0, 0)",
            )
            db.execSQL(
                "INSERT INTO sessions (activityId, startMs, endMs, zoneId, logicalDay, dndUntilMs) VALUES (7, 1000, NULL, 'Europe/Berlin', 20000, NULL)",
            )
        }

        // Открытие через приложение: Room проводит миграцию и сверяет схему с shared/schemas/2.json
        val db = TimespanDatabase.create(Room.databaseBuilder<TimespanDatabase>(name = path))
        try {
            val sessions = db.useWriterConnection { connection ->
                connection.usePrepared("SELECT activityId, startMs FROM sessions") { st ->
                    buildList { while (st.step()) add(st.getLong(0) to st.getLong(1)) }
                }
            }
            assertEquals(listOf(7L to 1000L), sessions)

            db.useWriterConnection { it.execSQL(OPEN_SEGMENT) }
            val e = assertFailsWith<SQLiteException>("second open pomodoro segment must be rejected") {
                db.useWriterConnection { it.execSQL(OPEN_SEGMENT) }
            }
            assertTrue(e.message.orEmpty().contains("second open pomodoro segment"))
        } finally {
            db.close()
        }
    }

    @Test
    fun `a fresh database guards the single open pomodoro segment too`() = runTest {
        val db = TimespanDatabase.create(inMemoryDatabaseBuilder())
        try {
            db.useWriterConnection { it.execSQL(OPEN_SEGMENT) }
            val e = assertFailsWith<SQLiteException>("second open pomodoro segment must be rejected") {
                db.useWriterConnection { it.execSQL(OPEN_SEGMENT) }
            }
            assertTrue(e.message.orEmpty().contains("second open pomodoro segment"))
        } finally {
            db.close()
        }
    }

    /** БД версии 1 ровно по сохранённой схеме — как она лежит на телефонах. */
    private fun createVersion1(path: String, fill: (SQLiteConnection) -> Unit) {
        val schema = Json.parseToJsonElement(schemaFile(1).readText()).jsonObject.getValue("database").jsonObject
        val connection = BundledSQLiteDriver().open(path)
        try {
            for (entity in schema.getValue("entities").jsonArray.map { it.jsonObject }) {
                val table = entity.getValue("tableName").jsonPrimitive.content
                connection.execSQL(entity.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                val indices = entity["indices"]?.jsonArray ?: continue
                for (index in indices) {
                    connection.execSQL(index.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
            for (query in schema.getValue("setupQueries").jsonArray) connection.execSQL(query.jsonPrimitive.content)
            // Как SupportSQLiteOpenHelper.Callback(1) Android-версии: версия файла — 1
            connection.execSQL("PRAGMA user_version = 1")
            fill(connection)
        } finally {
            connection.close()
        }
    }

    private fun schemaFile(version: Int): File =
        File("schemas/${TimespanDatabase::class.java.name}/$version.json").takeIf { it.exists() }
            ?: File("shared/schemas/${TimespanDatabase::class.java.name}/$version.json")

    private companion object {
        const val OPEN_SEGMENT =
            "INSERT INTO pomodoro_segments (runStartMs, phase, cycle, startMs, lengthMs, pausedMs, pausedAtMs, endMs, status, closesRun) " +
                "VALUES (1, 'FOCUS', 1, 1, 1500000, 0, NULL, NULL, 'RUNNING', 0)"
    }
}
