package com.sabonim.timespan.platform.noise

import com.sabonim.timespan.core.ui.AppForeground
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.data.files.systemFileSystem
import com.sabonim.timespan.data.settings.PomodoroNoise
import com.sabonim.timespan.data.settings.PomodoroSettings
import com.sabonim.timespan.data.settings.PomodoroSwitch
import com.sabonim.timespan.domain.pomodoro.NoiseRules
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_noise_file_gone
import com.sabonim.timespan.testing.FakeAudio
import com.sabonim.timespan.testing.TestEnvironment
import com.sabonim.timespan.testing.awaitReal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** Фоновый шум: когда звучит, чем отличаются виды, что при чужом звуке, свой файл. Как NoiseTest Android-версии. */
class NoiseTest {

    private val env = TestEnvironment()
    private val audio = FakeAudio()
    private val foreground = AppForeground().apply { setVisible(true) }
    private val messages = UserMessages()
    private val files = NoiseFiles(env.dir / "noise")
    private val controller = NoiseController(audio, files, foreground, messages, env.scope)

    @AfterTest
    fun tearDown() = env.close()

    private suspend fun settings() = env.settings.current().pomodoro

    private suspend fun command() = NoiseRules.command(env.pomodoro.current(), settings())

    @Test
    fun `noise is heard only in a running focus - ticked in breaks too`() = runTest {
        env.settings.setPomodoroNoise(PomodoroNoise.BROWN)
        assertNull(command(), "idle")
        env.pomodoro.start()
        assertEquals(NoiseRules.Command(PomodoroNoise.BROWN, audible = true), command())
        assertNull(NoiseRules.command(env.pomodoro.current(), PomodoroSettings()), "noise off")
        env.pomodoro.pause()
        assertNull(command(), "paused")
        env.pomodoro.resume()

        env.clock.advance(25.minutes)
        assertNull(command(), "waiting for the break")
        env.pomodoro.start()
        assertNull(command(), "a break before a focus that waits for a tap")
        env.settings.setPomodoroSwitch(PomodoroSwitch.AUTO_START_FOCUS, true)
        assertEquals(false, command()?.audible, "a silent loop keeps the app awake till the next focus")
        env.settings.setPomodoroSwitch(PomodoroSwitch.NOISE_IN_BREAKS, true)
        assertEquals(true, command()?.audible)
    }

    @Test
    fun `the loop starts once - the same command does not restart it - the end stops it`() = runTest {
        val rain = NoiseRules.Command(PomodoroNoise.RAIN, audible = true)
        controller.apply(rain)
        controller.apply(rain)
        assertEquals(1, audio.loops.size)
        controller.apply(rain.copy(audible = false))
        assertEquals(0f, audio.volume)
        assertEquals(1, audio.loops.size)
        controller.apply(null)
        assertFalse(audio.isLooping())
    }

    @Test
    fun `another app took the sound - quiet until the person asks`() = runTest {
        val pink = NoiseRules.Command(PomodoroNoise.PINK, audible = true)
        controller.apply(pink)
        audio.takenAway()
        assertEquals(NoiseSilence.OTHER_APP, controller.yielded.value)
        // Новая фаза чужой звук не перебивает
        controller.apply(pink.copy(audible = false))
        controller.apply(pink)
        assertFalse(audio.isLooping())

        controller.resume()
        awaitReal { while (!audio.isLooping()) kotlinx.coroutines.delay(5) }
        assertNull(controller.yielded.value)
        audio.takenAway()
        controller.apply(null)
        assertNull(controller.yielded.value, "the pomodoro ended - nothing to turn back on")
    }

    @Test
    fun `a video watched in the quiet break is over - the next focus sounds by itself`() = runTest {
        val rain = NoiseRules.Command(PomodoroNoise.RAIN, audible = true)
        controller.apply(rain)
        controller.apply(rain.copy(audible = false))
        audio.takenAway()
        audio.othersStopped()
        controller.apply(rain.copy(audible = false))
        assertEquals(1, audio.loops.size, "the break is quiet anyway")
        controller.apply(rain)
        assertTrue(audio.isLooping())
        assertEquals(1f, audio.volume)
        assertNull(controller.yielded.value)
    }

