package com.sabonim.timespan.platform.audio

import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.PomodoroSound
import com.sabonim.timespan.domain.model.PomodoroPhase
import com.sabonim.timespan.domain.model.PomodoroState
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.melody_bell
import com.sabonim.timespan.resources.melody_bird_flutes
import com.sabonim.timespan.resources.melody_birds
import com.sabonim.timespan.resources.melody_bowl
import com.sabonim.timespan.resources.melody_chime
import com.sabonim.timespan.resources.melody_church_bells
import com.sabonim.timespan.resources.melody_coins
import com.sabonim.timespan.resources.melody_cuckoo
import com.sabonim.timespan.resources.melody_drop
import com.sabonim.timespan.resources.melody_fanfare
import com.sabonim.timespan.resources.melody_flute
import com.sabonim.timespan.resources.melody_frog
import com.sabonim.timespan.resources.melody_gong
import com.sabonim.timespan.resources.melody_guitar
import com.sabonim.timespan.resources.melody_harp
import com.sabonim.timespan.resources.melody_kalimba
import com.sabonim.timespan.resources.melody_kalimba_up
import com.sabonim.timespan.resources.melody_magic
import com.sabonim.timespan.resources.melody_marimba
import com.sabonim.timespan.resources.melody_music_box
import com.sabonim.timespan.resources.melody_piano
import com.sabonim.timespan.resources.melody_sleigh_bells
import com.sabonim.timespan.resources.melody_surf
import com.sabonim.timespan.resources.melody_twinkle
import com.sabonim.timespan.resources.melody_xylophone
import okio.Path
import org.jetbrains.compose.resources.StringResource

/**
 * Свои мелодии сигналов: звуки телефона iOS приложениям не даёт (PLAN.md, раздел 4). Файлы
 * `iosApp/App/Sounds/<key>.caf` делает `tools/make_sounds.py`; IMA4 и µLaw в caf короче 30 секунд
 * годятся и для уведомления (developer.apple.com/documentation/usernotifications/unnotificationsound,
 * прочитано 22.12.2026). Часть — из библиотеки Sonniss: в открытом репозитории только шифрованный архив
 * (tools/make_library.py).
 *
 * Порядок — как в списке на экране, порядок и названия выбрал пользователь (24.12.2026): название — по впечатлению
 * («Рассвет»), а ключ говорит, как звук сделан (harp). Ключи не менять: они в настройках на телефоне.
 */
enum class PomodoroMelody(val key: String, val title: StringResource) {
    GUITAR("guitar", Res.string.melody_guitar),
    CHIME("chime", Res.string.melody_chime),
    SLEIGH_BELLS("sleigh_bells", Res.string.melody_sleigh_bells),
    PIANO("piano", Res.string.melody_piano),
    FLUTE("flute", Res.string.melody_flute),
    HARP("harp", Res.string.melody_harp),
    FANFARE("fanfare", Res.string.melody_fanfare),
    XYLOPHONE("xylophone", Res.string.melody_xylophone),
    MARIMBA("marimba", Res.string.melody_marimba),
    KALIMBA("kalimba", Res.string.melody_kalimba),
    BELL("bell", Res.string.melody_bell),
    KALIMBA_UP("kalimba_up", Res.string.melody_kalimba_up),
    MUSIC_BOX("music_box", Res.string.melody_music_box),
    DROP("drop", Res.string.melody_drop),
    TWINKLE("twinkle", Res.string.melody_twinkle),
    COINS("coins", Res.string.melody_coins),
    CUCKOO("cuckoo", Res.string.melody_cuckoo),
    BIRDS("birds", Res.string.melody_birds),
    BIRD_FLUTES("bird_flutes", Res.string.melody_bird_flutes),
    FROG("frog", Res.string.melody_frog),
    SURF("surf", Res.string.melody_surf),
    MAGIC("magic", Res.string.melody_magic),
    BOWL("bowl", Res.string.melody_bowl),
    CHURCH_BELLS("church_bells", Res.string.melody_church_bells),
    GONG("gong", Res.string.melody_gong),
    ;

    val fileName: String get() = "$key.caf"

    companion object {
        /** Не выбрана или незнакомая (адрес звука Android из бэкапа) — своя для начала фокуса и перерыва. */
        fun of(sound: PomodoroSound, settings: PomodoroSettings): PomodoroMelody =
            entries.firstOrNull { it.key == settings.sounds[sound] } ?: default(sound)

        fun default(sound: PomodoroSound): PomodoroMelody = when (sound) {
            PomodoroSound.FOCUS -> HARP
            PomodoroSound.BREAK -> GUITAR
        }

        /** Мелодия фазы, которая начинается или ждёт кнопки; null — помодоро не идёт. */
        fun of(state: PomodoroState, settings: PomodoroSettings): PomodoroMelody? {
            val phase = when (state) {
                is PomodoroState.Active -> state.segment.phase
                is PomodoroState.Awaiting -> state.next
                PomodoroState.Idle -> return null
            }
            return of(if (phase == PomodoroPhase.FOCUS) PomodoroSound.FOCUS else PomodoroSound.BREAK, settings)
        }
    }
}

/** Звук телефона (на iPhone — AVFAudio, iosMain). Что и когда играть, решают [NoiseController] и PomodoroAlerts. */
interface PhoneAudio {
    /** Короткий сигнал при открытом приложении; громкость и беззвучный режим — как у телефона. Шум на это время смолкает. */
    suspend fun playMelody(melody: PomodoroMelody)

    suspend fun vibrate()

    /** Играть файл [path] по кругу вместо прежнего. Файл не звук — [SoundUnreadable], система не дала играть — [SoundRefused]. */
    suspend fun loop(path: Path, volume: Float)

    /** Продолжить прерванный шум с того же места; false — продолжать нечего. Не дали играть — [SoundRefused]. */
    suspend fun resumeLoop(volume: Float): Boolean

    suspend fun setLoopVolume(volume: Float)

    /** Шум играет или ждёт, пока доиграет мелодия. */
    suspend fun isLooping(): Boolean

    suspend fun stopLoop()

    /** Играет ли сейчас другое приложение (музыка, видео) — его не перебиваем. */
    suspend fun othersPlaying(): Boolean

    /** Звук отняли (звонок, музыка другого приложения) и вернули — кому сообщить. */
    fun listen(listener: AudioInterruptions)
}

/** Файл есть, но это не звук или формат iPhone не знает. */
class SoundUnreadable(val code: String) : Exception("sound not opened: $code")

/** Система не дала играть; [code] — её ответ, без него по жалобе с телефона причину не найти. */
class SoundRefused(val code: String) : Exception("sound refused: $code")

interface AudioInterruptions {
    fun interrupted()

    /** Отключились наушники или колонка. */
    fun unplugged()

    /** Приложение усыпляли, и звук погас вместе с ним; чужого звука не было. */
    fun wokenUp()

    /** Помеха кончилась, и система советует продолжить. */
    fun mayResume()
}

/** Без звука: тесты и Windows. */
object NoAudio : PhoneAudio {
    override suspend fun playMelody(melody: PomodoroMelody) = Unit
    override suspend fun vibrate() = Unit
    override suspend fun loop(path: Path, volume: Float) = Unit
    override suspend fun resumeLoop(volume: Float) = false
    override suspend fun setLoopVolume(volume: Float) = Unit
    override suspend fun isLooping() = false
    override suspend fun stopLoop() = Unit
    override suspend fun othersPlaying() = false
    override fun listen(listener: AudioInterruptions) = Unit
}
