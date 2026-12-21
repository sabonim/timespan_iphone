package com.sabonim.timespan.feature.activities

import androidx.lifecycle.SavedStateHandle
import com.sabonim.timespan.core.time.toEpochDay
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.core.ui.saveDraft
import com.sabonim.timespan.data.files.systemFileSystem
import com.sabonim.timespan.domain.icons.CropSquare
import com.sabonim.timespan.domain.model.ActivityDraft
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.platform.icons.IconImages
import com.sabonim.timespan.platform.icons.PickedPhoto
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.error_photo_unreadable
import com.sabonim.timespan.resources.freedom
import com.sabonim.timespan.testing.MainDispatcher
import com.sabonim.timespan.testing.TestEnvironment
import com.sabonim.timespan.testing.awaitReal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import okio.IOException
import org.jetbrains.compose.resources.getString
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Карточка дела: обрезка фото, пропавший черновик, «Сон», «Свобода». Как в Android-версии, без стикера. */
class ActivityEditViewModelTest {

    private val main = MainDispatcher()
    private lateinit var env: TestEnvironment
    private val messages = UserMessages()

    @BeforeTest
    fun setUp() {
        main.start()
        env = main.closing(TestEnvironment())
    }

    @AfterTest
    fun tearDown() = main.finish()

    private fun vm(saved: SavedStateHandle) =
        main.keep(ActivityEditViewModel(saved, env.activities, messages, IconImages(env.iconStore), env.iconStore, env.tracking))

    private fun route(id: Long) = SavedStateHandle(mapOf(ActivityEditViewModel.ARG_ID to id))

    private fun draft(icon: ActivityIcon = ActivityIcon.Emoji("📚")) = ActivityDraft("Чтение", icon, "blue", isSleep = false, needsSupport = false)

    /** Фото 300×200 из «галереи». */
    private fun photo(): PickedPhoto = PickedPhoto { Base64.decode(PHOTO_PNG) }

    @Test
    fun `photo that cannot be read is reported - the window does not hang`() = runTest {
        val vm = vm(route(ActivityEditViewModel.NEW))
        vm.pickPhoto(PickedPhoto { throw IOException("gallery failed") })
        assertEquals(Res.string.error_photo_unreadable, awaitReal { messages.messages.first() }.text)
        awaitReal { while (vm.state.value.photo != null) delay(20) }
        assertNull(vm.state.value.photo)
    }

    @Test
    fun `photo - crop and the square goes into the draft as a picture file`() = runTest {
        val vm = vm(route(ActivityEditViewModel.NEW))
        vm.pickPhoto(photo())
        // Первая картинка в симуляторе на GitHub загружает UIKit — дольше обычных 5 секунд
        val opened = withContext(Dispatchers.Default) { withTimeout(30_000) { vm.state.first { it.photo?.photo != null } } }
        assertEquals(300, opened.photo!!.photo!!.width)
        assertEquals(200, opened.photo.photo.height)
        assertFalse(vm.state.value.canSave) // пока окно обрезки открыто, сохранить нельзя — выбор потерялся бы
        vm.confirmPhoto(CropSquare(50f, 0f, 200f))
        val state = withContext(Dispatchers.Default) { withTimeout(30_000) { vm.state.first { it.photo == null && !it.iconBusy } } }
        val icon = state.draft.icon as ActivityIcon.Photo
        assertTrue(systemFileSystem.exists(env.iconStore.dir / icon.fileName))
    }

    @Test
    fun `cancel while the photo is still read - the crop window does not come back`() = runTest {
        val vm = vm(route(ActivityEditViewModel.NEW))
        val gallery = CompletableDeferred<ByteArray>()
        val readStopped = CompletableDeferred<Unit>()
        vm.pickPhoto(
            PickedPhoto {
                try {
                    gallery.await()
                } catch (e: CancellationException) {
                    readStopped.complete(Unit)
                    throw e
                }
            },
        )
        vm.cancelPhoto()
        gallery.complete(Base64.decode(PHOTO_PNG))
        // Чтение действительно остановлено, а не просто ещё не успело: паузой этого не проверить
        awaitReal { readStopped.await() }
        assertNull(vm.state.value.photo)
    }

    @Test
    fun `not a picture - the crop window closes`() = runTest {
        val vm = vm(route(ActivityEditViewModel.NEW))
        vm.pickPhoto(PickedPhoto { byteArrayOf(1, 2, 3) })
        awaitReal { while (vm.state.value.photo != null) delay(20) }
        assertTrue(vm.state.value.draft.icon !is ActivityIcon.Photo)
    }

    @Test
    fun `restored draft lost its picture - the old icon and no broken save`() = runTest {
        val id = awaitReal { env.activities.create(draft()) }
        val saved = route(id).apply { saveDraft("activity_draft", draft(ActivityIcon.Photo("gone.jpg")).copy(name = "Книги")) }
        val vm = vm(saved)
        val state = awaitReal { vm.state.first { !it.loading } }
        assertEquals(ActivityIcon.Emoji("📚"), state.draft.icon)
        assertEquals("Книги", state.draft.name) // остальное набранное не пропало
    }

