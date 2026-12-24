import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinJvm)
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

dependencies {
    api(project(":shared:playback:api"))
    implementation(project(":shared:playback:core"))
    implementation(libs.vlcj)
    testImplementation(libs.junit)
}

tasks.withType<Test>().configureEach {
    val vlcDir = System.getenv("M09_VLC_DIR")
        ?: (project.findProperty("m09.vlcDir") as String?)
        ?: "C:\\Users\\w\\mf-g6\\vlc-3.0.24"
    systemProperty("jna.library.path", vlcDir)
    systemProperty("m09.audioDir", layout.projectDirectory.dir("src/test/resources/audio").asFile.absolutePath)
    environment("VLC_PLUGIN_PATH", "$vlcDir\\plugins")
    environment("PATH", "$vlcDir;${System.getenv("PATH")}")
}
