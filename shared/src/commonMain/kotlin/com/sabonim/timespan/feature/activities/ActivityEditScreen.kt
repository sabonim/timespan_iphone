package com.sabonim.timespan.feature.activities

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import com.sabonim.timespan.core.ui.ObserveEvents
import com.sabonim.timespan.core.ui.appViewModel
import com.sabonim.timespan.core.ui.components.ActivityIconView
import com.sabonim.timespan.core.ui.components.AmberRoundButton
import com.sabonim.timespan.core.ui.components.CardDivider
import com.sabonim.timespan.core.ui.components.ColorKeyPicker
import com.sabonim.timespan.core.ui.components.ConsoleDialog
import com.sabonim.timespan.core.ui.components.ConsoleTextField
import com.sabonim.timespan.core.ui.components.ConsoleTopBar
import com.sabonim.timespan.core.ui.components.IconPickerActions
import com.sabonim.timespan.core.ui.components.IconPickerSheet
import com.sabonim.timespan.core.ui.components.LinkLabel
import com.sabonim.timespan.core.ui.components.PhotoCropDialog
import com.sabonim.timespan.core.ui.components.QuietButton
import com.sabonim.timespan.core.ui.components.ScreenColumn
import com.sabonim.timespan.core.ui.components.SettingsSection
import com.sabonim.timespan.core.ui.components.SwitchSettingRow
import com.sabonim.timespan.core.ui.theme.AppIcons
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.domain.icons.CropSquare
import com.sabonim.timespan.domain.model.ActivityDraft
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.platform.icons.IconImages
import com.sabonim.timespan.platform.icons.PickedPhoto
import com.sabonim.timespan.resources.*
import org.jetbrains.compose.resources.stringResource

// BackHandler Compose Multiplatform помечен экспериментальным (ExperimentalComposeUiApi)
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ActivityEditRoute(
    onDone: () -> Unit,
    viewModel: ActivityEditViewModel = appViewModel { c ->
        ActivityEditViewModel(createSavedStateHandle(), c.activities, c.messages, IconImages(c.iconStore), c.iconStore, c.tracking)
    },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ObserveEvents(viewModel.events) { event ->
        when (event) {
            ActivityEditEvent.Close -> onDone()
        }
    }
    ActivityEditScreen(
        state = state,
        onEdit = viewModel::edit,
        onSave = viewModel::save,
        onSetArchived = viewModel::setArchived,
        onDelete = viewModel::delete,
        onClose = onDone,
        icon = ActivityIconActions(
            onPhoto = viewModel::pickPhoto,
            onCropDone = viewModel::confirmPhoto,
            onCropCancel = viewModel::cancelPhoto,
        ),
    )
}

/** Своя картинка для иконки — работа ViewModel (файлы); эмодзи идёт в черновик через onEdit. */
data class ActivityIconActions(
    val onPhoto: (PickedPhoto) -> Unit,
    val onCropDone: (CropSquare) -> Unit,
    val onCropCancel: () -> Unit,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ActivityEditScreen(
    state: ActivityEditUiState,
    onEdit: ((ActivityDraft) -> ActivityDraft) -> Unit,
    onSave: () -> Unit,
    onSetArchived: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    icon: ActivityIconActions,
) {
    var askSave by rememberSaveable { mutableStateOf(false) }
    var askDelete by rememberSaveable { mutableStateOf(false) }
    var pickingIcon by rememberSaveable { mutableStateOf(false) }

    // Картинка ещё сохраняется — уйти молча значило бы потерять выбор
    val needsAsk = state.isDirty || state.choosingIcon
    val leave = { if (needsAsk) askSave = true else onClose() }
    // Жест «назад» от края экрана: с несохранённым — сначала вопрос
    BackHandler(enabled = needsAsk, onBack = { askSave = true })

    Scaffold(
        topBar = {
            ConsoleTopBar(stringResource(if (state.isNew) Res.string.activity_new_title else Res.string.activity_edit_title), leave) {
                AmberRoundButton(AppIcons.Check, stringResource(Res.string.action_save), { onSave() }, enabled = state.canSave)
            }
        },
    ) { padding ->
        if (state.loading) return@Scaffold
        // Как в макете: «Убрать в архив» прижата к низу, а когда не влезает — уезжает
        // вместе с остальным (столбец не ниже экрана, лишнее место — между частями)
        ScreenColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
            contentPadding = PaddingValues(vertical = Dimens.gap),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                IconAndName(state, onEdit, onPickIcon = { pickingIcon = true })
                SettingsSection(stringResource(Res.string.activity_color)) {
                    ColorKeyPicker(
                        state.draft.colorKey,
                        onSelect = { key -> onEdit { it.copy(colorKey = key) } },
                        modifier = Modifier.padding(vertical = Dimens.cardPad),
                    )
                }
                if (state.isFreedom) {
                    Text(
                        stringResource(Res.string.activity_freedom_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = ConsoleTheme.colors.text500,
                        modifier = Modifier.padding(horizontal = Dimens.screenPadding, vertical = Dimens.gap),
                    )
                } else SettingsSection(stringResource(Res.string.activity_flags_title)) {
                    SwitchSettingRow(
                        title = stringResource(Res.string.flag_sleep),
                        hint = stringResource(Res.string.flag_sleep_hint),
                        checked = state.draft.isSleep,
                        onChange = { value -> onEdit { it.copy(isSleep = value) } },
                    )
                    CardDivider()
                    SwitchSettingRow(
                        title = stringResource(Res.string.flag_support),
                        hint = stringResource(Res.string.flag_support_hint),
                        checked = state.draft.needsSupport,
                        onChange = { value -> onEdit { it.copy(needsSupport = value) } },
                    )
                    CardDivider()
                    SwitchSettingRow(
                        title = stringResource(Res.string.flag_streak),
                        hint = stringResource(Res.string.flag_streak_hint),
                        checked = state.draft.tracksStreak,
                        onChange = { value -> onEdit { it.copy(tracksStreak = value) } },
                    )
                }
            }
            // «Свобода» одна на всё приложение: ни архива, ни удаления
            if (!state.isNew && !state.isFreedom) {
                RemoveBlock(state, onSetArchived, onAskDelete = { askDelete = true })
            }
        }
    }

    if (pickingIcon) {
        IconPickerSheet(
            IconPickerActions(
                onPack = { key ->
                    onEdit { it.copy(icon = ActivityIcon.Pack(key)) }
                    pickingIcon = false
                },
                onEmoji = { emoji ->
                    onEdit { it.copy(icon = ActivityIcon.Emoji(emoji)) }
                    pickingIcon = false
                },
                onPhoto = { photo ->
                    icon.onPhoto(photo)
                    pickingIcon = false
                },
                onDismiss = { pickingIcon = false },
            ),
        )
    }
    state.photo?.let { photo ->
        PhotoCropDialog(photo.photo, busy = state.iconBusy, onDone = icon.onCropDone, onCancel = icon.onCropCancel)
    }
    if (askSave) {
        ConsoleDialog(
            title = stringResource(Res.string.unsaved_title),
            confirm = stringResource(Res.string.action_save),
            onConfirm = {
                askSave = false
                onSave()
            },
            confirmEnabled = state.canSave,
            dismiss = stringResource(Res.string.unsaved_discard),
            onDismiss = {
                askSave = false
                onClose()
            },
            onDismissRequest = { askSave = false },
        )
    }
    if (askDelete) {
        ConsoleDialog(
            title = stringResource(Res.string.activity_delete_confirm),
            confirm = stringResource(Res.string.action_delete),
            onConfirm = {
                askDelete = false
                onDelete()
            },
            dismiss = stringResource(Res.string.action_cancel),
            onDismissRequest = { askDelete = false },
        )
    }
}

