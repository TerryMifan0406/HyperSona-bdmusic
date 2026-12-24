pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // 联盟示例按提交提供 SDK 的原始 AAR，限制此来源只解析这一项依赖。
        exclusiveContent {
            forRepository {
                ivy {
                    name = "SharedViewKit"
                    url = uri("https://gitee.com/itgsa_sharedviewkit/SharedViewDemo/raw/8a353abbd49ca922ae70253236efab81c68f1c3c/app/libs")
                    patternLayout { artifact("[artifact]-[revision].[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeModule("gsai.sdk", "sharedview-kit") }
        }
        mavenLocal()
        google()
        mavenCentral()
        maven("https://maven.aliyun.com/repository/public")
    }
}

rootProject.name = "bdFun"
val adaptiveRevision = file("gradle/adaptive-teakui/revision").readText().trim()
val adaptiveSource = file(System.getenv("ADAPTIVE_TEAKUI_SOURCE") ?: ".local/AdaptiveTeakUI-$adaptiveRevision")
check(adaptiveSource.resolve("settings.gradle.kts").isFile) {
    "Run python3 tools/setup-adaptive-teakui.py from the bdFun checkout"
}
includeBuild(adaptiveSource) { name = "adaptive-teakui" }
include(":app")
include(":core:model")
include(":TeakUI")
include(":danmaku-engine")

// 与组件库共用同一份固定且应用补丁的 Miuix 快照。
val miuixSource = file(
    System.getenv("MIUIX_SOURCE")
        ?: gradle.startParameter.projectProperties["miuixSource"]
        ?: adaptiveSource.resolve(".local/miuix-bc1024d78a154f5167efff262ae5ed66264c481e")
            .path,
)
check(miuixSource.resolve("settings.gradle.kts").isFile) {
    "Run python3 tools/setup-miuix.py before building"
}
run {
    includeBuild(miuixSource) {
        dependencySubstitution {
            listOf(
                "miuix-core" to ":miuix-core",
                "miuix-material" to ":miuix-material",
                "miuix-squircle" to ":miuix-squircle",
                "miuix-ui" to ":miuix-ui",
                "miuix-blur" to ":miuix-blur",
                "miuix-preference" to ":miuix-preference",
                "miuix-icons" to ":miuix-icons",
                "miuix-glass" to ":miuix-glass",
                "miuix-glass-icons" to ":miuix-glass-icons",
                "miuix-nav" to ":miuix-nav",
                "miuix-window" to ":miuix-window",
            ).forEach { (artifact, projectPath) ->
                substitute(module("top.yukonga.miuix.kmp:$artifact"))
                    .using(project(projectPath))
                substitute(module("top.yukonga.miuix.kmp:${artifact}-android"))
                    .using(project(projectPath))
            }
        }
    }
}

include(":core:common")

include(":core:domain")

include(":core:application")

include(":core:navigation")

include(":infra:bili")

include(":infra:storage")

include(":infra:playback")

include(":feature:home")
include(":tools:kotlin-audit")

include(":feature:video")

// Compile HyperSona's shared account/platform/playback implementation from its
// Kotlin sources. The Android app consumes these projects directly, not the
// previously bundled hypersona-* AAR snapshots.
val hyperSonaSource = System.getenv("HYPERSONA_SOURCE")?.let { file(it) }
    ?: listOf(file("hypersona"), file("../../../../m1.3"))
        .firstOrNull { it.resolve("settings.gradle.kts").isFile }
    ?: file("../../../../m1.3")
check(hyperSonaSource.resolve("settings.gradle.kts").isFile) {
    "HyperSona source checkout not found: ${hyperSonaSource.absolutePath}"
}
listOf(
    ":shared" to "shared",
    ":shared:core" to "shared/core",
    ":shared:playback" to "shared/playback",
    ":shared:core:model" to "shared/core/model",
    ":shared:core:security" to "shared/core/security",
    ":shared:core:logging" to "shared/core/logging",
    ":shared:auth" to "shared/auth",
    ":shared:network" to "shared/network",
    ":shared:platform" to "shared/platform",
    ":shared:sync" to "shared/sync",
    ":shared:ui" to "shared/ui",
    ":shared:playback:api" to "shared/playback/api",
    ":shared:playback:core" to "shared/playback/core",
    ":shared:playback:android" to "shared/playback/android",
).forEach { (path, relativePath) ->
    include(path)
    project(path).projectDir = hyperSonaSource.resolve(relativePath)
}
include(":third_party:lyrickt")
project(":third_party").projectDir = hyperSonaSource.resolve("third_party")
project(":third_party:lyrickt").projectDir = hyperSonaSource.resolve("third_party/lyrickt")
