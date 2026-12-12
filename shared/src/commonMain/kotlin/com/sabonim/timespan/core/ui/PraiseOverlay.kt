package com.sabonim.timespan.core.ui

import com.sabonim.timespan.domain.praise.Praise
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Похвала поверх любого экрана (её показывает MainActivity), по очереди.
 * В памяти, а не в БД: это ответ на нажатие сейчас — после выгрузки процесса
 * пожелание к давно начатому делу некстати (как итоги помодоро по «Стопу»).
 */
class PraiseOverlay constructor() {
    private val queue = MutableStateFlow<List<Praise>>(emptyList())

    /** Очередь похвал: первую показывают сейчас; пусто — ничего. */
    val current: StateFlow<List<Praise>> = queue.asStateFlow()

    fun show(praise: List<Praise>) {
        if (praise.isNotEmpty()) queue.update { it + praise }
    }

    fun dismissFirst() = queue.update { it.drop(1) }
}