/** Иконка в круге и «СМЕНИТЬ ИКОНКУ» под ней, справа — бирка «НАЗВАНИЕ» и утопленное поле. */
@Composable
private fun IconAndName(
    state: ActivityEditUiState,
    onEdit: ((ActivityDraft) -> ActivityDraft) -> Unit,
    onPickIcon: () -> Unit,
) {
    Row(
        Modifier.padding(horizontal = Dimens.screenPadding, vertical = Dimens.gap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.gapLarge),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ActivityIconView(
                state.draft.icon,
                state.draft.colorKey,
                Dimens.iconHero,
                Modifier.extraTapArea(enabled = !state.iconBusy, onClick = onPickIcon),
            )
            LinkLabel(stringResource(Res.string.activity_change_emoji), onPickIcon, arrow = false, enabled = !state.iconBusy)
        }
        Column(Modifier.weight(1f)) {
            ConsoleTextField(
                state.draft.name,
                onValueChange = { name -> onEdit { it.copy(name = name) } },
                label = stringResource(Res.string.activity_name),
            )
        }
    }
}

/**
 * Второе место нажатия рядом с подписанной кнопкой (иконка над «Сменить иконку»): пальцу —
 * лишний простор, а VoiceOver его пропускает — иначе он находит безымянную кнопку-дубль.
 */
private fun Modifier.extraTapArea(enabled: Boolean = true, onClick: () -> Unit): Modifier =
    semantics { hideFromAccessibility() }.clickable(enabled = enabled, onClick = onClick)

/** Низ карточки: тихая кнопка (в архив / из архива / удалить) и пояснение под ней. */
@Composable
private fun RemoveBlock(state: ActivityEditUiState, onSetArchived: (Boolean) -> Unit, onAskDelete: () -> Unit) {
    Column(
        Modifier.padding(horizontal = Dimens.screenPadding, vertical = Dimens.gap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when {
            state.isArchived -> QuietButton(
                stringResource(Res.string.activity_unarchive),
                onClick = { onSetArchived(false) },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
                icon = { Icon(AppIcons.UnarchiveOutlined, null, modifier = Modifier.size(Dimens.buttonIcon)) },
            )
            state.hasHistory -> QuietButton(
                stringResource(Res.string.activity_archive),
                onClick = { onSetArchived(true) },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
                icon = { Icon(AppIcons.ArchiveOutlined, null, modifier = Modifier.size(Dimens.buttonIcon)) },
            )
            else -> QuietButton(
                stringResource(Res.string.action_delete),
                onClick = onAskDelete,
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
                icon = { Icon(AppIcons.DeleteOutlined, null, modifier = Modifier.size(Dimens.buttonIcon)) },
            )
        }
        if (state.hasHistory && !state.isArchived) {
            Text(
                stringResource(Res.string.activity_archive_hint),
                style = MaterialTheme.typography.bodySmall,
                color = ConsoleTheme.colors.text500,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Dimens.gap, start = Dimens.gap, end = Dimens.gap),
            )
        }
    }
}
