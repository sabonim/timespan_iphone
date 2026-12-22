package com.sabonim.timespan.feature.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sabonim.timespan.feature.activities.ActivitiesRoute
import com.sabonim.timespan.feature.activities.ActivityEditRoute
import com.sabonim.timespan.feature.activities.ActivityEditViewModel
import com.sabonim.timespan.feature.onboarding.OnboardingRoute
import com.sabonim.timespan.core.ui.LocalAppContainer
import com.sabonim.timespan.feature.pomodoro.PomodoroRoute
import com.sabonim.timespan.feature.pomodoro.PomodoroSettingsRoute
import com.sabonim.timespan.feature.settings.SettingsRoute
import com.sabonim.timespan.feature.stats.DemoStats
import com.sabonim.timespan.feature.stats.StatsRoute
import com.sabonim.timespan.feature.tracker.TrackerRoute
import com.sabonim.timespan.platform.system.demoScreen
import kotlinx.serialization.Serializable

/**
 * Адреса экранов. Аргументы — только простые значения, данные экран берёт из БД.
 * Переходы — Navigation Compose для iOS, жест «назад» от края экрана включён сам
 * (kotlinlang.org/docs/multiplatform/compose-navigation.html, прочитано 12.12.2026).
 */
object Destinations {
    @Serializable data object Onboarding

    @Serializable data object Tracker

    @Serializable data object Settings

    @Serializable data object Activities

    @Serializable data object Stats

    @Serializable data object Pomodoro

    @Serializable data object PomodoroSettings

    /**
     * [activityId] = [NEW] — новая активность. Имя поля — ключ, под которым карточка
     * читает аргумент (ActivityEditViewModel.ARG_ID).
     */
    @Serializable data class ActivityEdit(val activityId: Long) {
        companion object {
            const val NEW = ActivityEditViewModel.NEW
        }
    }
}

/** Переходы между экранами. */
@Composable
fun TimespanNavHost(onboardingDone: Boolean) {
    val nav = rememberNavController()
    // Снимки экранов в симуляторе на GitHub открывают нужный экран сразу (demoScreen)
    val demo = remember { demoScreen() }
    val start: Any = remember {
        when (demo) {
            "settings" -> Destinations.Settings
            "activities" -> Destinations.Activities
            "stats" -> Destinations.Stats
            "pomodoro" -> Destinations.Pomodoro
            "pomodoro-settings" -> Destinations.PomodoroSettings
            else -> if (onboardingDone) Destinations.Tracker else Destinations.Onboarding
        }
    }
    // Статистике на снимке нужна история — выдуманная, и только если своей нет (DemoStats)
    val container = LocalAppContainer.current
    if (demo == "stats") LaunchedEffect(Unit) {
        DemoStats.seed(container.activities, container.stats, container.db.sessionDao(), container.tracking, container.clock)
    }
    NavHost(
        navController = nav,
        startDestination = start,
    ) {
        composable<Destinations.Onboarding> {
            OnboardingRoute(
                onFinished = {
                    nav.navigate(Destinations.Tracker) {
                        popUpTo(Destinations.Onboarding) { inclusive = true }
                    }
                },
            )
        }
        composable<Destinations.Tracker> {
            TrackerRoute(
                onOpenSettings = { nav.navigate(Destinations.Settings) },
                onOpenStats = { nav.navigate(Destinations.Stats) },
                onOpenPomodoro = { nav.navigate(Destinations.Pomodoro) },
                onEditActivity = { nav.navigate(Destinations.ActivityEdit(it)) },
            )
        }
        composable<Destinations.Settings> {
            SettingsRoute(
                onBack = { nav.popBackStack() },
                onOpenActivities = { nav.navigate(Destinations.Activities) },
                onOpenPomodoro = { nav.navigate(Destinations.PomodoroSettings) },
            )
        }
        composable<Destinations.Activities> {
            ActivitiesRoute(
                onBack = { nav.popBackStack() },
                onEdit = { nav.navigate(Destinations.ActivityEdit(it)) },
                onCreate = { nav.navigate(Destinations.ActivityEdit(Destinations.ActivityEdit.NEW)) },
            )
        }
        composable<Destinations.Stats> {
            StatsRoute(onBack = { nav.popBackStack() })
        }
        composable<Destinations.Pomodoro> {
            PomodoroRoute(onBack = { nav.popBackStack() }, onOpenSettings = { nav.navigate(Destinations.PomodoroSettings) })
        }
        composable<Destinations.PomodoroSettings> {
            PomodoroSettingsRoute(onBack = { nav.popBackStack() })
        }
        composable<Destinations.ActivityEdit> {
            ActivityEditRoute(onDone = { nav.popBackStack() })
        }
    }
}
