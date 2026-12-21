package com.sabonim.timespan.core.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Иконка дела с клавиатуры: эмодзи — да, буквы и цифры — нет (клавиатура может открыться буквенной). */
class PickedEmojiTest {

    @Test
    fun `emoji of every kind becomes the icon`() {
        listOf("😀", "❤️", "☕", "⭐", "👍🏽", "👩‍💻", "🇷🇺", "1️⃣", "#️⃣", "✈️", "\u2139\uFE0F", "\u2139").forEach {
            assertEquals(it, pickedEmoji(it), it)
        }
    }

    @Test
    fun `spaces around the emoji are dropped`() {
        assertEquals("🍅", pickedEmoji(" 🍅 "))
    }

    @Test
    fun `letters digits and signs are not an icon`() {
        listOf("", " ", "a", "П", "あ", "한", "ع", "7", "#", ".", "-", "a😀", "😀 😀").forEach {
            assertNull(pickedEmoji(it), it)
        }
    }
}
