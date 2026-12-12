package com.sabonim.timespan.testing

import androidx.room.Room
import androidx.room.RoomDatabase
import com.sabonim.timespan.data.db.TimespanDatabase
import okio.Path
import okio.Path.Companion.toOkioPath
import java.nio.file.Files

// Room.inMemoryDatabaseBuilder без Context — developer.android.com/kotlin/multiplatform/room
actual fun inMemoryDatabaseBuilder(): RoomDatabase.Builder<TimespanDatabase> = Room.inMemoryDatabaseBuilder<TimespanDatabase>()

actual fun newTempDir(): Path = Files.createTempDirectory("timespan-test").toOkioPath()
