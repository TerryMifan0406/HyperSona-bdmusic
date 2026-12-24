plugins {
    alias(libs.plugins.androidLibrary)
}

android {
    namespace = "com.musicfusion.playback.android"
    compileSdk {
        version = release(libs.versions.androidCompileSdk.get().toInt()) {
            minorApiLevel = libs.versions.androidCompileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        minSdk = libs.versions.androidMinSdk.get().toInt()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":shared:playback:api"))
    implementation(project(":shared:playback:core"))
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.common)
    testImplementation(libs.junit)
}
