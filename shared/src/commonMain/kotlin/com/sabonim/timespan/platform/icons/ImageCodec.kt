package com.sabonim.timespan.platform.icons

/** Фото в JPEG и его размер в точках (уже стоит прямо). */
class DecodedPhoto(val jpeg: ByteArray, val width: Int, val height: Int)

/**
 * Чтение и запись картинок — средствами телефона (на Android это делали BitmapFactory и
 * Bitmap.compress). На iPhone — UIKit, на компьютере для тестов — javax.imageio.
 * Ошибка (не картинка, не записалось) — исключение.
 */
expect object ImageCodec {
    /**
     * Фото из галереи: повёрнуто как снято, длинная сторона не больше [maxSide], в JPEG.
     * Так дальше работают уже с небольшой картинкой, стоящей прямо.
     */
    fun upright(data: ByteArray, maxSide: Int): DecodedPhoto

    /** Квадрат [left], [top], [side] (в точках [data]) — в JPEG стороной не больше [outSide]. */
    fun cropSquare(data: ByteArray, left: Int, top: Int, side: Int, outSide: Int): ByteArray
}
