package com.sabonim.timespan.feature.onboarding

import com.sabonim.timespan.resources.*
import org.jetbrains.compose.resources.StringResource
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.jetbrains.compose.resources.getString
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.core.ui.catchReporting
import com.sabonim.timespan.core.ui.launchReporting
import com.sabonim.timespan.core.ui.restoreDraft
import com.sabonim.timespan.core.ui.saveDraft
import com.sabonim.timespan.core.ui.theme.ActivityPalette
import com.sabonim.timespan.data.repo.ActivityRepository
import com.sabonim.timespan.data.settings.AppSettings
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.data.settings.ThemeMode
import com.sabonim.timespan.domain.model.ActivityDraft
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.platform.notifications.NotificationAccess
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

/** NOTIFY — просьба о разрешении на уведомления, пока разрешения нет (на iPhone — с блока 5). */
enum class OnboardingStep { WELCOME, PICK, FLAGS, NOTIFY }

/** Кандидат в активности: из готового набора ([presetKey], название — [nameRes]) или свой ([customName]). */
@Serializable
data class Candidate(
    val key: String,
    val icon: ActivityIcon,
    val presetKey: String?,
    val customName: String?,
    val colorKey: String,
    val selected: Boolean,
    val isSleep: Boolean,
    val needsSupport: Boolean,
    // По умолчанию — у старого черновика (сохранён до появления «Серии») поля нет
    val tracksStreak: Boolean = false,
)

/** То, что выбрал человек, — переживает убийство процесса (SavedStateHandle). */
@Serializable
data class OnboardingChoices(
    val step: OnboardingStep = OnboardingStep.WELCOME,
    val candidates: List<Candidate> = PRESETS.map {
        Candidate(
            key = it.key,
            icon = ActivityIcon.Pack(it.packKey),
            presetKey = it.key,
            customName = null,
            colorKey = it.colorKey,
            selected = it.suggested,
            isSleep = it.isSleep,
            needsSupport = it.needsSupport,
        )
    },
    val customCounter: Int = 0,
) {
    val selected: List<Candidate> get() = candidates.filter { it.selected }
}

/** Название готового дела (строка ресурсов не сохраняется в черновик — хранится ключ набора). */
val Candidate.nameRes: StringResource? get() = presetKey?.let { key -> PRESETS.first { it.key == key }.nameRes }

data class OnboardingUiState(
    val choices: OnboardingChoices = OnboardingChoices(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val saving: Boolean = false,
    val isLastStep: Boolean = false,
    val notificationsEnabled: Boolean = false,
)

sealed interface OnboardingEvent {
    data object Finished : OnboardingEvent
}

class OnboardingViewModel constructor(
    private val savedState: SavedStateHandle,
    private val activities: ActivityRepository,
    private val settings: SettingsRepository,
    private val messages: UserMessages,
    access: NotificationAccess,
) : ViewModel() {

    /** Шаги этого запуска: разрешение спрашиваем, только если его можно и нужно спросить. */
    private val steps = OnboardingStep.entries.filter { it != OnboardingStep.NOTIFY || access.needsRuntimePermission() }

    private val choices = MutableStateFlow(
        savedState.restoreDraft<OnboardingChoices>(KEY_CHOICES) ?: OnboardingChoices(),
    )
    private val saving = MutableStateFlow(false)

    val state: StateFlow<OnboardingUiState> = combine(
        choices,
        settings.settings.catchReporting(messages, Res.string.error_load_failed, AppSettings()),
        saving,
        access.enabled,
    ) { c, s, busy, enabled -> OnboardingUiState(c, s.themeMode, busy, isLast(c.step), enabled) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            OnboardingUiState(choices.value, isLastStep = isLast(choices.value.step)),
        )

    private val _events = Channel<OnboardingEvent>(Channel.BUFFERED)
    val events: Flow<OnboardingEvent> = _events.receiveAsFlow()

    fun setThemeMode(mode: ThemeMode) = launchReporting(messages, Res.string.error_save_failed) {
        settings.setThemeMode(mode)
    }

    fun goTo(step: OnboardingStep) = change { it.copy(step = step) }

    fun back() = change { c -> c.copy(step = steps[(stepIndex(c.step) - 1).coerceAtLeast(0)]) }

    fun next() = change { c -> c.copy(step = steps[(stepIndex(c.step) + 1).coerceAtMost(steps.lastIndex)]) }

    // Сохранённого шага может не быть в этом запуске (разрешение дали в настройках) — тогда он последний
    private fun stepIndex(step: OnboardingStep): Int = steps.indexOf(step).takeIf { it >= 0 } ?: steps.lastIndex

    private fun isLast(step: OnboardingStep): Boolean = stepIndex(step) == steps.lastIndex

    fun toggle(key: String) = updateCandidate(key) { it.copy(selected = !it.selected) }

    fun toggleSupport(key: String) = updateCandidate(key) { it.copy(needsSupport = !it.needsSupport) }

    fun toggleStreak(key: String) = updateCandidate(key) { it.copy(tracksStreak = !it.tracksStreak) }

    fun addCustom(icon: ActivityIcon, name: String) = change { c ->
        c.copy(
            candidates = c.candidates + Candidate(
                key = "custom_${c.customCounter}",
                icon = icon,
                presetKey = null,
                customName = name.trim(),
                colorKey = ActivityPalette.DEFAULT_KEY,
                selected = true,
                isSleep = false,
                needsSupport = false,
            ),
            customCounter = c.customCounter + 1,
        )
    }

    /** Повторное нажатие, пока идёт сохранение, — ничего (null): активности не создаются дважды. */
    fun finish(): Job? {
        if (saving.value) return null
        saving.value = true
        return launchReporting(messages, Res.string.error_save_failed) {
            try {
                // Названия готовых активностей — на языке, выбранном в приложении
                val drafts = choices.value.selected.map { c ->
                    ActivityDraft(
                        name = c.customName ?: getString(checkNotNull(c.nameRes)),
                        icon = c.icon,
                        colorKey = c.colorKey,
                        isSleep = c.isSleep,
                        needsSupport = c.needsSupport,
                        tracksStreak = c.tracksStreak,
                    )
                }
                // Онбординг пройден ⇔ активности созданы — одним действием, без отдельного флага
                activities.createAll(drafts)
                _events.send(OnboardingEvent.Finished)
            } finally {
                saving.value = false
            }
        }
    }

    private fun updateCandidate(key: String, change: (Candidate) -> Candidate) = change { c ->
        c.copy(candidates = c.candidates.map { if (it.key == key) change(it) else it })
    }

    private fun change(transform: (OnboardingChoices) -> OnboardingChoices) {
        choices.update(transform)
        savedState.saveDraft(KEY_CHOICES, choices.value)
    }

    private companion object {
        const val KEY_CHOICES = "onboarding_choices"
    }
}
