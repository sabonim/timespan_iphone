package com.sabonim.timespan.feature.activities

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.core.ui.components.activityName
import com.sabonim.timespan.core.ui.launchReporting
import com.sabonim.timespan.core.ui.restoreDraft
import com.sabonim.timespan.core.ui.saveDraft
import com.sabonim.timespan.core.ui.theme.ActivityPalette
import com.sabonim.timespan.data.files.IconStore
import com.sabonim.timespan.data.repo.ActivityRepository
import com.sabonim.timespan.domain.icons.CropSquare
import com.sabonim.timespan.domain.model.ActivityDraft
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.domain.tracking.TrackingService
import com.sabonim.timespan.platform.icons.CropPhoto
import com.sabonim.timespan.platform.icons.IconImages
import com.sabonim.timespan.platform.icons.PickedPhoto
import com.sabonim.timespan.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

data class ActivityEditUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val draft: ActivityDraft = EMPTY_DRAFT,
    /** То, что лежит в БД, — для «Сохранить изменения?». */
    val saved: ActivityDraft = EMPTY_DRAFT,
    val hasHistory: Boolean = false,
    val isArchived: Boolean = false,
    /** «Свобода»: только название, иконка и цвет — без галочек, архива и удаления. */
    val isFreedom: Boolean = false,
    val busy: Boolean = false,
    /** Выбрано фото — окно обрезки; null — окна нет. */
    val photo: PhotoCrop? = null,
    /** Сохраняется выбранная картинка. */
    val iconBusy: Boolean = false,
) {
    val isDirty: Boolean get() = draft != saved

    /** Картинка ещё сохраняется или фото обрезается — сохранить дело сейчас значило бы потерять выбор. */
    val choosingIcon: Boolean get() = iconBusy || photo != null
    val canSave: Boolean get() = !busy && !choosingIcon && draft.name.isNotBlank() && (isNew || isDirty)

    companion object {
        val EMPTY_DRAFT = ActivityDraft(
            name = "",
            icon = ActivityIcon.DEFAULT,
            colorKey = ActivityPalette.DEFAULT_KEY,
            isSleep = false,
            needsSupport = false,
        )
    }
}

/** Фото в окне обрезки; [photo] = null — ещё читается. */
data class PhotoCrop(val photo: CropPhoto?)

sealed interface ActivityEditEvent {
    /** Сохранено, удалено или не загрузилось — экран закрывается. */
    data object Close : ActivityEditEvent
}

/**
 * Карточка дела — как в Android-версии (сверено на коммите `da6a4d5`). Отличия iPhone:
 * своя картинка — только фото (стикера нет); окно обрезки после выгрузки приложения
 * не возвращается — iPhone открывает выгруженное приложение заново (IconImages).
 */
