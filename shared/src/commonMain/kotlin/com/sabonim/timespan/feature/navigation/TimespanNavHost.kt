package com.sabonim.timespan.feature.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sabonim.timespan.feature.onboarding.OnboardingRoute
import com.sabonim.timespan.feature.tracker.TrackerRoute
import kotlinx.serialization.Serializable

/**
 * Адреса экранов. Аргументы — только простые значения, данные экран берёт из БД.
 * Переходы — Navigation Compose для iOS, жест «назад» от края экрана включён сам
 * (kotlinlang.org/docs/multiplatform/compose-navigation.html, прочитано 12.12.2026).
 */
object Destinations {
    @Serializable data object Onboarding

    @Serializable data object Tracker
}

/**
 * Блок 2: онбординг и главный экран. Настройки, статистика, помодоро и карточка дела
 * переносятся в блоках 3, 4 и 6 — до тех пор их клавиши на главном экране ничего не открывают.
 */
@Composable
fun TimespanNavHost(onboardingDone: Boolean) {
    val nav = rememberNavController()
    NavHost(
        navController = nav,
        startDestination = if (onboardingDone) Destinations.Tracker else Destinations.Onboarding,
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
                onOpenSettings = {},
                onOpenStats = {},
                onOpenPomodoro = {},
                onEditActivity = {},
            )
        }
    }
}
