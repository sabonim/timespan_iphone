package com.sabonim.timespan.core.ui

import com.sabonim.timespan.domain.model.PomodoroSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Окна помодоро поверх любого экрана (их показывает MainActivity):
 * - итоги «Отличная работа!» после «Стоп» — кто бы его ни нажал;
 * - открыт ли экран помодоро: там свои кнопки, окно «пора отдохнуть» не нужно;
 * - окно «пора отдохнуть» закрыли мимо кнопок — для этого отрезка больше не показывать
 *   (решение остаётся на экране помодоро; окно не должно запирать приложение).
 *
 * В памяти, а не в БД: это ответ на нажатие сейчас; после выгрузки процесса
 * итоги показывать некстати, а окно ожидания появится снова — и правильно.
 */
class PomodoroOverlay constructor() {
    private val summaryFlow = MutableStateFlow<PomodoroSummary?>(null)
    val summary: StateFlow<PomodoroSummary?> = summaryFlow.asStateFlow()

    private val screens = MutableStateFlow(0)
    val screenOpen: StateFlow<Int> = screens.asStateFlow()

    private val dismissed = MutableStateFlow<Long?>(null)
    val dismissedPrompt: StateFlow<Long?> = dismissed.asStateFlow()

    fun showSummary(summary: PomodoroSummary) {
        summaryFlow.value = summary
    }

    fun dismissSummary() {
        summaryFlow.value = null
    }

    fun screenShown() = screens.update { it + 1 }

    fun screenHidden() = screens.update { it - 1 }

    /** Окно об окончании отрезка [segmentId] закрыли мимо кнопок. */
    fun dismissPrompt(segmentId: Long) {
        dismissed.value = segmentId
    }
}
