package com.sabonim.timespan.domain.icons

import kotlin.test.Test
import kotlin.test.assertEquals

class CircleCropTest {

    @Test
    fun `without zoom and shift - the middle square of a landscape photo`() {
        assertEquals(CropSquare(500f, 0f, 2000f), CircleCrop.square(3000, 2000, 400f, 1f, 0f, 0f))
    }

    @Test
    fun `photo moved right shows its left part`() {
        // Масштаб 0,2 при окне 400: сдвиг фото на 100 точек экрана — 500 пикселей фото
        assertEquals(CropSquare(0f, 0f, 2000f), CircleCrop.square(3000, 2000, 400f, 1f, 100f, 0f))
    }

    @Test
    fun `zoom two times - half the side around the shifted center`() {
        // Масштаб 0,4; сдвиг вверх на 80 точек — центр окна ниже центра фото на 200 пикселей
        assertEquals(CropSquare(1000f, 700f, 1000f), CircleCrop.square(3000, 2000, 400f, 2f, 0f, -80f))
    }

    @Test
    fun `shift stops at the edge - no empty corners in the circle`() {
        assertEquals(CropSquare(0f, 0f, 2000f), CircleCrop.square(3000, 2000, 400f, 1f, 900f, 300f))
        assertEquals(100f to 0f, CircleCrop.clampOffset(3000, 2000, 400f, 1f, 900f, 300f))
    }

    @Test
    fun `zoom is limited`() {
        assertEquals(CircleCrop.square(1000, 1000, 400f, CircleCrop.MAX_ZOOM, 0f, 0f), CircleCrop.square(1000, 1000, 400f, 50f, 0f, 0f))
        assertEquals(CropSquare(0f, 0f, 1000f), CircleCrop.square(1000, 1000, 400f, 0.2f, 0f, 0f))
    }
}
