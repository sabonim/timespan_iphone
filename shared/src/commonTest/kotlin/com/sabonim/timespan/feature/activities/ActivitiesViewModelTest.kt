package com.sabonim.timespan.feature.activities

import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.domain.model.ActivityDraft
import com.sabonim.timespan.testing.MainDispatcher
import com.sabonim.timespan.testing.TestEnvironment
import com.sabonim.timespan.testing.awaitReal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** «Мои активности»: галочки сохраняются сразу, порядок — перетаскиванием. «Сон» — в карточке (ActivityEditViewModelTest). */
class ActivitiesViewModelTest {

    private val main = MainDispatcher()
    private lateinit var env: TestEnvironment
    private lateinit var vm: ActivitiesViewModel

    @BeforeTest
    fun setUp() {
        main.start()
        env = main.closing(TestEnvironment())
        vm = main.keep(ActivitiesViewModel(env.activities, env.tracking, UserMessages()))
    }

    @AfterTest
    fun tearDown() = main.finish()

    @Test
    fun `support ticked - saved at once and nothing else changes`() = runTest {
        val (reading) = awaitReal { env.activities.createAll(listOf(env.draft("📚"))) }
        vm.setSupport(reading, true)
        val saved = awaitReal { env.activities.observe(reading).first { it?.needsSupport == true }!! }
        assertEquals("📚", saved.name)
        assertFalse(saved.isSleep)
    }

    @Test
    fun `two boxes ticked quickly - both kept`() = runTest {
        val (reading) = awaitReal { env.activities.createAll(listOf(env.draft("📚"))) }
        // Вторая галочка — раньше, чем экран увидел первую
        vm.setSupport(reading, true)
        vm.setStreak(reading, true)
        val saved = awaitReal { env.activities.observe(reading).first { it?.tracksStreak == true && it.needsSupport }!! }
        assertTrue(saved.tracksStreak && saved.needsSupport)
    }

    @Test
    fun `freedom is listed apart - not among the activities - and its rename shows up`() = runTest {
        awaitReal { env.activities.createAll(listOf(env.draft("📚"))) }
        val freedom = awaitReal { env.activities.freedom() }
        val state = awaitReal { vm.state.first { !it.loading } }
        assertEquals(freedom.id, state.freedom?.id)
        assertFalse(state.active.any { it.isFreedom })

        awaitReal { env.tracking.updateActivity(freedom.id, ActivityDraft("Отдых", freedom.icon, freedom.colorKey, false, false)) }
        awaitReal { vm.state.first { it.freedom?.name == "Отдых" } }
    }

    @Test
    fun `dropped in a new place - order saved and a stale order is not written`() = runTest {
        val ids = awaitReal { env.activities.createAll(listOf(env.draft("1"), env.draft("2"), env.draft("3"))) }
        awaitReal { vm.state.first { it.active.size == 3 } }
        vm.reorder(listOf(ids[2], ids[0], ids[1]))
        awaitReal { vm.state.first { s -> s.active.map { it.id } == listOf(ids[2], ids[0], ids[1]) } }

        // Пока тащили, добавилось дело — порядок без него не пишем
        awaitReal { env.activities.create(env.draft("4")) }
        awaitReal { vm.state.first { it.active.size == 4 } }
        // Дождаться самого действия и читать порядок из БД, а не с экрана: пауза не ловила запоздавшую запись
        awaitReal { vm.reorder(listOf(ids[0], ids[1], ids[2])).join() }
        val saved = awaitReal { env.activities.observeVisible().first() }.filter { !it.isFreedom }.map { it.id }
        assertEquals(listOf(ids[2], ids[0], ids[1]), saved.take(3))
    }

    @Test
    fun `archived activity moves to the archive list`() = runTest {
        val (reading) = awaitReal { env.activities.createAll(listOf(env.draft("📚"))) }
        awaitReal { env.activities.setArchived(reading, true) }
        val state = awaitReal { vm.state.first { it.archived.isNotEmpty() } }
        assertEquals(listOf(reading), state.archived.map { it.id })
        assertFalse(state.active.any { it.id == reading })
    }
}