class ActivityEditViewModel(
    private val savedState: SavedStateHandle,
    private val activities: ActivityRepository,
    private val messages: UserMessages,
    private val images: IconImages,
    private val icons: IconStore,
    private val tracking: TrackingService,
) : ViewModel() {

    /** Аргумент адреса экрана (Destinations.ActivityEdit.activityId) — Navigation кладёт его сюда по имени. */
    private val activityId: Long? = savedState.get<Long>(ARG_ID)?.takeIf { it != NEW }

    private val _state = MutableStateFlow(ActivityEditUiState())
    val state: StateFlow<ActivityEditUiState> = _state.asStateFlow()

    private val _events = Channel<ActivityEditEvent>(Channel.BUFFERED)
    val events: Flow<ActivityEditEvent> = _events.receiveAsFlow()

    /** Набранное до пересоздания экрана — важнее того, что в БД. */
    private val restoredDraft: ActivityDraft? =
        savedState.restoreDraft<ActivityDraft>(KEY_DRAFT)

    init {
        if (activityId == null) {
            viewModelScope.launch {
                val draft = restoredDraft?.let { keepIcon(it, ActivityEditUiState.EMPTY_DRAFT.icon) } ?: _state.value.draft
                _state.update { it.copy(loading = false, draft = draft) }
            }
        } else {
            load(activityId)
        }
    }

    private fun load(id: Long) = launchReporting(messages, Res.string.error_load_failed) {
        try {
            val activity = checkNotNull(activities.get(id)) { "activity $id missing" }
            // У «Свободы» без своего названия в поле — то, что человек видит везде
            val name = activityName(activity, getString(Res.string.freedom))
            val saved = ActivityDraft(name, activity.icon, activity.colorKey, activity.isSleep, activity.needsSupport, activity.tracksStreak)
            val draft = restoredDraft?.let { keepIcon(it, saved.icon) } ?: saved
            val history = activities.hasHistory(id)
            // update, а не замена: окно обрезки и сохранение картинки идут параллельно с загрузкой
            _state.update {
                it.copy(
                    loading = false,
                    isNew = false,
                    draft = draft,
                    saved = saved,
                    hasHistory = history,
                    isArchived = activity.isArchived,
                    isFreedom = activity.isFreedom,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Без данных экрану нечего показать: закрываем, сообщение покажет launchReporting
            _events.send(ActivityEditEvent.Close)
            throw e
        }
    }

    /**
     * Черновик вернулся: его картинка могла пропасть (черновик старше
     * суток — IconStore его убрал). Тогда — прежняя иконка и сказать; есть — продлить жизнь.
     */
    private suspend fun keepIcon(draft: ActivityDraft, fallback: ActivityIcon): ActivityDraft {
        val file = draft.icon.fileName ?: return draft
        if (icons.keep(file)) return draft
        messages.inform(Res.string.icon_draft_lost)
        return draft.copy(icon = fallback).also { savedState.saveDraft(KEY_DRAFT, it) }
    }

    fun edit(change: (ActivityDraft) -> ActivityDraft) {
        _state.update { it.copy(draft = change(it.draft)) }
        savedState.saveDraft(KEY_DRAFT, _state.value.draft)
    }

    /** Фото из галереи: читается и ставится прямо, потом — окно обрезки. */
    fun pickPhoto(picked: PickedPhoto) {
        photoJob?.cancel()
        _state.update { it.copy(photo = PhotoCrop(null)) }
        photoJob = launchReporting(messages, Res.string.error_photo_unreadable) {
            try {
                val photo = images.openForCrop(picked.read)
                _state.update { it.copy(photo = PhotoCrop(photo)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Не картинка или не загрузилась из галереи — окно закрыть, сказать
                closePhoto()
                throw e
            }
        }
    }

    private var photoJob: Job? = null

    fun confirmPhoto(crop: CropSquare) {
        val photo = _state.value.photo?.photo ?: return
        pickIcon {
            images.savePhoto(photo, crop).also { closePhoto() }
        }
    }

    fun cancelPhoto() = closePhoto()

    private fun closePhoto() {
        // Отменили, пока фото читалось, — чтение не должно открыть окно снова
        photoJob?.cancel()
        photoJob = null
        _state.update { it.copy(photo = null) }
    }

    /** Картинка готова — она в черновике, в БД попадёт по «Сохранить» (до того файл бережёт IconStore). */
    private fun pickIcon(make: suspend () -> ActivityIcon) {
        // Кнопки выбора выключены, пока идёт сохранение (экран), — сюда второй раз не попасть
        if (_state.value.iconBusy) return
        _state.update { it.copy(iconBusy = true) }
        launchReporting(messages, Res.string.error_icon_failed) {
            try {
                val icon = make()
                edit { it.copy(icon = icon) }
            } finally {
                _state.update { it.copy(iconBusy = false) }
            }
        }
    }

    fun save() = runBusy {
        val draft = _state.value.draft
        val checked = keepIcon(draft, _state.value.saved.icon)
        if (checked != draft) {
            // Картинка пропала — в черновике прежняя иконка, человек решит, сохранять ли так
            _state.update { it.copy(draft = checked) }
            return@runBusy false
        }
        if (activityId == null) activities.create(draft) else tracking.updateActivity(activityId, withFreedomName(draft))
        true
    }

    /**
     * Название «Свободы» не меняли (совпадает с готовым на языке интерфейса) — хранится
     * пустым: тогда при смене языка оно переводится, как раньше.
     */
    private suspend fun withFreedomName(draft: ActivityDraft): ActivityDraft =
        if (_state.value.isFreedom && draft.name.trim() == getString(Res.string.freedom)) draft.copy(name = "") else draft

    fun setArchived(archived: Boolean) = runBusy { activities.setArchived(checkNotNull(activityId), archived).let { true } }

    fun delete() = runBusy { activities.delete(checkNotNull(activityId)).let { true } }

    /** Одно действие за раз; удалось ([block] = true) — экран закрывается, иначе черновик остаётся. */
    private fun runBusy(block: suspend () -> Boolean) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        launchReporting(messages, Res.string.error_save_failed) {
            try {
                if (!block()) return@launchReporting
                savedState.remove<String>(KEY_DRAFT)
                _events.send(ActivityEditEvent.Close)
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    companion object {
        /** Имя аргумента — как поле Destinations.ActivityEdit. */
        const val ARG_ID = "activityId"

        /** Новая активность — как Destinations.ActivityEdit.NEW. */
        const val NEW = -1L
        private const val KEY_DRAFT = "activity_draft"
    }
}
