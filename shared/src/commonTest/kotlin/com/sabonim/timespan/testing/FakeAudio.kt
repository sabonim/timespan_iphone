package com.sabonim.timespan.testing

import com.sabonim.timespan.platform.audio.AudioInterruptions
import com.sabonim.timespan.platform.audio.PhoneAudio
import com.sabonim.timespan.platform.audio.PomodoroMelody
import okio.Path

/** Звук телефона для тестов: помнит, что просили сыграть. */
class FakeAudio : PhoneAudio {
    val melodies = mutableListOf<PomodoroMelody>()
    var vibrations = 0
    val loops = mutableListOf<Path>()
    var volume = -1f
    private var looping = false
    private var listener: AudioInterruptions? = null

    override suspend fun playMelody(melody: PomodoroMelody) {
        melodies += melody
    }

    override suspend fun vibrate() {
        vibrations++
    }

    override suspend fun loop(path: Path, volume: Float) {
        loops += path
        this.volume = volume
        looping = true
    }

    override suspend fun setLoopVolume(volume: Float) {
        this.volume = volume
    }

    override suspend fun isLooping() = looping

    override suspend fun stopLoop() {
        looping = false
    }

    override fun listen(listener: AudioInterruptions) {
        this.listener = listener
    }

    /** Звонок или музыка другого приложения. */
    fun takenAway() {
        looping = false
        listener?.interrupted()
    }
}
