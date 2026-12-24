package com.sabonim.timespan.feature.pomodoro

import com.sabonim.timespan.platform.audio.PhoneAudio
import com.sabonim.timespan.platform.audio.PickedAudio
import com.sabonim.timespan.platform.audio.PomodoroMelody
import com.sabonim.timespan.platform.icons.PickedPhoto
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_icon_failed
import com.sabonim.timespan.resources.error_load_failed
import com.sabonim.timespan.resources.error_noise_file_keep
import com.sabonim.timespan.resources.error_notifications_failed
import com.sabonim.timespan.resources.error_save_failed
import okio.IOException
import org.jetbrains.compose.resources.StringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.core.ui.catchReporting
import com.sabonim.timespan.core.ui.launchReporting
import com.sabonim.timespan.data.files.IconUsage
import com.sabonim.timespan.data.settings.PomodoroLength
import com.sabonim.timespan.data.settings.PomodoroFace
import com.sabonim.timespan.data.settings.PomodoroNoise
import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.PomodoroSound
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.data.settings.SettingsRepository
import com.sabonim.timespan.platform.icons.IconImages
import com.sabonim.timespan.platform.noise.NoiseFiles
import com.sabonim.timespan.platform.noise.NoiseController
import com.sabonim.timespan.platform.notifications.NotificationAccess
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class PomodoroSettingsUiState(
    val loading: Boolean = true,
    val settings: PomodoroSettings = PomodoroSettings(),
    /** Уведомления выключены — в строгом режиме не будет видно предупреждения. */
    val notificationsOff: Boolean = false,
    /** Своя картинка читается и сохраняется. */
    val pictureBusy: Boolean = false,
)

class PomodoroSettingsViewModel(
    private val settings: SettingsRepository,
    access: NotificationAccess,
    private val messages: UserMessages,
    private val images: IconImages,
    private val usage: IconUsage,
    private val noise: NoiseController,
    private val noiseFiles: NoiseFiles,
    private val audio: PhoneAudio,
) : ViewModel() {

    private val pictureBusy = MutableStateFlow(false)

    val state: StateFlow<PomodoroSettingsUiState> = combine(settings.settings, access.enabled, pictureBusy) { s, notifications, busy ->
        PomodoroSettingsUiState(loading = false, settings = s.pomodoro, notificationsOff = !notifications, pictureBusy = busy)
    }
        .catchReporting(messages, Res.string.error_load_failed, PomodoroSettingsUiState(loading = false))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PomodoroSettingsUiState())

    /** На один шаг диапазона вверх ([up]) или вниз; на краю — ничего. */
    fun step(length: PomodoroLength, up: Boolean) = launchReporting(messages, Res.string.error_save_failed) {
        val next = stepped(length, settings.current().pomodoro[length], up) ?: return@launchReporting
        settings.setPomodoroLength(length, next)
    }

    fun setSwitch(switch: PomodoroSwitch, enabled: Boolean) =
        launchReporting(messages, Res.string.error_save_failed) { settings.setPomodoroSwitch(switch, enabled) }

    /** Выбор шума — явное действие человека: и после «уступил другому приложению» шум снова зазвучит. */
    fun setNoise(kind: PomodoroNoise) = launchReporting(messages, Res.string.error_save_failed) {
        settings.setPomodoroNoise(kind)
        // «Выкл» — не просьба о звуке: иначе шум на миг отнял бы звук у чужой музыки
        if (kind != PomodoroNoise.OFF) noise.chosen(kind, settings.current().pomodoro.noiseFile.takeIf { kind == PomodoroNoise.FILE })
    }

    fun setFace(face: PomodoroFace) = launchReporting(messages, Res.string.error_save_failed) { settings.setPomodoroFace(face) }

    /** Нажали мелодию в списке — послушать; сохраняет [setSound]. */
    fun listen(melody: PomodoroMelody) = launchReporting(messages, Res.string.error_notifications_failed) { audio.playMelody(melody) }

    fun setSound(sound: PomodoroSound, melody: PomodoroMelody) =
        launchReporting(messages, Res.string.error_save_failed) { settings.setPomodoroSound(sound, melody.key) }

    /** Свой аудиофайл для шума: забрать копию, выбрать «Свой файл», прежнюю копию — удалить. */
    fun pickNoiseFile(picked: PickedAudio) = launchReporting(messages, Res.string.error_noise_file_keep) {
        val file = noiseFiles.keep(picked.path)
        val previous = try {
            settings.setNoiseFile(file, picked.name)
        } catch (e: Exception) {
            // Не сохранили — копия ничья
            noiseFiles.release(file)
            throw e
        }
        // Выбор файла — тоже просьба о звуке, как и выбор вида шума
        noise.chosen(PomodoroNoise.FILE, file)
        previous?.takeIf { it != file }?.let { noiseFiles.release(it) }
    }

    /** Своя картинка помодоро из галереи: копия у приложения, прежняя своя — удаляется. */
    fun pickPicture(photo: PickedPhoto) = replacePicture(Res.string.error_icon_failed) { images.savePicture(photo.read) }

    /** Снова «помидорка за ноутбуком». */
    fun resetPicture() = replacePicture(Res.string.error_save_failed) { null }

    private fun replacePicture(error: StringResource, make: suspend () -> String?) {
        // Кнопки выключены, пока идёт замена (экран), — второй раз сюда не попасть
        if (pictureBusy.value) return
        pictureBusy.value = true
        launchReporting(messages, error) {
            try {
                val picture = make()
                usage.changing {
                    // Файл мог пропасть, пока писался (восстановление из бэкапа) — ссылку на пустое место не сохраняем
                    if (picture != null && !keep(picture)) throw IOException("picture file missing")
                    release(settings.setPomodoroPicture(picture))
                }
            } finally {
                pictureBusy.value = false
            }
        }
    }

    companion object {
        /** Соседнее значение в шагах диапазона; null — дальше края. */
        fun stepped(length: PomodoroLength, value: Int, up: Boolean): Int? {
            val range = length.range
            val next = value + if (up) range.step else -range.step
            return next.takeIf { it in range }
        }
    }
}
