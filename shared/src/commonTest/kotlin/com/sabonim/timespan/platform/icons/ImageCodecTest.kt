package com.sabonim.timespan.platform.icons

import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

/** Картинки средствами телефона (на iPhone — UIKit, на компьютере — javax.imageio): размеры и отказ. */
class ImageCodecTest {

    private val png = Base64.decode(PHOTO_PNG)

    @Test
    fun `small photo keeps its size and a big one is shrunk by the long side`() {
        val same = ImageCodec.upright(png, 2048)
        assertEquals(300 to 200, same.width to same.height)
        val small = ImageCodec.upright(png, 150)
        assertEquals(150 to 100, small.width to small.height)
        // Получился настоящий JPEG — его можно прочитать снова
        val again = ImageCodec.upright(small.jpeg, 2048)
        assertEquals(150 to 100, again.width to again.height)
    }

    @Test
    fun `crop gives a square no bigger than asked`() {
        val square = ImageCodec.upright(ImageCodec.cropSquare(png, 50, 0, 200, 64), 2048)
        assertEquals(64 to 64, square.width to square.height)
        val whole = ImageCodec.upright(ImageCodec.cropSquare(png, 0, 0, 200, 512), 2048)
        assertEquals(200 to 200, whole.width to whole.height)
    }

    @Test
    fun `not a picture is refused`() {
        assertFails { ImageCodec.upright(byteArrayOf(1, 2, 3), 2048) }
    }

    private companion object {
        /** PNG 300×200 одного цвета (тот же, что в ActivityEditViewModelTest). */
        const val PHOTO_PNG =
            "iVBORw0KGgoAAAANSUhEUgAAASwAAADICAIAAADdvUsCAAABsUlEQVR42u3TQQ0AAAjEsPOEJ9QiChk8aFIFS5bqAQ5FAjAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQTKgCmBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAgmVAFMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBBMCJgQTAiaEnxZPmur70o88kAAAAABJRU5ErkJggg=="
    }
}
