package com.sabonim.timespan.platform.audio

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Path
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioPlayerDelegateProtocol
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionInterruptionOptionKey
import platform.AVFAudio.AVAudioSessionInterruptionOptionShouldResume
import platform.AVFAudio.AVAudioSessionInterruptionTypeBegan
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.AVAudioSessionInterruptionWasSuspendedKey
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.secondaryAudioShouldBeSilencedHint
import platform.AVFAudio.setActive
import platform.AudioToolbox.AudioServicesPlaySystemSound
import platform.AudioToolbox.kSystemSoundID_Vibrate
import platform.Foundation.NSBundle
import platform.Foundation.NSError
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.darwin.NSObject

/**
 * Звук iPhone — AVFAudio (developer.apple.com/documentation/avfaudio, прочитано 22.12.2026):
 * - шум: категория playback — «играет при беззвучном режиме и погашенном экране» (в фоне — UIBackgroundModes: audio
 *   в project.yml), AVAudioPlayer.numberOfLoops < 0 — по кругу без конца;
 * - мелодия: ambient — «молчит в беззвучном режиме, не прерывает чужой звук»; если уже идёт шум — поверх него;
 * - «выключайте сессию, когда звук не нужен» (interruptionNotification) — после шума и после мелодии, но не
 *   пока что-то играет: setActive(false) остановил бы звук. notifyOthersOnDeactivation — чужая музыка вернётся.
 *
 * Всё — на главном потоке: там же приходят уведомления о помехах.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosAudio : PhoneAudio {
    private val session get() = AVAudioSession.sharedInstance()
    private var loop: AVAudioPlayer? = null
    private var melody: AVAudioPlayer? = null

    /** Делегата проигрыватель держит слабо — держим сами. */
    private val melodyEnd = MelodyEnd { ended ->
        if (melody === ended) {
            melody = null
            release()
        }
    }

    override suspend fun playMelody(melody: PomodoroMelody) = withContext(Dispatchers.Main) {
        val url = checkNotNull(NSBundle.mainBundle.URLForResource(melody.key, withExtension = "caf")) { "melody file missing" }
        this@IosAudio.melody?.stop()
        if (loop?.playing != true) check("ambient category") { session.setCategory(AVAudioSessionCategoryAmbient, error = it) }
        val player = player(url)
        player.delegate = melodyEnd
        this@IosAudio.melody = player
        check(player.play()) { "melody not started" }
    }

    /** kSystemSoundID_Vibrate: «на некоторых устройствах вибрирует, на остальных ничего не делает». */
    override suspend fun vibrate() = AudioServicesPlaySystemSound(kSystemSoundID_Vibrate)

    override suspend fun loop(path: Path, volume: Float) = withContext(Dispatchers.Main) {
        loop?.stop()
        loop = null
        check("playback category") { session.setCategory(AVAudioSessionCategoryPlayback, error = it) }
        check("session activation") { session.setActive(true, error = it) }
        val player = player(NSURL.fileURLWithPath(path.toString()))
        player.numberOfLoops = -1
        player.volume = volume
        if (!player.play()) throw SoundRefused("play")
        loop = player
    }

    override suspend fun setLoopVolume(volume: Float) = withContext(Dispatchers.Main) {
        loop?.volume = volume
        Unit
    }

    /** «Другое приложение с несмешиваемой сессией играет» (…/avaudiosession/secondaryaudioshouldbesilencedhint, прочитано 24.12.2026). */
    override suspend fun othersPlaying(): Boolean = withContext(Dispatchers.Main) { session.secondaryAudioShouldBeSilencedHint }

    override suspend fun isLooping(): Boolean = withContext(Dispatchers.Main) { loop?.playing == true }

    override suspend fun stopLoop() = withContext(Dispatchers.Main) {
        loop?.stop()
        loop = null
        release()
    }

    private fun release() {
        if (loop != null || melody?.playing == true) return
        // «Сессия всё равно выключается, даже если вернулась ошибка» — ответ не важен
        session.setActive(false, withOptions = AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, error = null)
    }

    override fun listen(listener: AudioInterruptions) {
        NSNotificationCenter.defaultCenter.addObserverForName(AVAudioSessionInterruptionNotification, `object` = null, queue = null) { notification ->
            val info = notification?.userInfo ?: return@addObserverForName
            fun number(key: String?) = (info[key] as? NSNumber)?.unsignedLongValue
            if (number(AVAudioSessionInterruptionTypeKey) == AVAudioSessionInterruptionTypeBegan) {
                // Приложение усыпили, и сессия погасла вместе с ним — это не чужой звук. Приходит с опозданием,
                // когда приложение проснулось (interruptionNotification, прочитано 24.12.2026)
                val slept = (info[AVAudioSessionInterruptionWasSuspendedKey] as? NSNumber)?.boolValue == true
                if (slept) listener.wokenUp() else listener.interrupted()
            } else if (((number(AVAudioSessionInterruptionOptionKey) ?: 0uL) and AVAudioSessionInterruptionOptionShouldResume) != 0uL) {
                listener.mayResume()
            }
        }
    }

    private fun player(url: NSURL): AVAudioPlayer = memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        // Судим по проигрывателю, а не по ошибке: «nil, если ошибка» (…/avaudioplayer/init(contentsof:), прочитано
        // 24.12.2026). nil из конструктора Kotlin превращает в NullPointerException
        val player = try {
            AVAudioPlayer(contentsOfURL = url, error = error.ptr)
        } catch (_: NullPointerException) {
            null
        }
        if (player == null || player.duration <= 0.0) throw SoundUnreadable("${error.value?.code ?: "empty"}")
        player
    }

    private fun check(what: String, call: (CPointer<ObjCObjectVar<NSError?>>) -> Boolean) = memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        if (!call(error.ptr)) throw SoundRefused("$what ${error.value?.code}")
    }
}

private class MelodyEnd(private val onEnd: (AVAudioPlayer) -> Unit) : NSObject(), AVAudioPlayerDelegateProtocol {
    override fun audioPlayerDidFinishPlaying(player: AVAudioPlayer, successfully: Boolean) = onEnd(player)
}
