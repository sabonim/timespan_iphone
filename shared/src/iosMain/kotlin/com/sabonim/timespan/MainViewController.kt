package com.sabonim.timespan

import androidx.compose.ui.window.ComposeUIViewController
import com.sabonim.timespan.data.createAppContainer
import platform.UIKit.UIViewController

/** Части приложения — одни на весь процесс (экран Compose может создаваться заново). */
private val container: AppContainer by lazy { createAppContainer() }

/**
 * Точка входа для Swift — по github.com/Kotlin/KMP-App-Template (прочитан 12.12.2026).
 * [probes] — пробы блока 0 на Swift: экран проб убран в блоке 2, сами пробы пригодятся в блоках 5–6.
 */
@Suppress("UNUSED_PARAMETER")
fun MainViewController(probes: ProbeActions): UIViewController =
    ComposeUIViewController { App(container) }
