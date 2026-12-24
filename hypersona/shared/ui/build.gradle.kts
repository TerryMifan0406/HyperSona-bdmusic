@file:OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    android {
        namespace = "com.musicfusion.ui"
        compileSdk {
            version = release(libs.versions.androidCompileSdk.get().toInt()) {
                minorApiLevel = libs.versions.androidCompileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.androidMinSdk.get().toInt()
    }
    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":shared:playback:api"))
            api(project(":shared:playback:core"))
            api(project(":shared:sync"))
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.animation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(libs.miuix.icons)
            implementation(libs.lucide.icons)
            implementation(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        getByName("androidMain").dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.miuix.blur)
            implementation(libs.miuix.glass)
            implementation(project(":third_party:lyrickt"))
        }
        getByName("desktopTest").dependencies {
            implementation(kotlin("test-junit"))
            implementation(compose.uiTest)
            implementation(compose.desktop.currentOs)
        }
    }
}

// Compose Multiplatform currently wires the generated desktop Test task to
// classes/java/desktopTest only. Kotlin test classes are emitted to the KMP
// desktop/test directory, so keep that output on both discovery and runtime
// classpaths or every test fails with ClassNotFoundException.
tasks.named<org.gradle.api.tasks.testing.Test>("desktopTest") {
    val kotlinTestClasses = layout.buildDirectory.dir("classes/kotlin/desktop/test")
    testClassesDirs = files(kotlinTestClasses)
    classpath = files(kotlinTestClasses, classpath)
}

