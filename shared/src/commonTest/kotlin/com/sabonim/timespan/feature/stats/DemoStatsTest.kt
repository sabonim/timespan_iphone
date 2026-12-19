package com.sabonim.timespan.feature.stats

import com.sabonim.timespan.AppContainer
import com.sabonim.timespan.testing.TestEnvironment
import com.sabonim.timespan.testing.awaitReal
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Выдуманная история для снимка статистики: две недели подряд, без дыр, и только в пустом приложении. */
class DemoStatsTest {
    private val env = TestEnvironment()
    private val container = AppContainer(env.db, env.dataStore, env.dir, env.clock)

    @AfterTest
    fun tearDown() = env.close()

    @Test
    fun `an empty app gets two weeks of history without gaps - one session still running`() = runTest {
        awaitReal { DemoStats.seed(container) }
        val rows = awaitReal { env.sessions() }.sortedBy { it.startMs }
        assertTrue(rows.size > 100)
        assertEquals(1, rows.count { it.endMs == null })
        rows.zipWithNext().forEach { (a, b) -> assertEquals(a.endMs, b.startMs) }
        assertTrue(rows.last().startMs <= env.clock.millis())
    }

    @Test
    fun `an app with its own history is left alone`() = runTest {
        val (work) = awaitReal { env.activities.createAll(listOf(env.draft("💼"))) }
        awaitReal { env.tracking.switchTo(work) }
        awaitReal { DemoStats.seed(container) }
        assertEquals(1, awaitReal { env.sessions() }.size)
    }
}
