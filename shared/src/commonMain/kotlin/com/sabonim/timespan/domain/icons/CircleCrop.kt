package com.sabonim.timespan.domain.icons

import kotlin.math.max
import kotlin.math.min

/** Квадрат в пикселях картинки: что попало в круг. */
data class CropSquare(val left: Float, val top: Float, val side: Float)

/**
 * Обрезка фото в круг (SPEC.md, «Иконки активностей»): фото лежит в квадратном окне,
 * в окно вписан круг. При [zoom] = 1 фото заполняет окно короткой стороной; сдвиг
 * [offsetX]/[offsetY] — смещение центра фото от центра окна в пикселях окна.
 * Чистые расчёты: экран и сохранение считают одинаково.
 */
object CircleCrop {

    const val MAX_ZOOM = 5f

    /** Во сколько раз фото крупнее своих пикселей на экране. */
    fun scale(imageWidth: Int, imageHeight: Int, window: Float, zoom: Float): Float =
        window / min(imageWidth, imageHeight) * zoom.coerceIn(1f, MAX_ZOOM)

    /** Сдвиг, при котором край фото не заходит внутрь окна: в круге — только фото. */
    fun clampOffset(imageWidth: Int, imageHeight: Int, window: Float, zoom: Float, offsetX: Float, offsetY: Float): Pair<Float, Float> {
        val s = scale(imageWidth, imageHeight, window, zoom)
        val maxX = max(0f, (imageWidth * s - window) / 2)
        val maxY = max(0f, (imageHeight * s - window) / 2)
        return offsetX.coerceIn(-maxX, maxX) to offsetY.coerceIn(-maxY, maxY)
    }

    /** Что видно в окне — в пикселях фото. */
    fun square(imageWidth: Int, imageHeight: Int, window: Float, zoom: Float, offsetX: Float, offsetY: Float): CropSquare {
        val s = scale(imageWidth, imageHeight, window, zoom)
        val (dx, dy) = clampOffset(imageWidth, imageHeight, window, zoom, offsetX, offsetY)
        val side = window / s
        // Фото сдвинуто вправо — в окне его левая часть: центр окна левее центра фото
        val centerX = imageWidth / 2f - dx / s
        val centerY = imageHeight / 2f - dy / s
        return CropSquare(centerX - side / 2, centerY - side / 2, side)
    }
}
