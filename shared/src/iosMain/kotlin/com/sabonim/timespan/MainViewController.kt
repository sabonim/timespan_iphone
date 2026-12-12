package com.sabonim.timespan

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

// Точка входа для Swift — по github.com/Kotlin/KMP-App-Template (прочитан 12.12.2026)
fun MainViewController(probes: ProbeActions): UIViewController =
    ComposeUIViewController { App(probes) }
