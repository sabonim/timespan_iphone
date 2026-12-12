package com.sabonim.timespan

import androidx.compose.runtime.mutableStateOf

/**
 * Пробы блока 0. Реализация — на Swift (iosApp/App/Probes.swift).
 * Интерфейс Kotlin виден в Swift как протокол — kotlinlang.org/docs/native-objc-interop.html
 */
interface ProbeActions {
    fun scheduleNotification()
    fun startLiveActivity()
    fun scheduleAlarm()
    fun toggleNoise()
}

internal val probeStatus = mutableStateOf("Нажмите пробу")

/** Swift сообщает сюда, что произошло. Вызывать на главном потоке. */
fun reportProbe(text: String) {
    probeStatus.value = text
}
