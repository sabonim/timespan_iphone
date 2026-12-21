package com.sabonim.timespan

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/**
 * Точка входа для Swift — по github.com/Kotlin/KMP-App-Template (прочитан 12.12.2026).
 * [probes] — пробы блока 0 на Swift (будильник и шум): пригодятся в блоке 6. Части приложения — из [startApp].
 */
@Suppress("UNUSED_PARAMETER")
fun MainViewController(probes: ProbeActions): UIViewController =
    ComposeUIViewController { App(container) }
