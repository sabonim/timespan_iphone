package com.sabonim.timespan.data.files

import com.sabonim.timespan.data.db.entity.IconType
import com.sabonim.timespan.domain.model.ActivityDraft
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.testing.TestEnvironment
import com.sabonim.timespan.testing.awaitReal
import kotlinx.coroutines.test.runTest
import okio.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/** Картинка живёт, пока на неё ссылается дело; черновик — сутки (docs/code-rules.md, вопрос 3). */
class IconFilesTest {

    private lateinit var env: TestEnvironment
    private val fs get() = systemFileSystem

    @BeforeTest
    fun setUp() {
        env = TestEnvironment()
    }

    @AfterTest
    fun tearDown() = env.close()

    private suspend fun picture(): String = env.iconStore.write("png") { it.write(byteArrayOf(1, 2, 3)) }

    private fun file(name: String): Path = env.iconStore.dir / name

    private fun exists(name: String) = fs.exists(file(name))

    private fun draft(icon: ActivityIcon) = ActivityDraft("Чтение", icon, "blue", isSleep = false, needsSupport = false)

    private fun age(name: String, by: Duration) {
        check(touch(file(name), env.clock.millis() - by.inWholeMilliseconds))
    }

    @Test
    fun `picture files in use are exactly the icon types that have a file`() = runTest {
        // Новый тип иконки — не соберётся, пока его не добавят сюда (и в запрос iconFiles)
        val icons = IconType.entries.map { type ->
            type to when (type) {
                IconType.EMOJI -> ActivityIcon.Emoji("📚")
                IconType.STICKER -> ActivityIcon.Sticker("s.webp")
                IconType.PHOTO -> ActivityIcon.Photo("p.jpg")
                IconType.PACK -> ActivityIcon.Pack("run")
            }
        }
        awaitReal { env.activities.createAll(icons.map { draft(it.second) }) }
        val expected = icons.filter { it.first.hasFile }.map { it.second.fileName }.toSet()
        assertEquals(setOf("s.webp", "p.jpg"), expected)
        assertEquals(expected, awaitReal { env.db.activityDao().iconFiles() }.toSet())
    }

    @Test
    fun `written whole under a new name - nothing half-written left`() = runTest {
        val name = awaitReal { picture() }
        assertTrue(fs.read(file(name)) { readByteArray() }.contentEquals(byteArrayOf(1, 2, 3)))
        assertEquals(listOf(name), fs.list(env.iconStore.dir).map { it.name })
    }

    @Test
    fun `new picture replaces the old - the old file goes`() = runTest {
        awaitReal {
            val old = picture()
            val id = env.activities.create(draft(ActivityIcon.Photo(old)))
            val new = picture()
            env.tracking.updateActivity(id, draft(ActivityIcon.Sticker(new)))
            assertFalse(exists(old))
            assertTrue(exists(new))
            // Та же картинка — файл остаётся
            env.tracking.updateActivity(id, draft(ActivityIcon.Sticker(new)).copy(name = "Книги"))
            assertTrue(exists(new))
        }
    }

    @Test
    fun `file shared by two activities stays while one still uses it`() = runTest {
        awaitReal {
            val shared = picture()
            val first = env.activities.create(draft(ActivityIcon.Photo(shared)))
            env.activities.create(draft(ActivityIcon.Photo(shared)))
            env.tracking.updateActivity(first, draft(ActivityIcon.Emoji("📚")))
            assertTrue(exists(shared))
        }
    }

    @Test
    fun `deleted activity takes its picture - archived keeps it`() = runTest {
        awaitReal {
            val gone = picture()
            env.activities.delete(env.activities.create(draft(ActivityIcon.Photo(gone))))
            assertFalse(exists(gone))

            val kept = picture()
            env.activities.setArchived(env.activities.create(draft(ActivityIcon.Photo(kept))), true)
            assertTrue(exists(kept))
        }
    }

    @Test
    fun `sweep - fresh draft stays - old orphan goes - used stays however old`() = runTest {
        awaitReal {
            val draft = picture().also { age(it, 23.hours) }
            val orphan = picture().also { age(it, 25.hours) }
            val used = picture().also { age(it, 400.days) }
            env.activities.create(draft(ActivityIcon.Sticker(used)))
            env.iconUsage.sweep()
            assertTrue(exists(draft))
            assertFalse(exists(orphan))
            assertTrue(exists(used))
        }
    }
}
