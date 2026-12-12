package com.sabonim.timespan.data.files

import okio.FileSystem
import okio.Path

/*
 * Файлы в общем коде — через okio (он приходит с DataStore). `FileSystem.SYSTEM` есть не на всех
 * платформах okio, поэтому — через expect/actual: на JVM и iOS это он и есть
 * (github.com/square/okio, docs/file_system.md и docs/multiplatform.md).
 */

/** Файловая система телефона (на JVM — компьютера, для тестов). */
expect val systemFileSystem: FileSystem

/**
 * Поставить файлу [path] время изменения [millis] (как `java.io.File.setLastModified`).
 * false — не вышло. В okio времени изменения можно только прочитать.
 */
expect fun touch(path: Path, millis: Long): Boolean
