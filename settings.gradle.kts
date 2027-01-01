pluginManagement {
    repositories {
        google()
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "sekera"
include(":core", ":sync", ":shared", ":android", ":web")
project(":web").projectDir = file("web/app")
