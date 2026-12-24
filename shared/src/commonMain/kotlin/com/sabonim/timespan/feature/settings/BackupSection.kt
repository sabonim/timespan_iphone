package com.sabonim.timespan.feature.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.sabonim.timespan.core.ui.components.CardDivider
import com.sabonim.timespan.core.ui.components.ConsoleDialog
import com.sabonim.timespan.core.ui.components.ExpandableSection
import com.sabonim.timespan.core.ui.components.SettingsLinkRow
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.platform.backup.SavedBackup
import com.sabonim.timespan.platform.backup.rememberBackupPicker
import com.sabonim.timespan.resources.*
import kotlinx.coroutines.launch
import okio.Path
import org.jetbrains.compose.resources.stringResource

/** Действия раздела «Данные» — одним параметром (как у уведомлений). */
data class BackupActions(
    val prepareFile: suspend () -> SavedBackup?,
    /** Окно «Файлы» закрылось: true — файл положили. */
    val onSaveFinished: (SavedBackup, Boolean) -> Unit,
    val onPickedForRestore: (Path) -> Unit,
    val onConfirmRestore: () -> Unit,
    val onCancelRestore: () -> Unit,
    val onNoPicker: () -> Unit,
)

/**
 * «Данные» (SPEC.md): сохранить всё в файл и восстановить из файла. Файл выбирают в окне
 * «Файлы» — разрешений не нужно; восстановление — только после «заменить всё?».
 * Окна и вопрос живут здесь, а не в содержимом раздела: свёрнутый раздел не должен терять ответ.
 * Окно iPhone показывает поверх приложения — это не уход (строгий режим помодоро).
 */
@Composable
fun rememberBackupSection(state: BackupUiState, actions: BackupActions): ExpandableSection {
    val picker = rememberBackupPicker()
    val scope = rememberCoroutineScope()
    fun save() {
        scope.launch {
            val file = actions.prepareFile() ?: return@launch
            if (!picker.save(file.path) { done -> actions.onSaveFinished(file, done) }) {
                actions.onSaveFinished(file, false)
                actions.onNoPicker()
            }
        }
    }
    if (state.restoreQuestion) {
        ConsoleDialog(
            title = stringResource(Res.string.backup_restore_title),
            text = stringResource(Res.string.backup_restore_text),
            confirm = stringResource(Res.string.backup_restore_confirm),
            onConfirm = actions.onConfirmRestore,
            dismiss = stringResource(Res.string.action_cancel),
            onDismissRequest = actions.onCancelRestore,
        )
    }
    return ExpandableSection(stringResource(Res.string.settings_data)) {
        Text(
            stringResource(Res.string.backup_about),
            style = MaterialTheme.typography.bodyMedium,
            color = ConsoleTheme.colors.text500,
            modifier = Modifier.padding(vertical = Dimens.gap),
        )
        // Пока идёт сохранение или восстановление, строки видно выключенными
        SettingsLinkRow(stringResource(Res.string.backup_save), enabled = !state.busy) {
            if (!state.busy) save()
        }
        CardDivider()
        SettingsLinkRow(stringResource(Res.string.backup_restore), enabled = !state.busy) {
            if (!state.busy && !picker.open(actions.onPickedForRestore)) actions.onNoPicker()
        }
    }
}
