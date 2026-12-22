package com.sabonim.timespan.feature.pomodoro

import com.sabonim.timespan.resources.*
import org.jetbrains.compose.resources.*
import com.sabonim.timespan.core.ui.durationTexts
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import com.sabonim.timespan.core.ui.appViewModel
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sabonim.timespan.core.time.DurationFormatter
import com.sabonim.timespan.core.ui.LocalAppContainer
import com.sabonim.timespan.core.ui.components.ConsoleDialog
import com.sabonim.timespan.core.ui.components.Tomato
import com.sabonim.timespan.platform.audio.PomodoroMelody
import com.sabonim.timespan.platform.audio.rememberAudioPicker
import com.sabonim.timespan.platform.icons.rememberPhotoPicker
import com.sabonim.timespan.core.ui.components.AboutPanel
import com.sabonim.timespan.core.ui.components.CardDivider
import com.sabonim.timespan.core.ui.components.ChoiceChip
import com.sabonim.timespan.core.ui.components.ConsoleTopBar
import com.sabonim.timespan.core.ui.components.LinkLabel
import com.sabonim.timespan.core.ui.components.PomodoroPicture
import com.sabonim.timespan.core.ui.components.SectionLabel
import com.sabonim.timespan.core.ui.components.SampleTile
import com.sabonim.timespan.core.ui.components.SettingRow
import com.sabonim.timespan.core.ui.components.SettingsSection
import com.sabonim.timespan.core.ui.components.Stepper
import com.sabonim.timespan.core.ui.components.SwitchSettingRow
import com.sabonim.timespan.core.ui.components.ValueStyle
import com.sabonim.timespan.core.ui.theme.ConsoleTheme
import com.sabonim.timespan.core.ui.theme.Dimens
import com.sabonim.timespan.data.settings.PomodoroFace
import com.sabonim.timespan.data.settings.PomodoroLength
import com.sabonim.timespan.data.settings.PomodoroNoise
import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.PomodoroSound
import com.sabonim.timespan.data.settings.PomodoroSwitch
import androidx.compose.foundation.selection.selectableGroup
import com.sabonim.timespan.core.ui.components.consoleScroll

