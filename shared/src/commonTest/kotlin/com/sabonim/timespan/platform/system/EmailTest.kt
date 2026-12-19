package com.sabonim.timespan.platform.system

import kotlin.test.Test
import kotlin.test.assertEquals

class EmailTest {

    @Test
    fun `mailto carries address and encoded subject and body`() {
        val email = FeedbackEmail("a@b.c", "Timespan 1.0 — отзыв", "\n\n—\niPhone\niOS 18.2", "https://example.org")
        assertEquals(
            "mailto:a@b.c?subject=Timespan%201.0%20%E2%80%94%20%D0%BE%D1%82%D0%B7%D1%8B%D0%B2" +
                "&body=%0A%0A%E2%80%94%0AiPhone%0AiOS%2018.2",
            mailtoUrl(email),
        )
    }

    @Test
    fun `reserved characters are encoded`() {
        assertEquals("a%26b%3Dc%3F%23%25%2B-._~", percentEncode("a&b=c?#%+-._~"))
    }
}
