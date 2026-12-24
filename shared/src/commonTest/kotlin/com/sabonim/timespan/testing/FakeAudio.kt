package com.sabonim.timespan.testing

import com.sabonim.timespan.platform.audio.AudioInterruptions
import com.sabonim.timespan.platform.audio.PhoneAudio
import com.sabonim.timespan.platform.audio.PomodoroMelody
import com.sabonim.timespan.platform.audio.SoundRefused
import okio.Path

/** Звук телефона для тестов: помнит, что просили сыграть. */
class FakeAudio : PhoneAudio {
    val melodies = mutableListOf<PomodoroMelody>()
    var vibrations = 0
    val loops = mutableListOf<Path>()
    var volume = -1f
    private var looping = false

    /** Сколько раз прерванный шум продолжили с того же места. */
    var resumes = 0
    private var loaded = false
    private var others = false

    /** Сколько ближайших запусков система не даст. */
    var refusals = 0
    private var listener: AudioInterruptions? = null

    override suspend fun playMelody(melody: PomodoroMelody) {
        melodies += melody
    }

    override suspend fun vibrate() {
        vibrations++
    }

    override suspend fun loop(path: Path, volume: Float) {
        if (refusals > 0) {
            refusals--
            throw SoundRefused("test")
        }
        loops += path
        this.volume = volume
        looping = true
        loaded = true
    }

    override suspend fun resumeLoop(volume: Float): Boolean {
        if (!loaded) return false
        if (refusals > 0) {
            refusals--
            throw SoundRefused("test")
        }
        resumes++
        this.volume = volume
        looping = true
        return true
    }

    override suspend fun setLoopVolume(volume: Float) {
        this.volume = volume
    }

    override suspend fun isLooping() = looping

    override suspend fun stopLoop() {
        looping = false
        loaded = false
    }

    override suspend fun othersPlaying() = others

    override fun listen(listener: AudioInterruptions) {
        this.listener = listener
    }

    /** Звонок или музыка другого приложения. */
    fun takenAway() {
        looping = false
        others = true
        listener?.interrupted()
    }

    /** Наушники отключились. */
    fun unplug() {
        looping = false
        listener?.unplugged()
    }

    /** Помеха кончилась, система советует продолжить. */
    fun giveBack() {
        others = false
        listener?.mayResume()
    }

    /** Чужой звук кончился, а система об этом не сказала. */
    fun othersStopped() {
        others = false
    }
}
