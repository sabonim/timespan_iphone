import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest

// Цели и фреймворк — по github.com/Kotlin/KMP-App-Template (прочитан 12.12.2026).
// jvm() нужен только для тестов расчётов на Windows.
// Room в KMP: KSP на каждую цель, свой драйвер SQLite — developer.android.com/kotlin/multiplatform/room
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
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

    compilerOptions {
        // expect/actual-классы (конструктор БД Room) — kotlinlang.org/docs/multiplatform/multiplatform-expect-actual.html
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
            implementation(libs.compose.components.resources)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.room.runtime)
            implementation(libs.sqlite.bundled)
            implementation(libs.datastore.preferences.core)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.navigation.compose)
            implementation(libs.compose.ui.backhandler)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        jvmMain.dependencies {
            implementation(libs.icu4j)
        }
    }
}

dependencies {
    add("kspJvm", libs.room.compiler)
    add("kspIosArm64", libs.room.compiler)
    add("kspIosSimulatorArm64", libs.room.compiler)
}

room {
    schemaDirectory("$projectDir/schemas")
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

// Упавший тест — с ожидаемым и полученным значением прямо в логе сборки
// (docs.gradle.org/current/dsl/org.gradle.api.tasks.testing.logging.TestLoggingContainer.html)
tasks.withType<AbstractTestTask>().configureEach {
    testLogging {
        events("failed")
        exceptionFormat = TestExceptionFormat.FULL
    }
}
