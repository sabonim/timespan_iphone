package com.sabonim.timespan

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/** Точка входа для Swift — по github.com/Kotlin/KMP-App-Template (прочитан 12.12.2026). Части приложения — из [startApp]. */
fun MainViewController(): UIViewController = ComposeUIViewController { App(container) }
