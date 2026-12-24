pluginManagement {
    repositories {
        google {
            content {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            content {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "musicfusion-m1.3"

include(":apps:androidApp")
include(":apps:desktopApp")
include(":shared:core:model")
include(":shared:core:security")
include(":shared:core:logging")
include(":shared:auth")
include(":shared:network")
include(":shared:platform")
include(":shared:playback:api")
include(":shared:playback:core")
include(":shared:playback:android")
include(":shared:playback:windows")
include(":shared:ui")
include(":shared:sync")
include(":shared:watch")
include(":apps:watchApp")
include(":third_party:lyrickt")
