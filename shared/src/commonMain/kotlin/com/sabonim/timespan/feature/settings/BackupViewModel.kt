package com.sabonim.timespan.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabonim.timespan.platform.backup.BackupService
import com.sabonim.timespan.platform.backup.SavedBackup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import okio.Path

data class BackupUiState(
    /** Файл для восстановления выбран — спросить «заменить всё?». */
    val restoreQuestion: Boolean = false,
    /** Идёт сохранение или восстановление. */
    val busy: Boolean = false,
)

/**
 * «Данные» в настройках (SPEC.md, «Данные»). Саму работу и сообщения об итоге
 * ведёт BackupService в области приложения — экран только просит.
 */
class BackupViewModel(private val backup: BackupService) : ViewModel() {

    private val question = MutableStateFlow<Path?>(null)

    val state: StateFlow<BackupUiState> = combine(question, backup.busy) { file, busy -> BackupUiState(file != null, busy) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BackupUiState())

    suspend fun prepareFile(): SavedBackup? = backup.prepareFile()

    /** Окно «Файлы» закрылось: [done] — файл положили, иначе передумали. */
    fun finishSave(file: SavedBackup, done: Boolean) = if (done) backup.saved(file) else backup.discard(file.path)

    fun askRestore(file: Path) {
        question.value = file
    }

    fun cancelRestore() {
        question.value?.let(backup::discard)
        question.value = null
    }

    fun confirmRestore() {
        val file = question.value ?: return
        question.value = null
        backup.restore(file)
    }
}
