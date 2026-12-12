import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest

// Цели и фреймворк — по github.com/Kotlin/KMP-App-Template (прочитан 12.12.2026).
// jvm() нужен только для тестов расчётов на Windows.
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    jvm()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
            implementation(libs.compose.components.resources)
            implementation(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

// Ресурсы: kotlinlang.org/docs/multiplatform/compose-multiplatform-resources-usage.html
compose.resources {
    packageOfResClass = "com.sabonim.timespan.resources"
}

// Тесты на симуляторе: явное имя устройства (есть на образе macos-26 —
// github.com/actions/runner-images, macos-26-arm64-Readme.md)
tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    device.set("iPhone 17")
}