    @Test
    fun `yielded - a pause does not forget it while the music plays - forgets when it is over`() = runTest {
        val rain = NoiseRules.Command(PomodoroNoise.RAIN, audible = true)
        controller.apply(rain)
        audio.takenAway()
        controller.apply(null, ongoing = true)
        controller.apply(rain)
        assertFalse(audio.isLooping(), "the music is not cut off")
        assertEquals(NoiseSilence.OTHER_APP, controller.yielded.value)

        controller.apply(null, ongoing = true)
        audio.othersStopped()
        controller.apply(rain)
        assertTrue(audio.isLooping())
    }

    @Test
    fun `headphones unplugged - quiet until asked - a new focus does not play aloud`() = runTest {
        val rain = NoiseRules.Command(PomodoroNoise.RAIN, audible = true)
        controller.apply(rain)
        audio.unplug()
        assertEquals(NoiseSilence.UNPLUGGED, controller.yielded.value)
        controller.apply(rain.copy(audible = false))
        controller.apply(rain)
        audio.giveBack()
        assertFalse(audio.isLooping())
        controller.resume()
        awaitReal { while (!audio.isLooping()) kotlinx.coroutines.delay(5) }
    }

    @Test
    fun `after a call the recording goes on from the same place`() = runTest {
        controller.apply(NoiseRules.Command(PomodoroNoise.RAIN, audible = true))
        audio.takenAway()
        audio.refusals = 1
        audio.giveBack()
        awaitReal { while (!audio.isLooping()) kotlinx.coroutines.delay(5) }
        assertEquals(1, audio.loops.size, "not from the beginning")
        assertEquals(1, audio.resumes)
    }

    @Test
    fun `many syncs in a row do not burn the attempts`() = runTest {
        audio.refusals = 2
        repeat(5) { controller.apply(NoiseRules.Command(PomodoroNoise.RAIN, audible = true)) }
        assertEquals(1, audio.refusals, "one try, the rest wait")
        awaitReal { while (!audio.isLooping()) kotlinx.coroutines.delay(5) }
        assertNull(withTimeoutOrNull(50) { messages.messages.first() })
    }

    @Test
    fun `the system refused at first - tried again without a message`() = runTest {
        audio.refusals = 2
        controller.apply(NoiseRules.Command(PomodoroNoise.RAIN, audible = true))
        assertFalse(audio.isLooping())
        awaitReal { while (!audio.isLooping()) kotlinx.coroutines.delay(5) }
        assertNull(withTimeoutOrNull(50) { messages.messages.first() })
    }

    @Test
    fun `another own file is chosen - the deleted old one is not reported`() = runTest {
        val old = NoiseRules.Command(PomodoroNoise.FILE, audible = true, file = "own-old.mp3")
        foreground.setVisible(false)
        controller.apply(old)
        foreground.setVisible(true)
        val picked = env.dir / "sea.mp3"
        systemFileSystem.write(picked) { writeUtf8("sound") }
        val name = files.keep(picked)
        controller.chosen(PomodoroNoise.FILE, name)
        controller.apply(old.copy(file = name))
        assertTrue(audio.isLooping())
        assertNull(withTimeoutOrNull(50) { messages.messages.first() })
    }

    @Test
    fun `a failure in the background is silent and retried on screen - then said once`() = runTest {
        val own = NoiseRules.Command(PomodoroNoise.FILE, audible = true, file = "own-gone.mp3")
        foreground.setVisible(false)
        controller.apply(own)
        assertNull(withTimeoutOrNull(50) { messages.messages.first() })
        foreground.setVisible(true)
        controller.apply(own)
        assertEquals(Res.string.error_noise_file_gone, awaitReal { messages.messages.first() }.text)
        controller.apply(own)
        assertNull(withTimeoutOrNull(50) { messages.messages.first() }, "not on every sync")
    }

    @Test
    fun `the new noise failed - the old one does not play on by itself`() = runTest {
        controller.apply(NoiseRules.Command(PomodoroNoise.RAIN, audible = true))
        assertTrue(audio.isLooping())
        controller.apply(NoiseRules.Command(PomodoroNoise.FILE, audible = true, file = "own-gone.mp3"))
        assertFalse(audio.isLooping())
    }

