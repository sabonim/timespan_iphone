package com.sabonim.timespan.feature.activities

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.core.ui.catchReporting
import com.sabonim.timespan.core.ui.launchReporting
import com.sabonim.timespan.data.repo.ActivityRepository
import com.sabonim.timespan.domain.model.TrackedActivity
import com.sabonim.timespan.domain.tracking.TrackingService
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_load_failed
import com.sabonim.timespan.resources.error_save_failed
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ActivitiesUiState(
    val loading: Boolean = true,
    val active: List<TrackedActivity> = emptyList(),
    val archived: List<TrackedActivity> = emptyList(),
    /** «Свобода» — отдельно, в самом низу: у неё меняются только название, иконка и цвет. */
    val freedom: TrackedActivity? = null,
)

/** «Мои активности» — как в Android-версии (сверено на коммите `da6a4d5`). */
class ActivitiesViewModel(
    private val activities: ActivityRepository,
    private val tracking: TrackingService,
    private val messages: UserMessages,
) : ViewModel() {

    val state: StateFlow<ActivitiesUiState> = combine(activities.observeAllNormal(), activities.observeFreedom()) { all, freedom ->
        ActivitiesUiState(loading = false, active = all.filterNot { it.isArchived }, archived = all.filter { it.isArchived }, freedom = freedom)
    }
        .catchReporting(messages, Res.string.error_load_failed, ActivitiesUiState(loading = false))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActivitiesUiState())

    /** Новый порядок действующих после перетаскивания: [orderedIds] — все, сверху вниз. */
    fun reorder(orderedIds: List<Long>) = launchReporting(messages, Res.string.error_save_failed) {
        // Список мог смениться, пока тащили (дело добавили с экрана блокировки): чужой порядок не пишем
        if (orderedIds.toSet() != state.value.active.map { it.id }.toSet()) return@launchReporting
        activities.reorder(orderedIds)
    }

    /**
     * Галочки «Серия» и «Поддержка» сохраняются сразу, без кнопки (решение пользователя); «Сон» — в карточке дела.
     * Сообщения «сохранено» нет: галочка и так видна; не сохранилось — скажем.
     */
    fun setStreak(id: Long, tracksStreak: Boolean) =
        launchReporting(messages, Res.string.error_save_failed) { tracking.setFlags(id, tracksStreak = tracksStreak) }

    fun setSupport(id: Long, needsSupport: Boolean) =
        launchReporting(messages, Res.string.error_save_failed) { tracking.setFlags(id, needsSupport = needsSupport) }
}
