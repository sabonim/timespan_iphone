package com.sabonim.timespan.data.files

import okio.FileSystem
import okio.Path

actual val systemFileSystem: FileSystem = FileSystem.SYSTEM

actual fun touch(path: Path, millis: Long): Boolean = path.toFile().setLastModified(millis)