    @Test
    fun `own file is copied - swept only when nobody uses it`() = runTest {
        val picked = env.dir / "sea.mp3"
        systemFileSystem.write(picked) { writeUtf8("sound") }
        val name = files.keep(picked)
        assertTrue(name.endsWith(".mp3"))
        env.settings.setPomodoroNoise(PomodoroNoise.FILE)
        assertEquals(PomodoroNoise.OFF, settings().noise, "own file without a file - quiet")
        assertNull(env.settings.setNoiseFile(name, "sea.mp3"))
        env.pomodoro.start()
        assertEquals(NoiseRules.Command(PomodoroNoise.FILE, audible = true, file = name), command())

        files.sweep(name)
        assertNotNull(files.path(PomodoroNoise.FILE, name))
        files.sweep(null)
        assertNull(files.path(PomodoroNoise.FILE, name))
    }

    // ── Генератор: «цвет» по связи соседних отсчётов, а не по громкости ──

    private class Stats(val rms: Double, val lag1: Double, val clipped: Double)

    private fun stats(noise: PomodoroNoise): Stats {
        val generator = NoiseGenerator(noise, random = Random(7))
        val x = DoubleArray(SAMPLES) { generator.next().toDouble() }
        val mean = x.average()
        var variance = 0.0
        var cov = 0.0
        for (i in x.indices) {
            variance += (x[i] - mean) * (x[i] - mean)
            if (i > 0) cov += (x[i] - mean) * (x[i - 1] - mean)
        }
        return Stats(sqrt(x.sumOf { it * it } / SAMPLES), cov / variance, x.count { abs(it) >= 1.0 } / SAMPLES.toDouble())
    }

    @Test
    fun `white - pink and brown differ in colour and match in loudness`() {
        val white = stats(PomodoroNoise.WHITE)
        val pink = stats(PomodoroNoise.PINK)
        val brown = stats(PomodoroNoise.BROWN)
        assertTrue(abs(white.lag1) < 0.05, "white is uncorrelated: ${white.lag1}")
        assertTrue(pink.lag1 in 0.6..0.95, "pink is softer: ${pink.lag1}")
        assertTrue(brown.lag1 > 0.95, "brown is smoothest: ${brown.lag1}")
        val levels = listOf(white.rms, pink.rms, brown.rms)
        assertTrue(levels.max() / levels.min() < 1.5, "levels $levels")
        assertTrue(stats(PomodoroNoise.BLUE).lag1 < -0.05)
        assertTrue(stats(PomodoroNoise.VIOLET).lag1 < -0.3)
    }

    @Test
    fun `every noise sounds and does not clip - the loop has no click at the seam`() {
        PomodoroNoise.entries.filter { it != PomodoroNoise.OFF && it != PomodoroNoise.FILE }.forEach { noise ->
            val s = stats(noise)
            assertTrue(s.rms > 0.01, "$noise is audible: ${s.rms}")
            assertTrue(s.clipped < 0.001, "$noise clips: ${s.clipped}")
        }
        // Коричневый — самый плавный: щелчок на стыке был бы скачком больше любого обычного
        val loop = NoiseLoop.samples(PomodoroNoise.BROWN, Random(3), NoiseLoop.SAMPLE_RATE * 4)
        val steps = (1 until loop.size).maxOf { abs(loop[it] - loop[it - 1]) }
        assertTrue(abs(loop.first() - loop.last()) <= steps, "seam ${abs(loop.first() - loop.last())} of $steps")
    }

    @Test
    fun `the loop is a proper wav file`() {
        val wav = NoiseLoop.wav(shortArrayOf(1, -2))
        assertEquals("RIFF", wav.decodeToString(0, 4))
        assertEquals("WAVEfmt ", wav.decodeToString(8, 16))
        assertEquals(48, wav.size)
        assertEquals(40, wav[4].toInt(), "size after the first 8 bytes")
        assertEquals(4, wav[40].toInt(), "bytes of samples")
        assertEquals(listOf<Byte>(1, 0, -2, -1), wav.drop(44))
    }

    private companion object {
        const val SAMPLES = 200_000
    }
}
