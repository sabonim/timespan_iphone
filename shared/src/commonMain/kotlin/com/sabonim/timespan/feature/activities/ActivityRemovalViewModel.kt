package com.sabonim.timespan.feature.activities

import com.sabonim.timespan.resources.*
import androidx.lifecycle.ViewModel
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.core.ui.launchReporting
import com.sabonim.timespan.data.repo.ActivityRepository
import com.sabonim.timespan.domain.model.TrackedActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * «Удалить» из меню активности. Активность без истории удаляется; с историей —
 * уходит в архив и остаётся в статистике (SPEC.md, «Иконки активностей»).
 * Человеку честно говорят, что произойдёт, до подтверждения.
 */
data class RemovalRequest(val activity: TrackedActivity, val hasHistory: Boolean)

class ActivityRemovalViewModel constructor(
    private val activities: ActivityRepository,
    private val messages: UserMessages,
) : ViewModel() {

    private val _request = MutableStateFlow<RemovalRequest?>(null)
    val request: StateFlow<RemovalRequest?> = _request.asStateFlow()

    fun ask(activityId: Long) = launchReporting(messages, Res.string.error_load_failed) {
        val activity = checkNotNull(activities.get(activityId)) { "activity $activityId missing" }
        _request.value = RemovalRequest(activity, activities.hasHistory(activityId))
    }

    fun cancel() {
        _request.value = null
    }

    fun confirm() {
        val request = _request.value ?: return
        _request.value = null
        launchReporting(messages, Res.string.error_save_failed) {
            // История могла появиться, пока открыт диалог (переключение из уведомления)
            if (request.hasHistory || activities.hasHistory(request.activity.id)) {
                activities.setArchived(request.activity.id, archived = true)
            } else {
                activities.delete(request.activity.id)
            }
        }
    }
}
