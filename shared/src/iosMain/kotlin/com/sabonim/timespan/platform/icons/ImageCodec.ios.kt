package com.sabonim.timespan.platform.icons

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import okio.IOException
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.create
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.posix.memcpy
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Картинки средствами UIKit. Фото ставится прямо так: UIImage знает, как снят кадр
 * (imageOrientation), и рисует его повёрнутым; нарисованное в новую картинку стоит
 * прямо. Рисует UIGraphicsImageRenderer с масштабом 1 — иначе картинка выйдет в 3 раза
 * крупнее (по умолчанию масштаб экрана): developer.apple.com/documentation/uikit/
 * uigraphicsimagerenderer и …/uigraphicsimagerendererformat/scale (прочитано 18.12.2026).
 */
@OptIn(ExperimentalForeignApi::class)
actual object ImageCodec {
    actual fun upright(data: ByteArray, maxSide: Int): DecodedPhoto {
        val image = decode(data)
        val (w, h) = image.size.useContents { width to height }
        if (w < 1.0 || h < 1.0) throw IOException("empty image")
        val k = min(1.0, maxSide / max(w, h))
        val outW = max(1, (w * k).roundToInt())
        val outH = max(1, (h * k).roundToInt())
        val drawn = render(outW, outH) { image.drawInRect(CGRectMake(0.0, 0.0, outW.toDouble(), outH.toDouble())) }
        return DecodedPhoto(jpeg(drawn), outW, outH)
    }

    actual fun cropSquare(data: ByteArray, left: Int, top: Int, side: Int, outSide: Int): ByteArray {
        val image = decode(data)
        val (w, h) = image.size.useContents { width to height }
        val out = min(side, outSide)
        val k = out.toDouble() / side
        val drawn = render(out, out) { image.drawInRect(CGRectMake(-left * k, -top * k, w * k, h * k)) }
        return jpeg(drawn)
    }

    private fun decode(data: ByteArray): UIImage = UIImage.imageWithData(data.toNSData()) ?: throw IOException("not an image")

    private fun render(width: Int, height: Int, draw: () -> Unit): UIImage {
        val format = UIGraphicsImageRendererFormat()
        format.scale = 1.0
        format.opaque = true
        val renderer = UIGraphicsImageRenderer(size = CGSizeMake(width.toDouble(), height.toDouble()), format = format)
        return renderer.imageWithActions { _ -> draw() }
    }

    private fun jpeg(image: UIImage): ByteArray =
        UIImageJPEGRepresentation(image, JPEG_QUALITY)?.toByteArray() ?: throw IOException("jpeg not written")

    private const val JPEG_QUALITY = 0.9
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun ByteArray.toNSData(): NSData {
    if (isEmpty()) return NSData()
    return usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }
}

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}
