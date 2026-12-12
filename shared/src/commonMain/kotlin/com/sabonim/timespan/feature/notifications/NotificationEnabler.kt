package com.sabonim.timespan.feature.notifications

import androidx.compose.runtime.Composable

/**
 * Кнопка «Включить уведомления» (онбординг, плашка на главном). Уведомления на iPhone — блок 5
 * (PLAN.md); до него плашки и шага нет (NotificationAccess считает их включёнными), нажимать нечего.
 */
@Composable
fun rememberNotificationEnabler(): () -> Unit = {}
