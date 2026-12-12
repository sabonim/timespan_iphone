package com.sabonim.timespan.core.ui.components

import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test

/** Ярлык (шильдик капсом) или фраза (обычным шрифтом) — по длине текста на любом письме. */
class IsSentenceTest {

    @Test
    fun `short labels are plates - longer than three words are phrases`() {
        assertFalse(isSentence("Per active day"))
        assertTrue(isSentence("Slept well (7h or more) — 12 nights of 14"))
    }

    @Test
    fun `vietnamese counts syllables - a word is usually two of them`() {
        // Во вьетнамском пробел — между слогами: «Mỗi ngày có làm» — короткая подпись, как «PER ACTIVE DAY»
        assertFalse(isSentence("Mỗi ngày có làm"))
        assertFalse(isSentence("từ 25 tháng 10"))
        assertTrue(isSentence("Bạn đã ngủ đủ giấc 12 đêm trên 14"))
        // Итог под картой года — фраза, как английское «204 days · total 185h 16m»
        assertTrue(isSentence("204 ngày · tổng 185h 16p"))
        // Без вьетнамских букв — прежний счёт слов: «Café com leite e pão» — фраза
        assertTrue(isSentence("Café com leite e pão"))
    }
}
