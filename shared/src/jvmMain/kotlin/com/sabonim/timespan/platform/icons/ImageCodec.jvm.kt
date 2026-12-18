package com.sabonim.timespan.platform.icons

import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.roundToInt

/** На компьютере — только для тестов: javax.imageio, без поворота по EXIF. */
actual object ImageCodec {
    actual fun upright(data: ByteArray, maxSide: Int): DecodedPhoto {
        val image = read(data)
        val k = minOf(1f, maxSide.toFloat() / max(image.width, image.height))
        val w = max(1, (image.width * k).roundToInt())
        val h = max(1, (image.height * k).roundToInt())
        return DecodedPhoto(jpeg(scaled(image, 0, 0, image.width, image.height, w, h)), w, h)
    }

    actual fun cropSquare(data: ByteArray, left: Int, top: Int, side: Int, outSide: Int): ByteArray {
        val image = read(data)
        val out = minOf(side, outSide)
        return jpeg(scaled(image, left, top, side, side, out, out))
    }

    private fun read(data: ByteArray): BufferedImage =
        ImageIO.read(ByteArrayInputStream(data)) ?: throw IOException("not an image")

    private fun scaled(image: BufferedImage, x: Int, y: Int, w: Int, h: Int, outW: Int, outH: Int): BufferedImage {
        val out = BufferedImage(outW, outH, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.drawImage(image, 0, 0, outW, outH, x, y, x + w, y + h, null)
        g.dispose()
        return out
    }

    private fun jpeg(image: BufferedImage): ByteArray {
        val bytes = ByteArrayOutputStream()
        if (!ImageIO.write(image, "jpg", bytes)) throw IOException("jpeg not written")
        return bytes.toByteArray()
    }
}
