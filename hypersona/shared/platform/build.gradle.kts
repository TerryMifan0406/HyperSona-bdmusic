import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
}

kotlin {
    android {
        namespace = "com.musicfusion.platform"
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
            api(project(":shared:network"))
            api(project(":shared:auth"))
            api(project(":shared:core:model"))
            api(project(":shared:core:security"))
            api(project(":shared:core:logging"))
            api(project(":shared:playback:api"))
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.core)
        }
        getByName("desktopTest").dependencies {
            implementation(kotlin("test-junit"))
            // Live QR probe only (env-gated); never part of the shipped app.
            implementation("com.google.zxing:core:3.5.3")
        }
    }
}

tasks.named<org.gradle.api.tasks.testing.Test>("desktopTest") {
    testClassesDirs = files(
        layout.buildDirectory.dir("classes/kotlin/desktop/test"),
        layout.buildDirectory.dir("classes/java/desktop/test"),
    )
}
