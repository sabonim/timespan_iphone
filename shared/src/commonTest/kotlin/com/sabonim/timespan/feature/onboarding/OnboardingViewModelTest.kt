package com.sabonim.timespan.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import com.sabonim.timespan.core.ui.UserMessages
import com.sabonim.timespan.domain.model.ActivityIcon
import com.sabonim.timespan.platform.notifications.NotificationAccess
import com.sabonim.timespan.testing.MainDispatcher
import com.sabonim.timespan.testing.TestEnvironment
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {

    private val main = MainDispatcher()

    private lateinit var env: TestEnvironment
    private lateinit var vm: OnboardingViewModel

    // В Android-версии — части TestEnvironment (там они завязаны на уведомления); здесь у них нет зависимостей
    private val messages = UserMessages()

    private fun vm(saved: SavedStateHandle) = main.keep(OnboardingViewModel(
        savedState = saved,
        activities = env.activities,
        settings = env.settings,
        messages = messages,
        access = NotificationAccess(com.sabonim.timespan.platform.notifications.NoNotifications, com.sabonim.timespan.core.ui.AppForeground()),
    ))

    @BeforeTest
    fun setUp() {
        main.start()
        env = main.closing(TestEnvironment())
        vm = vm(SavedStateHandle())
    }

    @AfterTest
    fun tearDown() = main.finish()

    @Test
    fun `double tap on the last button creates activities once`() = runTest {
        val expected = vm.state.value.choices.selected.size
        listOfNotNull(vm.finish(), vm.finish()).joinAll()

        val created = env.activities.recentFirst(100).size
        assertEquals(expected, created)
    }

    @Test
    fun `presets are created with their own pack icons`() = runTest {
        vm.finish()?.join()
        val icons = env.activities.recentFirst(100).map { it.icon }.toSet()
        assertEquals(PRESETS.filter { it.suggested }.map { ActivityIcon.Pack(it.packKey) }.toSet(), icons)
    }

    @Test
    fun `sleep comes ticked by itself - the onboarding table has no sleep column to fix it`() = runTest {
        vm.finish()?.join()
        val sleeping = env.activities.recentFirst(100).filter { it.isSleep }.map { it.icon }
        assertEquals(listOf(ActivityIcon.Pack("moon")), sleeping)
    }

    @Test
    fun `custom activities with a pack or emoji icon survive recreation and are created with them`() = runTest {
        val saved = SavedStateHandle()
        val first = vm(saved)
        first.addCustom(ActivityIcon.Pack("swim"), " Плавание ")
        first.addCustom(ActivityIcon.Emoji("🏊"), "Бассейн")

        // Пересоздание (поворот, выгрузка процесса) — выбор из черновика, а не заново
        val second = vm(saved)
        val restored = second.state.value.choices.candidates.filter { it.customName != null }
        assertEquals(
            listOf("Плавание" to ActivityIcon.Pack("swim"), "Бассейн" to ActivityIcon.Emoji("🏊")),
            restored.map { it.customName to it.icon },
        )
        second.finish()?.join()
        val created = env.activities.recentFirst(100).associate { it.name to it.icon }
        assertEquals(ActivityIcon.Pack("swim"), created["Плавание"])
        assertEquals(ActivityIcon.Emoji("🏊"), created["Бассейн"])
    }

    @Test
    fun `the streak tick survives recreation and the activity is created with it`() = runTest {
        val saved = SavedStateHandle()
        val first = vm(saved)
        val chosen = first.state.value.choices.selected.first()
        first.toggleStreak(chosen.key)

        val second = vm(saved)
        second.finish()?.join()
        val created = env.activities.recentFirst(100)
        assertEquals(listOf(chosen.icon), created.filter { it.tracksStreak }.map { it.icon })
    }
}
