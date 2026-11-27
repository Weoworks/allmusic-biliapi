pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/")
        maven("https://maven.architectury.dev/")
    }
}

rootProject.name = "AllMusicBiliMod"

include(":stubs")
include(":common")
include(":fabric-1.21.4")
include(":fabric-1.21.11")
include(":fabric-26.1")
include(":fabric-26.2")
include(":fabric-26.3")
include(":fabric-1.20.1")
include(":paper-plugin")