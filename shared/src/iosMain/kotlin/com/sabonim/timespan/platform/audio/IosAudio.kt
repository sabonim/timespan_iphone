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
import platform.AVFAudio.AVAudioSessionInterruptionReasonKey
import platform.AVFAudio.AVAudioSessionInterruptionReasonRouteDisconnected
import platform.AVFAudio.AVAudioSessionInterruptionTypeBegan
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.AVAudioSessionInterruptionWasSuspendedKey
import platform.AVFAudio.AVAudioSessionRouteChangeNotification
import platform.AVFAudio.AVAudioSessionRouteChangeReasonKey
import platform.AVFAudio.AVAudioSessionRouteChangeReasonOldDeviceUnavailable
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.secondaryAudioShouldBeSilencedHint
import platform.AVFAudio.setActive
import platform.AudioToolbox.AudioServicesPlaySystemSound
import platform.AudioToolbox.kSystemSoundID_Vibrate
import platform.Foundation.NSBundle
import platform.Foundation.NSError
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.darwin.NSObject

/**
 * Звук iPhone — AVFAudio (developer.apple.com/documentation/avfaudio, прочитано 22.12.2026):
 * - шум: категория playback — «играет при беззвучном режиме и погашенном экране» (в фоне — UIBackgroundModes: audio
 *   в project.yml), AVAudioPlayer.numberOfLoops < 0 — по кругу без конца;
 * - мелодия: ambient — «молчит в беззвучном режиме, не прерывает чужой звук». Категория у приложения одна, а под
 *   playback мелодия звучала бы и в беззвучном режиме, поэтому шум на время мелодии встаёт на паузу ([held]) и
 *   потом продолжается с того же места: pause «оставляет звук готовым продолжить» (…/avaudioplayer/pause(),
 *   прочитано 24.12.2026). Ушли с экрана посреди мелодии — шум возвращается сразу, иначе iPhone усыпил бы приложение;
 * - отключились наушники — «приложению следует остановить звук» (…/responding-to-audio-route-changes, прочитано
 *   24.12.2026); само это делает только AVPlayer, а не AVAudioPlayer;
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

    /** Шум на паузе, пока играет мелодия. */
    private var held = false
    private var listener: AudioInterruptions? = null

    /** Делегата проигрыватель держит слабо — держим сами. */
    private val melodyEnd = MelodyEnd { ended -> if (melody === ended) endMelody() }

    /** Мелодии больше нет: вернуть шум, если он её ждал. */
    private fun endMelody() {
        melody?.stop()
        melody = null
        val waiting = loop.takeIf { held }
        held = false
        if (waiting == null) return release()
        try {
            startLoop(waiting)
        } catch (_: SoundRefused) {
            // Не дали продолжить — попробует и, если надо, скажет NoiseController
            listener?.wokenUp()
        }
    }

    private fun startLoop(player: AVAudioPlayer) {
        check("playback category") { session.setCategory(AVAudioSessionCategoryPlayback, error = it) }
        check("session activation") { session.setActive(true, error = it) }
        if (!player.play()) throw SoundRefused("play")
    }

    override suspend fun playMelody(melody: PomodoroMelody) = withContext(Dispatchers.Main) {
        val url = checkNotNull(NSBundle.mainBundle.URLForResource(melody.key, withExtension = "caf")) { "melody file missing" }
        val player = player(url)
        player.delegate = melodyEnd
        this@IosAudio.melody?.stop()
        this@IosAudio.melody = player
        if (loop?.playing == true) {
            loop?.pause()
            held = true
        }
        try {
            check("ambient category") { session.setCategory(AVAudioSessionCategoryAmbient, error = it) }
            if (!player.play()) throw SoundRefused("melody")
        } catch (e: SoundRefused) {
            endMelody()
            throw e
        }
    }

    /** kSystemSoundID_Vibrate: «на некоторых устройствах вибрирует, на остальных ничего не делает». */
    override suspend fun vibrate() = AudioServicesPlaySystemSound(kSystemSoundID_Vibrate)

    override suspend fun loop(path: Path, volume: Float) = withContext(Dispatchers.Main) {
        loop?.stop()
        loop = null
        val player = player(NSURL.fileURLWithPath(path.toString()))
        player.numberOfLoops = -1
        player.volume = volume
        // Мелодия ещё играет — включит [endMelody]
        if (!held) startLoop(player)
        loop = player
    }

    override suspend fun resumeLoop(volume: Float): Boolean = withContext(Dispatchers.Main) {
        val player = loop ?: return@withContext false
        player.volume = volume
        if (!held) startLoop(player)
        true
    }

    override suspend fun setLoopVolume(volume: Float) = withContext(Dispatchers.Main) {
        loop?.volume = volume
        Unit
    }

    /** «Другое приложение с несмешиваемой сессией играет» (…/avaudiosession/secondaryaudioshouldbesilencedhint, прочитано 24.12.2026). */
    override suspend fun othersPlaying(): Boolean = withContext(Dispatchers.Main) { session.secondaryAudioShouldBeSilencedHint }

    override suspend fun isLooping(): Boolean = withContext(Dispatchers.Main) { loop?.playing == true || (held && loop != null) }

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
        this.listener = listener
        NSNotificationCenter.defaultCenter.addObserverForName(UIApplicationDidEnterBackgroundNotification, `object` = null, queue = null) { _ ->
            if (held) endMelody()
        }
        // «Приходит на второстепенном потоке» (…/avaudiosession/routechangenotification, прочитано 24.12.2026) — просим главный
        NSNotificationCenter.defaultCenter.addObserverForName(AVAudioSessionRouteChangeNotification, `object` = null, queue = NSOperationQueue.mainQueue) { notification ->
            val reason = (notification?.userInfo?.get(AVAudioSessionRouteChangeReasonKey) as? NSNumber)?.unsignedLongValue
            if (reason == AVAudioSessionRouteChangeReasonOldDeviceUnavailable && loop != null) {
                held = false
                loop?.pause()
                listener.unplugged()
            }
        }
        NSNotificationCenter.defaultCenter.addObserverForName(AVAudioSessionInterruptionNotification, `object` = null, queue = null) { notification ->
            val info = notification?.userInfo ?: return@addObserverForName
            fun number(key: String?) = (info[key] as? NSNumber)?.unsignedLongValue
            if (number(AVAudioSessionInterruptionTypeKey) == AVAudioSessionInterruptionTypeBegan) {
                // Мелодию помеха оборвала: шум её больше не ждёт
                melody?.stop()
                melody = null
                held = false
                // Приложение усыпили, и сессия погасла вместе с ним — это не чужой звук. Приходит с опозданием,
                // когда приложение проснулось (interruptionNotification, прочитано 24.12.2026)
                val slept = (info[AVAudioSessionInterruptionWasSuspendedKey] as? NSNumber)?.boolValue == true
                // Наушники отключились — с iOS 17 бывает и помехой (…/interruptionreason/routedisconnected, прочитано 24.12.2026)
                val unplugged = number(AVAudioSessionInterruptionReasonKey) == AVAudioSessionInterruptionReasonRouteDisconnected
                when {
                    slept -> listener.wokenUp()
                    unplugged -> listener.unplugged()
                    else -> listener.interrupted()
                }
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

    override fun audioPlayerDecodeErrorDidOccur(player: AVAudioPlayer, error: NSError?) = onEnd(player)
}
