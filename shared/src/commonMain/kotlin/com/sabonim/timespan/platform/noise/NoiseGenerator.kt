package com.sabonim.timespan.platform.noise

import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.time.*
import com.sabonim.timespan.data.settings.PomodoroNoise
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Шум считается на лету — без файлов (решение пользователя: шумы генерирует
 * приложение). Значения в [-1, 1]; громкость видов выровнена на слух.
 * - белый — равномерный случайный сигнал;
 * - розовый — белый через фильтр Пола Келлета (мягче);
 * - коричневый — накопленный белый с утечкой (глухой гул);
 * - голубой — разность соседних розовых (ярче белого), фиолетовый — разность белых (почти свист);
 * - серый — смесь низов и верхов, на слух ровнее белого;
 * - зелёный — средние частоты (полосовой фильтр около 500 Гц);
 * - дождь — тихий розовый фон и редкие затухающие «капли»;
 * - ветер — коричневый шум, у которого медленно «гуляют» тембр и сила.
 */
class NoiseGenerator(
    private val noise: PomodoroNoise,
    private val sampleRate: Int = DEFAULT_SAMPLE_RATE,
    private val random: Random = Random.Default,
) {
    private var b0 = 0f
    private var b1 = 0f
    private var b2 = 0f
    private var lastPink = 0f
    private var lastWhite = 0f
    private var brown = 0f

    // Полосовой фильтр (biquad) для зелёного
    private val band = Biquad.bandPass(GREEN_HZ, GREEN_Q, sampleRate)

    // Капли дождя: огибающая и её затухание за отсчёт
    private var drop = 0f
    private val dropDecay = exp(-1f / (DROP_DECAY_S * sampleRate))
    private val dropChance = DROPS_PER_S / sampleRate

    // Ветер: медленные порывы — случайное блуждание силы и тембра
    private var gust = 0.5f
    private var gustTarget = 0.5f
    private var windLow = 0f

    fun next(): Float {
        val white = random.nextFloat() * 2 - 1
        val pink = pink(white)
        val value = when (noise) {
            PomodoroNoise.OFF -> 0f
            PomodoroNoise.WHITE -> white * WHITE_GAIN
            PomodoroNoise.PINK -> pink * PINK_GAIN
            PomodoroNoise.BROWN -> brown(white) * BROWN_GAIN
            PomodoroNoise.BLUE -> (pink - lastPink) * BLUE_GAIN
            PomodoroNoise.VIOLET -> (white - lastWhite) * VIOLET_GAIN
            PomodoroNoise.GREY -> brown(white) * GREY_LOW + (white - lastWhite) * GREY_HIGH + pink * GREY_MID
            PomodoroNoise.GREEN -> band.process(white) * GREEN_GAIN
            PomodoroNoise.RAIN -> rain(white, pink)
            PomodoroNoise.WIND -> wind(white)
            // Свой файл играет MediaPlayer (NoisePlayer), генератор его не рисует
            PomodoroNoise.FILE -> 0f
        }
        lastPink = pink
        lastWhite = white
        return value.coerceIn(-1f, 1f)
    }

    /** Заполнить [buffer] 16-битными отсчётами. */
    fun fill(buffer: ShortArray, volume: Float) {
        for (i in buffer.indices) buffer[i] = (next() * volume * Short.MAX_VALUE).toInt().toShort()
    }

    private fun pink(white: Float): Float {
        b0 = 0.99765f * b0 + white * 0.0990460f
        b1 = 0.96300f * b1 + white * 0.2965164f
        b2 = 0.57000f * b2 + white * 1.0526913f
        return b0 + b1 + b2 + white * 0.1848f
    }

    private fun brown(white: Float): Float {
        brown = (brown + BROWN_STEP * white) / BROWN_LEAK
        return brown
    }

    private fun rain(white: Float, pink: Float): Float {
        if (random.nextFloat() < dropChance) drop = DROP_PEAK * (0.4f + random.nextFloat() * 0.6f)
        drop *= dropDecay
        // Капля — короткий всплеск яркого шума; фон — тихий розовый
        return pink * RAIN_BED + (white - lastWhite) * drop
    }

    private fun wind(white: Float): Float {
        // Новая цель порыва раз в несколько секунд, сила плавно тянется к ней
        if (random.nextFloat() < GUST_CHANCE_PER_S / sampleRate) gustTarget = 0.2f + random.nextFloat() * 0.8f
        gust += (gustTarget - gust) * GUST_FOLLOW / sampleRate
        // Чем сильнее порыв, тем выше тембр: однополюсный фильтр с подвижным срезом
        val cutoff = WIND_LOW_HZ + gust * WIND_SPAN_HZ
        val alpha = (2 * PI.toFloat() * cutoff / sampleRate).coerceAtMost(1f)
        windLow += alpha * (white - windLow)
        return (windLow * WIND_GAIN + brown(white) * WIND_BED) * gust
    }

    /** Полосовой фильтр второго порядка (RBJ cookbook). */
    private class Biquad(
        private val b0: Float,
        private val b2: Float,
        private val a1: Float,
        private val a2: Float,
    ) {
        private var x1 = 0f
        private var x2 = 0f
        private var y1 = 0f
        private var y2 = 0f

        fun process(x: Float): Float {
            val y = b0 * x + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            return y
        }

        companion object {
            fun bandPass(hz: Float, q: Float, sampleRate: Int): Biquad {
                val w = 2 * PI.toFloat() * hz / sampleRate
                val alpha = sin(w) / (2 * q)
                val a0 = 1 + alpha
                return Biquad(b0 = alpha / a0, b2 = -alpha / a0, a1 = -2 * cos(w) / a0, a2 = (1 - alpha) / a0)
            }
        }
    }

    private companion object {
        const val DEFAULT_SAMPLE_RATE = 44_100
        const val WHITE_GAIN = 0.35f
        const val PINK_GAIN = 0.11f
        const val BROWN_STEP = 0.02f
        const val BROWN_LEAK = 1.02f
        const val BROWN_GAIN = 3.5f
        const val BLUE_GAIN = 0.35f
        const val VIOLET_GAIN = 0.2f
        const val GREY_LOW = 2.2f
        const val GREY_MID = 0.04f
        const val GREY_HIGH = 0.06f
        const val GREEN_HZ = 500f
        const val GREEN_Q = 0.7f
        const val GREEN_GAIN = 0.9f
        const val RAIN_BED = 0.05f
        const val DROPS_PER_S = 9f
        const val DROP_DECAY_S = 0.025f
        const val DROP_PEAK = 0.5f
        const val GUST_CHANCE_PER_S = 0.3f
        const val GUST_FOLLOW = 0.6f
        const val WIND_LOW_HZ = 150f
        const val WIND_SPAN_HZ = 900f
        const val WIND_GAIN = 0.5f
        const val WIND_BED = 1.5f
    }
}
