package com.sabonim.timespan.platform.backup

import androidx.compose.runtime.Composable
import okio.Path

/** На компьютере окон «Файлы» нет — сборка только для тестов. */
@Composable
actual fun rememberBackupPicker(): BackupPicker = NoBackupPicker

private object NoBackupPicker : BackupPicker {
    override fun save(path: Path, onDone: (Boolean) -> Unit) = false
    override fun open(onPicked: (Path) -> Unit) = false
}