@Composable
fun PomodoroSettingsRoute(
    onBack: () -> Unit,
    viewModel: PomodoroSettingsViewModel = appViewModel { c ->
        PomodoroSettingsViewModel(c.settings, c.notificationAccess, c.messages, c.iconImages, c.iconUsage, c.noise, c.noiseFiles, c.audio)
    },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val messages = LocalAppContainer.current.messages
    // Для какого звука открыт список мелодий
    var picking by rememberSaveable { mutableStateOf<PomodoroSound?>(null) }
    // Окна выбора фото и файла iPhone показывает поверх приложения — это не уход (строгий режим)
    val openPhotos = rememberPhotoPicker(viewModel::pickPicture)
    val openFiles = rememberAudioPicker(viewModel::pickNoiseFile)
    val pickNoiseFile = { if (!openFiles()) messages.inform(Res.string.error_noise_file_keep) }
    PomodoroSettingsScreen(
        state = state,
        onBack = onBack,
        onStep = { length, up -> viewModel.step(length, up) },
        onSwitch = { switch, enabled -> viewModel.setSwitch(switch, enabled) },
        onFace = { viewModel.setFace(it) },
        // «Свой файл» без файла — сразу выбрать его
        onNoise = { noise ->
            if (noise == PomodoroNoise.FILE && state.settings.noiseFile == null) pickNoiseFile() else viewModel.setNoise(noise)
        },
        onPickNoiseFile = pickNoiseFile,
        onPickSound = { picking = it },
        onPickPicture = { if (!openPhotos()) messages.inform(Res.string.error_no_photo_picker) },
        onResetPicture = viewModel::resetPicture,
    )
    picking?.let { sound ->
        MelodyDialog(
            current = PomodoroMelody.of(sound, state.settings),
            onListen = { viewModel.listen(it) },
            onPick = {
                viewModel.setSound(sound, it)
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
}

/** Список мелодий: нажатие — послушать, «Сохранить» — выбрать (как системный список звуков Android). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MelodyDialog(current: PomodoroMelody, onListen: (PomodoroMelody) -> Unit, onPick: (PomodoroMelody) -> Unit, onDismiss: () -> Unit) {
    var chosen by rememberSaveable { mutableStateOf(current) }
    ConsoleDialog(
        title = stringResource(Res.string.pomodoro_sound_picker_title),
        confirm = stringResource(Res.string.action_save),
        onConfirm = { onPick(chosen) },
        onDismissRequest = onDismiss,
        dismiss = stringResource(Res.string.action_cancel),
        text = stringResource(Res.string.pomodoro_sound_picker_hint),
    ) {
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Dimens.gap), verticalArrangement = Arrangement.spacedBy(Dimens.gap)) {
            PomodoroMelody.entries.forEach { melody ->
                ChoiceChip(
                    text = stringResource(melody.title),
                    selected = melody == chosen,
                    onClick = {
                        chosen = melody
                        onListen(melody)
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PomodoroSettingsScreen(
    state: PomodoroSettingsUiState,
    onBack: () -> Unit,
    onStep: (PomodoroLength, Boolean) -> Unit,
    onSwitch: (PomodoroSwitch, Boolean) -> Unit,
    onFace: (PomodoroFace) -> Unit,
    onNoise: (PomodoroNoise) -> Unit,
    onPickSound: (PomodoroSound) -> Unit,
    onPickPicture: () -> Unit,
    onResetPicture: () -> Unit,
    onPickNoiseFile: () -> Unit,
) {
    Scaffold(
        topBar = {
            ConsoleTopBar(stringResource(Res.string.pomodoro_settings_title), onBack)
        },
    ) { padding ->
        if (state.loading) return@Scaffold
        val settings = state.settings
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consoleScroll(rememberScrollState()),
        ) {
            AboutPanel(
                title = stringResource(Res.string.pomodoro_about_title),
                text = stringResource(Res.string.pomodoro_about_text),
                icon = { Tomato(Dimens.tomatoInline) },
                modifier = Modifier.padding(horizontal = Dimens.screenPadding, vertical = Dimens.gap),
            )
            SettingsSection(stringResource(Res.string.pomodoro_section_time)) {
                PomodoroLength.entries.forEachIndexed { i, length ->
                    if (i > 0) CardDivider()
                    LengthRow(length, settings[length], onStep)
                }
            }
            SettingsSection(stringResource(Res.string.pomodoro_section_auto_start)) {
                SwitchRow(PomodoroSwitch.AUTO_START_BREAKS, settings, onSwitch)
                CardDivider()
                SwitchRow(PomodoroSwitch.AUTO_START_FOCUS, settings, onSwitch)
            }
            SettingsSection(stringResource(Res.string.pomodoro_section_signals)) {
                SwitchRow(PomodoroSwitch.SOUND, settings, onSwitch)
                if (settings[PomodoroSwitch.SOUND]) {
                    CardDivider()
                    SoundRow(PomodoroSound.FOCUS, settings, onPickSound)
                    CardDivider()
                    SoundRow(PomodoroSound.BREAK, settings, onPickSound)
                }
                CardDivider()
                SwitchRow(PomodoroSwitch.VIBRATION, settings, onSwitch)
                CardDivider()
                SwitchRow(PomodoroSwitch.NOTIFICATIONS, settings, onSwitch)
            }
            SettingsSection(stringResource(Res.string.pomodoro_section_noise)) {
                SettingRow(
                    title = stringResource(Res.string.pomodoro_noise),
                    help = stringResource(Res.string.pomodoro_noise_help),
                ) {}
                NoisePicker(settings.noise, onNoise)
                if (settings.noise == PomodoroNoise.FILE) {
                    // Название файла не прочиталось — просто «Свой файл», а не пустое «Файл:»
                    val fileTitle = settings.noiseFileName?.takeIf { it.isNotBlank() }
                        ?.let { stringResource(Res.string.pomodoro_noise_file_name, it) } ?: stringResource(Res.string.pomodoro_noise_file)
                    // Как в макете: название файла мелким светлым текстом, справа «ДРУГОЙ»
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = Dimens.gap),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.gap),
                    ) {
                        Text(fileTitle, style = MaterialTheme.typography.bodySmall, color = ConsoleTheme.colors.text400, modifier = Modifier.weight(1f))
                        LinkLabel(
                            stringResource(Res.string.pomodoro_noise_file_pick),
                            onPickNoiseFile,
                            arrow = false,
                            spoken = stringResource(Res.string.pomodoro_noise_file_pick_spoken),
                        )
                    }
                }
                CardDivider()
                SwitchRow(PomodoroSwitch.NOISE_IN_BREAKS, settings, onSwitch)
            }
            SettingsSection(stringResource(Res.string.pomodoro_section_focus_mode)) {
                SwitchRow(PomodoroSwitch.STRICT_MODE, settings, onSwitch)
                if (settings[PomodoroSwitch.STRICT_MODE] && state.notificationsOff) {
                    Text(
                        stringResource(Res.string.pomodoro_strict_needs_notifications),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                CardDivider()
                // Включить «Не беспокоить» за человека iPhone не даёт — подсказка, как сделать самому (решение пользователя 22.12.2026)
                SettingRow(title = stringResource(Res.string.pomodoro_dnd), hint = stringResource(Res.string.pomodoro_dnd_hint)) {}
            }
            // Как в макете: плитки циферблатов под подписью без карточки, остальное — в карточке ниже
            Column(Modifier.padding(horizontal = Dimens.screenPadding, vertical = Dimens.gap)) {
                SectionLabel(stringResource(Res.string.pomodoro_section_screen), Modifier.padding(horizontal = Dimens.gapSmall))
                FacePicker(settings.face, onFace)
            }
            SettingsSection(title = null) {
                SwitchRow(PomodoroSwitch.KEEP_SCREEN_ON, settings, onSwitch)
                CardDivider()
                PictureRow(settings.picture, state.pictureBusy, onPickPicture, onResetPicture)
            }
        }
    }
}

/** Картинка под таймером (в «Отличной работе!» всегда помидорка с кубком): образец, «Выбрать фото», «Вернуть помидорку». */
@Composable
private fun PictureRow(picture: String?, busy: Boolean, onPick: () -> Unit, onReset: () -> Unit) {
    SettingRow(title = stringResource(Res.string.pomodoro_picture), hint = stringResource(Res.string.pomodoro_picture_hint)) {}
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.gap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.gapLarge),
    ) {
        PomodoroPicture(picture, Modifier.weight(1f), maxWidth = Dimens.pomodoroPictureSample)
        Column(Modifier.weight(1f)) {
            LinkLabel(stringResource(Res.string.pomodoro_picture_pick), onPick, arrow = false, enabled = !busy)
            if (picture != null) {
                LinkLabel(stringResource(Res.string.pomodoro_picture_reset), onReset, arrow = false, enabled = !busy)
            }
        }
    }
}

/**
 * Образцы циферблата рядом — выбор видом, а не словом. Образец показывает
 * фокус, прошедший на 40 %: видно, как каждый вид убывает.
 */
@Composable
private fun FacePicker(current: PomodoroFace, onPick: (PomodoroFace) -> Unit) {
    val sampleLength = SAMPLE_MINUTES.minutes
    val sampleLeft: Duration = sampleLength * SAMPLE_LEFT
    // Три образца в ряд (макет пользователя)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.gap),
        verticalArrangement = Arrangement.spacedBy(Dimens.gap),
    ) {
        PomodoroFace.entries.chunked(FACE_COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.gap)) {
                row.forEach { face ->
                    val title = stringResource(
                        when (face) {
                            PomodoroFace.ARC -> Res.string.pomodoro_face_arc
                            PomodoroFace.HOURGLASS -> Res.string.pomodoro_face_hourglass
                            PomodoroFace.GRID -> Res.string.pomodoro_face_grid
                            PomodoroFace.DOTS -> Res.string.clock_dots
                            PomodoroFace.DRUMS -> Res.string.clock_drums
                            PomodoroFace.FLIP -> Res.string.clock_flip
                        },
                    )
                    SampleTile(title, selected = face == current, onClick = { onPick(face) }, Modifier.weight(1f)) {
                        PomodoroFaceView(
                            face = face,
                            remaining = sampleLeft,
                            length = sampleLength,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(Dimens.pomodoroFaceSample),
                            sample = true,
                        )
                    }
                }
                repeat(FACE_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private const val FACE_COLUMNS = 3

/** Выкл / белый / розовый / коричневый — чипами, как другие выборы в настройках. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoisePicker(current: PomodoroNoise, onPick: (PomodoroNoise) -> Unit) {
    FlowRow(Modifier.selectableGroup().padding(bottom = Dimens.gap), horizontalArrangement = Arrangement.spacedBy(Dimens.gap), verticalArrangement = Arrangement.spacedBy(Dimens.gap)) {
        PomodoroNoise.entries.forEach { noise ->
            ChoiceChip(
                text = stringResource(
                    when (noise) {
                        PomodoroNoise.OFF -> Res.string.pomodoro_noise_off
                        PomodoroNoise.WHITE -> Res.string.pomodoro_noise_white
                        PomodoroNoise.PINK -> Res.string.pomodoro_noise_pink
                        PomodoroNoise.BROWN -> Res.string.pomodoro_noise_brown
                        PomodoroNoise.BLUE -> Res.string.pomodoro_noise_blue
                        PomodoroNoise.VIOLET -> Res.string.pomodoro_noise_violet
                        PomodoroNoise.GREY -> Res.string.pomodoro_noise_grey
                        PomodoroNoise.GREEN -> Res.string.pomodoro_noise_green
                        PomodoroNoise.RAIN -> Res.string.pomodoro_noise_rain
                        PomodoroNoise.WIND -> Res.string.pomodoro_noise_wind
                        PomodoroNoise.FILE -> Res.string.pomodoro_noise_file
                    },
                ),
                selected = noise == current,
                onClick = { onPick(noise) },
            )
        }
    }
}

private const val SAMPLE_MINUTES = 25
private const val SAMPLE_LEFT = 0.6

@Composable
private fun SwitchRow(switch: PomodoroSwitch, settings: PomodoroSettings, onSwitch: (PomodoroSwitch, Boolean) -> Unit) {
    val (title, help) = when (switch) {
        PomodoroSwitch.AUTO_START_BREAKS -> Res.string.pomodoro_auto_start_breaks to Res.string.pomodoro_auto_start_breaks_help
        PomodoroSwitch.AUTO_START_FOCUS -> Res.string.pomodoro_auto_start_focus to Res.string.pomodoro_auto_start_focus_help
        // Звук, вибрация и пуш-уведомление — три разных сигнала (решение пользователя: не смешивать)
        PomodoroSwitch.SOUND -> Res.string.pomodoro_signal_sound to Res.string.pomodoro_signal_sound_help
        PomodoroSwitch.VIBRATION -> Res.string.pomodoro_signal_vibration to Res.string.pomodoro_signal_vibration_help
        PomodoroSwitch.NOTIFICATIONS -> Res.string.pomodoro_notifications to Res.string.pomodoro_notifications_help
        PomodoroSwitch.KEEP_SCREEN_ON -> Res.string.pomodoro_keep_screen_on to Res.string.pomodoro_keep_screen_on_help
        PomodoroSwitch.STRICT_MODE -> Res.string.pomodoro_strict_mode to Res.string.pomodoro_strict_mode_help
        // Переключателя нет (подсказка вместо него); значение живёт только ради бэкапа Android
        PomodoroSwitch.DO_NOT_DISTURB -> return
        PomodoroSwitch.NOISE_IN_BREAKS -> Res.string.pomodoro_noise_in_breaks to null
    }
    SwitchSettingRow(
        title = stringResource(title),
        checked = settings[switch],
        onChange = { onSwitch(switch, it) },
        help = help?.let { stringResource(it) },
    )
}

/** «Мелодия начала фокуса — Колокольчик»: нажатие — список мелодий. */
@Composable
private fun SoundRow(sound: PomodoroSound, settings: PomodoroSettings, onPick: (PomodoroSound) -> Unit) {
    val name = stringResource(PomodoroMelody.of(sound, settings).title)
    // Название звука — справа, как значение у других настроек (решение пользователя)
    Box(Modifier.clickable(role = Role.Button) { onPick(sound) }.padding(vertical = Dimens.gap)) {
        SettingRow(
            title = stringResource(if (sound == PomodoroSound.FOCUS) Res.string.pomodoro_sound_focus else Res.string.pomodoro_sound_break),
        ) {
            // Значение — моноширинным янтарным (lp-value макета)
            Text(
                name,
                style = ValueStyle,
                color = ConsoleTheme.colors.amberText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .widthIn(max = Dimens.soundNameMax)
                    .padding(start = Dimens.gap),
            )
        }
    }
}

@Composable
private fun LengthRow(length: PomodoroLength, value: Int, onStep: (PomodoroLength, Boolean) -> Unit) {
    val resources = durationTexts()
    val title = stringResource(
        when (length) {
            PomodoroLength.FOCUS -> Res.string.pomodoro_focus
            PomodoroLength.SHORT_BREAK -> Res.string.pomodoro_short_break
            PomodoroLength.LONG_BREAK -> Res.string.pomodoro_long_break
            PomodoroLength.LONG_BREAK_EVERY -> Res.string.pomodoro_long_break_every
        },
    )
    val shown = when (length) {
        PomodoroLength.LONG_BREAK_EVERY -> pluralStringResource(Res.plurals.pomodoro_cycles, value, value)
        else -> DurationFormatter.words(resources, value.minutes)
    }
    val help = if (length == PomodoroLength.LONG_BREAK_EVERY) stringResource(Res.string.pomodoro_long_break_every_help) else null
    SettingRow(title = title, help = help) {
        Stepper(
            value = shown,
            onDecrease = { onStep(length, false) },
            onIncrease = { onStep(length, true) },
            canDecrease = PomodoroSettingsViewModel.stepped(length, value, up = false) != null,
            canIncrease = PomodoroSettingsViewModel.stepped(length, value, up = true) != null,
            decreaseLabel = stringResource(Res.string.action_less, title),
            increaseLabel = stringResource(Res.string.action_more, title),
        )
    }
}
