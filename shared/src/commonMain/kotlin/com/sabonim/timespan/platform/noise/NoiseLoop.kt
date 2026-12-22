package com.sabonim.timespan.platform.noise

import com.sabonim.timespan.data.settings.PomodoroNoise
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Кусок шума, который играется по кругу без щелчка на стыке. На Android отсчёты считались на ходу; на
 * iPhone это пришлось бы делать на звуковом потоке, где Kotlin нельзя (сборка мусора оборвала бы звук),
 * поэтому шум считается заранее. Стык: конец куска плавно переходит в его же начало.
 */
object NoiseLoop {
    const val SAMPLE_RATE = 44_100
    private const val SECONDS = 45
    private const val FADE_SAMPLES = SAMPLE_RATE

    /** Дать фильтрам генератора установиться. */
    private const val WARM_UP = SAMPLE_RATE / 2

    fun samples(noise: PomodoroNoise, random: Random = Random.Default, length: Int = SECONDS * SAMPLE_RATE): ShortArray {
        val generator = NoiseGenerator(noise, SAMPLE_RATE, random)
        repeat(WARM_UP) { generator.next() }
        val fade = minOf(FADE_SAMPLES, length / 2)
        val head = FloatArray(fade) { generator.next() }
        val out = ShortArray(length)
        for (i in fade until length) out[i] = pcm(generator.next())
        // Продолжение конца затихает, начало нарастает; сумма мощностей постоянна — громкость не проседает
        for (i in 0 until fade) {
            val angle = (PI / 2 * i / fade).toFloat()
            out[i] = pcm(generator.next() * cos(angle) + head[i] * sin(angle))
        }
        return out
    }

    /** То же — файлом wav: заголовок RIFF и 16-битные отсчёты, один канал. */
    fun wav(noise: PomodoroNoise): ByteArray = wav(samples(noise))

    fun wav(samples: ShortArray): ByteArray {
        val data = samples.size * 2
        val out = ByteArray(HEADER + data)
        var at = 0
        fun text(s: String) = s.forEach { out[at++] = it.code.toByte() }
        fun number(value: Int, bytes: Int) = repeat(bytes) { out[at++] = (value shr (8 * it)).toByte() }
        text("RIFF"); number(HEADER - 8 + data, 4); text("WAVE")
        text("fmt "); number(16, 4); number(1, 2); number(1, 2)
        number(SAMPLE_RATE, 4); number(SAMPLE_RATE * 2, 4); number(2, 2); number(16, 2)
        text("data"); number(data, 4)
        for (s in samples) {
            out[at++] = s.toInt().toByte()
            out[at++] = (s.toInt() shr 8).toByte()
        }
        return out
    }

    private fun pcm(value: Float): Short = (value.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()

    private const val HEADER = 44
}
