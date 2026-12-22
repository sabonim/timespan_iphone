package com.sabonim.timespan.platform.noise

import com.sabonim.timespan.core.ui.AppForeground
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.data.settings.PomodoroNoise
import com.sabonim.timespan.domain.pomodoro.NoiseRules
import com.sabonim.timespan.platform.audio.AudioInterruptions
import com.sabonim.timespan.platform.audio.PhoneAudio
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_noise_failed
import com.sabonim.timespan.resources.error_noise_file_gone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Фоновый шум: выполняет команду [NoiseRules]. Как NoiseController, NoiseFocus и NoisePlayer
 * Android-версии вместе:
 * - звук занял кто-то другой (звонок, своя музыка) — шум молчит, [yielded]; помеха кончилась и
 *   система советует продолжить — продолжает сам, иначе — только по просьбе человека ([resume]):
 *   новая фаза чужую музыку не перебивает;
 * - помодоро кончилось — уступка забыта;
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

    private val _yielded = MutableStateFlow(false)

    /** Шум молчит: играет другое приложение. Экран помодоро предлагает включить снова. */
    val yielded: StateFlow<Boolean> = _yielded.asStateFlow()

    init {
        audio.listen(this)
    }

    suspend fun apply(command: NoiseRules.Command?) = mutex.withLock {
        wanted = command
        if (!foreground.visible.value || command != failed) failed = null
        play()
    }

    /** Человек попросил шум снова (кнопка на экране помодоро, выбор шума в настройках). */
    fun resume() = replay()

    override fun mayResume() = replay()

    override fun interrupted() {
        // Без шума звук отнимать не у кого (мелодия сигнала не в счёт)
        if (wanted != null) _yielded.value = true
    }

    private fun replay() {
        scope.launch {
            mutex.withLock {
                _yielded.value = false
                failed = null
                play()
            }
        }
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
                audio.setLoopVolume(volume)
                return
            }
            loaded = null
            audio.loop(files.path(command.noise, command.file) ?: throw IllegalStateException("noise file missing"), volume)
            loaded = key
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Прежний шум мог ещё играть, а помним мы его уже забытым — некому было бы остановить
            audio.stopLoop()
            if (!foreground.visible.value || command == null) return
            failed = command
            messages.reportError(if (command.noise == PomodoroNoise.FILE) Res.string.error_noise_file_gone else Res.string.error_noise_failed, e)
        }
    }
}
