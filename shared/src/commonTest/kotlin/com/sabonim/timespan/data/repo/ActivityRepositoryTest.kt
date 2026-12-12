package com.sabonim.timespan.data.repo

import androidx.sqlite.SQLiteException
import com.sabonim.timespan.testing.TestEnvironment
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ActivityRepositoryTest {

    private lateinit var env: TestEnvironment
    private val repo get() = env.activities

    @BeforeTest
    fun setUp() {
        env = TestEnvironment()
    }

    @AfterTest
    fun tearDown() = env.close()

    @Test
    fun `production factory installs freedom activity and onboarding is not done`() = runTest {
        assertTrue(repo.freedom().isFreedom)
        assertFalse(repo.observeHasAny().first())
    }

    @Test
    fun `creating activities completes onboarding`() = runTest {
        repo.createAll(listOf(env.draft("💼")))
        assertTrue(repo.observeHasAny().first())
    }

    @Test
    fun `the streak switch is saved - kept by other edits and turned off by its own`() = runTest {
        val id = repo.create(env.draft("🏃").copy(tracksStreak = true))
        assertFalse(repo.get(repo.create(env.draft("💼")))!!.tracksStreak)
        // Переименование и галочка из «Моих активностей» серию не выключают
        repo.edit(id, { it.copy(name = "Бег") })
        env.tracking.setFlags(id, needsSupport = true)
        val saved = repo.get(id)!!
        assertEquals("Бег", saved.name)
        assertTrue(saved.needsSupport)
        assertTrue(saved.tracksStreak)
        repo.edit(id, { it.copy(tracksStreak = false) })
        assertFalse(repo.get(id)!!.tracksStreak)
        repo.edit(id, { it.copy(tracksStreak = true) })
        assertTrue(repo.get(id)!!.tracksStreak)
        // Галочка «Серия» в «Моих активностях» меняет только серию
        env.tracking.setFlags(id, tracksStreak = false)
        val unticked = repo.get(id)!!
        assertFalse(unticked.tracksStreak)
        assertTrue(unticked.needsSupport)
    }

    @Test
    fun `delete refuses an activity with history and keeps its sessions`() = runTest {
        val id = repo.create(env.draft("💼"))
        env.tracking.switchTo(id)

        assertFailsWith<IllegalStateException> { repo.delete(id) }
        assertNotNull(repo.get(id))
        assertEquals(1, env.sessions().size)
    }

    @Test
    fun `foreign key blocks raw delete of an activity with history`() = runTest {
        val id = repo.create(env.draft("💼"))
        env.tracking.switchTo(id)
        // На Android — SQLiteConstraintException; у драйвера androidx.sqlite — SQLiteException с текстом SQLite
        val e = assertFailsWith<SQLiteException> { env.execSql("DELETE FROM activities WHERE id = $id") }
        assertTrue(e.message.orEmpty().contains("FOREIGN KEY constraint failed"), "expected a foreign key refusal, got $e")
    }

    @Test
    fun `delete removes an activity without history`() = runTest {
        val id = repo.create(env.draft("💼"))
        repo.delete(id)
        assertNull(repo.get(id))
    }

    @Test
    fun `freedom can be neither deleted nor archived - refused out loud`() = runTest {
        val freedom = repo.freedom()
        assertTrue(runCatching { repo.delete(freedom.id) }.exceptionOrNull() is IllegalStateException)
        assertTrue(runCatching { repo.setArchived(freedom.id, true) }.exceptionOrNull() is IllegalStateException)
        val still = repo.get(freedom.id)
        assertNotNull(still)
        assertFalse(still.isArchived)
    }

    @Test
    fun `reorder is what the main screen shows`() = runTest {
        val (a, b, c) = repo.createAll(listOf(env.draft("1"), env.draft("2"), env.draft("3")))
        repo.reorder(listOf(c, a, b))
        assertEquals(listOf(c, a, b), repo.observeVisible().first().map { it.id })
    }

    @Test
    fun `restored activity goes to the end without colliding with reordered ones`() = runTest {
        val (a, b, c) = repo.createAll(listOf(env.draft("1"), env.draft("2"), env.draft("3")))
        repo.setArchived(a, archived = true)
        repo.reorder(listOf(c, b))
        repo.setArchived(a, archived = false)
        assertEquals(listOf(c, b, a), repo.observeVisible().first().map { it.id })
    }

    @Test
    fun `new activity after reorder is appended last`() = runTest {
        val (a, b) = repo.createAll(listOf(env.draft("1"), env.draft("2")))
        repo.reorder(listOf(b, a))
        val c = repo.create(env.draft("3"))
        assertEquals(listOf(b, a, c), repo.observeVisible().first().map { it.id })
    }
}