    @Test
    fun `sleep ticked in the card - the night now ends the day and days are recounted`() = runTest {
        // «Сон» ставят только в карточке: столбца в «Моих активностях» и онбординге нет
        val nap = awaitReal { env.activities.create(draft().copy(name = "Дрёма")) }
        val work = awaitReal { env.activities.create(draft().copy(name = "Работа")) }
        // 23:00–01:30 «дремал» (ещё не сон), потом работа
        awaitReal {
            env.clock.set(env.at("2026-11-09T23:00"))
            env.tracking.switchTo(nap)
            env.clock.set(env.at("2026-11-10T01:30"))
            env.tracking.switchTo(work)
        }
        val yesterday = LocalDate.parse("2026-11-09").toEpochDay()
        // Не сон — до 04:00 работа относится к вчерашнему дню
        assertEquals(yesterday, awaitReal { env.sessions() }.last().logicalDay)

        val vm = vm(route(nap))
        awaitReal { vm.state.first { !it.loading } }
        vm.edit { it.copy(isSleep = true) }
        vm.save()
        val day = awaitReal {
            while (env.sessions().last().logicalDay == yesterday) delay(20)
            env.sessions().last().logicalDay
        }
        assertEquals(LocalDate.parse("2026-11-10").toEpochDay(), day, "woke up from the night sleep - a new day")
    }

    @Test
    fun `an activity with a streak opens with the switch on - a rename keeps it - the switch alone can be saved`() = runTest {
        val id = awaitReal { env.activities.create(draft().copy(tracksStreak = true)) }
        val vm = vm(route(id))
        val state = awaitReal { vm.state.first { !it.loading } }
        assertTrue(state.draft.tracksStreak)
        assertFalse(state.isDirty, "nothing changed yet")
        vm.edit { it.copy(name = "Книги") }
        vm.save()
        assertTrue(awaitReal { env.activities.observe(id).first { it?.name == "Книги" } }!!.tracksStreak)

        val again = vm(route(id))
        awaitReal { again.state.first { !it.loading } }
        again.edit { it.copy(tracksStreak = false) }
        assertTrue(again.state.value.canSave)
        again.save()
        awaitReal { env.activities.observe(id).first { it?.tracksStreak == false } }
    }

    @Test
    fun `freedom - icon and color change - the untouched name stays translatable - flags never change`() = runTest {
        val freedom = awaitReal { env.activities.freedom() }
        val vm = vm(route(freedom.id))
        val state = awaitReal { vm.state.first { !it.loading } }
        assertTrue(state.isFreedom)
        assertEquals(getString(Res.string.freedom), state.draft.name, "the field shows the name seen everywhere")

        // Только иконка и цвет — название остаётся пустым (переводится при смене языка);
        // галочки, даже если бы пришли, не сохраняются
        vm.edit { it.copy(icon = ActivityIcon.Emoji("🌿"), colorKey = "green", isSleep = true, needsSupport = true, tracksStreak = true) }
        vm.save()
        val saved = awaitReal { env.activities.observe(freedom.id).first { it?.icon == ActivityIcon.Emoji("🌿") } }!!
        assertEquals("", saved.name)
        assertEquals("green", saved.colorKey)
        assertFalse(saved.isSleep || saved.needsSupport || saved.tracksStreak)

        val again = vm(route(freedom.id))
        awaitReal { again.state.first { !it.loading } }
        again.edit { it.copy(name = "Отдых") }
        again.save()
        assertEquals("Отдых", awaitReal { env.activities.observe(freedom.id).first { it?.name == "Отдых" } }!!.name)
    }

    @Test
    fun `archive and back - the card closes and the flag is saved`() = runTest {
        val id = awaitReal { env.activities.create(draft()) }
        val vm = vm(route(id))
        awaitReal { vm.state.first { !it.loading } }
        vm.setArchived(true)
        awaitReal { vm.events.first() }
        assertTrue(awaitReal { env.activities.observe(id).first { it?.isArchived == true } }!!.isArchived)
    }

    @Test
    fun `repository refuses a picture that is not there`() = runTest {
        val failed = awaitReal { runCatching { env.activities.create(draft(ActivityIcon.Photo("gone.jpg"))) } }
        assertTrue(failed.exceptionOrNull() is IOException)
    }

    private companion object {
        /** PNG 300×200 одного цвета. */
        const val PHOTO_PNG =
            "iVBORw0KGgoAAAANSUhEUgAAASwAAADICAIAAADdvUsCAAABsUlEQVR42u3TQQ0AAAjEsPOEJ9QiChk8aFIFS5bqAQ5FAjAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQMCGYEDAhmBAwIZgQTKgCmBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAiYEEwImBBMCJgQTAgmVAFMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBEwIJgRMCCYETAgmBBMCJgQTAiaEnxZPmur70o88kAAAAABJRU5ErkJggg=="
    }
}
