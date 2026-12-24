package com.sabonim.timespan.platform.backup

import androidx.compose.runtime.Composable
import okio.Path

/** Окна «Файлы» для бэкапа. false — окно не открылось. */
interface BackupPicker {
    /** Куда положить копию файла [path]; [onDone] — true, если положили, false — передумали. */
    fun save(path: Path, onDone: (Boolean) -> Unit): Boolean

    /** Выбрать файл: [onPicked] получает временную копию. Закрыли без выбора — ничего. */
    fun open(onPicked: (Path) -> Unit): Boolean
}

@Composable
expect fun rememberBackupPicker(): BackupPicker
