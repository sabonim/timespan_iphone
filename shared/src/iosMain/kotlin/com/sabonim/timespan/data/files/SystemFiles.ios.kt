package com.sabonim.timespan.data.files

import kotlinx.cinterop.ExperimentalForeignApi
import okio.FileSystem
import okio.Path
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.dateWithTimeIntervalSince1970

actual val systemFileSystem: FileSystem = FileSystem.SYSTEM

/**
 * Время изменения — атрибут NSFileModificationDate
 * (developer.apple.com/documentation/foundation/filemanager/setattributes(_:ofitematpath:)).
 */
@OptIn(ExperimentalForeignApi::class)
actual fun touch(path: Path, millis: Long): Boolean =
    NSFileManager.defaultManager.setAttributes(
        mapOf(NSFileModificationDate to NSDate.dateWithTimeIntervalSince1970(millis / 1000.0)),
        ofItemAtPath = path.toString(),
        error = null,
    )
