package com.sabonim.timespan.platform.noise

import com.sabonim.timespan.core.ui.AppForeground
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.data.settings.PomodoroNoise
import com.sabonim.timespan.domain.pomodoro.NoiseRules
import com.sabonim.timespan.platform.audio.AudioInterruptions
import com.sabonim.timespan.platform.audio.PhoneAudio
import com.sabonim.timespan.platform.audio.SoundRefused
import com.sabonim.timespan.platform.audio.SoundUnreadable
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_noise_failed
import com.sabonim.timespan.resources.error_noise_file_gone
import com.sabonim.timespan.resources.error_noise_file_unplayable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.milliseconds

/**
 * Фоновый шум: выполняет команду [NoiseRules]. Как NoiseController, NoiseFocus и NoisePlayer
 * Android-версии вместе:
 * - звук занял кто-то другой (звонок, своя музыка) — шум молчит, [yielded]; помеха кончилась и
 *   система советует продолжить — продолжает сам, иначе — только по просьбе человека ([resume]):
 *   новая фаза чужую музыку не перебивает;
 * - система не всегда говорит, что помеха кончилась: в тихом перерыве посмотрели видео — и новый фокус
 *   молчал бы. Поэтому, когда шум снова должен стать слышен, а чужого звука уже нет, уступка забыта;
 * - помодоро кончилось — уступка забыта;
 * - система не дала играть (приложение только выходит на экран) — ещё две попытки, [RETRIES], и лишь потом сообщение;
 * - из фона звук включается не всегда (iOS решает сама) — попробуем, когда приложение откроют;
 *   о сбое говорим, только если приложение на экране.
 */
class NoiseController(
    private val audio: PhoneAudio,
    private val files: NoiseFiles,
    private val foreground: AppForeground,
    private val messages: UserMessages,
    private val scope: CoroutineScope,
) : AudioInterruptions {
    private val mutex = Mutex()
    private var wanted: NoiseRules.Command? = null

    /** Что сейчас в проигрывателе: вид и файл. */
    private var loaded: Pair<PomodoroNoise, String?>? = null

    /** Не вышло на экране: не повторять на каждую синхронизацию, пока команда или видимость не сменятся. */
    private var failed: NoiseRules.Command? = null

    /** Сколько раз подряд не вышло с этой командой. */
    private var attempts = 0

    private val _yielded = MutableStateFlow(false)

    /** Шум молчит: играет другое приложение. Экран помодоро предлагает включить снова. */
    val yielded: StateFlow<Boolean> = _yielded.asStateFlow()

    init {
        audio.listen(this)
    }

    suspend fun apply(command: NoiseRules.Command?) = mutex.withLock {
        val heardAgain = command?.audible == true && wanted?.audible != true
        if (!foreground.visible.value || command != wanted) attempts = 0
        wanted = command
        if (!foreground.visible.value || command != failed) failed = null
        if (_yielded.value && heardAgain && !audio.othersPlaying()) _yielded.value = false
        play()
    }

    /**
     * Человек выбрал шум в настройках — просьба о звуке, как [resume]. Команда с новым выбором придёт из
     * синхронизации; до неё [wanted] — прежний шум, а его файл уже могли удалить: его не включаем.
     */
    suspend fun chosen(noise: PomodoroNoise, file: String?) = mutex.withLock {
        forgive()
        if (wanted?.noise == noise && wanted?.file == file) play()
    }

    /** Человек попросил шум снова (кнопка на экране помодоро). */
    fun resume() = replay()

    override fun mayResume() = replay()

    override fun wokenUp() {
        scope.launch { mutex.withLock { play() } }
    }

    override fun interrupted() {
        // Без шума звук отнимать не у кого (мелодия сигнала не в счёт)
        if (wanted != null) _yielded.value = true
    }

    private fun replay() {
        scope.launch {
            mutex.withLock {
                forgive()
                play()
            }
        }
    }

    /** Забыть уступку и прошлые неудачи. */
    private fun forgive() {
        _yielded.value = false
        failed = null
        attempts = 0
    }

    private suspend fun play() {
        val command = wanted
        try {
            if (command == null) {
                _yielded.value = false
                if (loaded != null) audio.stopLoop()
                loaded = null
                return
            }
            if (_yielded.value || failed == command) return
            val volume = if (command.audible) 1f else 0f
            val key = command.noise to command.file
            if (loaded == key && audio.isLooping()) {
                attempts = 0
                audio.setLoopVolume(volume)
                return
            }
            loaded = null
            audio.loop(files.path(command.noise, command.file) ?: throw NoiseFileMissing(), volume)
            loaded = key
            attempts = 0
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Прежний шум мог ещё играть, а помним мы его уже забытым — некому было бы остановить
            audio.stopLoop()
            if (!foreground.visible.value || command == null) return
            if (attempts < RETRIES.size) {
                val pause = RETRIES[attempts++]
                scope.launch {
                    delay(pause)
                    mutex.withLock { play() }
                }
                return
            }
            failed = command
            when (e) {
                is NoiseFileMissing -> messages.reportError(Res.string.error_noise_file_gone, e)
                is SoundUnreadable -> messages.reportError(Res.string.error_noise_file_unplayable, e)
                else -> messages.reportError(Res.string.error_noise_failed, e, (e as? SoundRefused)?.code ?: e::class.simpleName.orEmpty())
            }
        }
    }

    private class NoiseFileMissing : Exception("noise file missing")

    private companion object {
        val RETRIES = listOf(400.milliseconds, 1200.milliseconds)
    }
}
