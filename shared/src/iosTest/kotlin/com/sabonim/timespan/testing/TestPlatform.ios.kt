package com.sabonim.timespan.testing

import androidx.room.Room
import androidx.room.RoomDatabase
import com.sabonim.timespan.data.db.TimespanDatabase
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSTemporaryDirectory
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

// Room.inMemoryDatabaseBuilder без Context — developer.android.com/kotlin/multiplatform/room
actual fun inMemoryDatabaseBuilder(): RoomDatabase.Builder<TimespanDatabase> = Room.inMemoryDatabaseBuilder<TimespanDatabase>()

@OptIn(ExperimentalUuidApi::class)
actual fun newTempDir(): Path {
    val dir = (NSTemporaryDirectory() + "timespan-test-" + Uuid.random()).toPath()
    FileSystem.SYSTEM.createDirectories(dir)
    return dir
}
