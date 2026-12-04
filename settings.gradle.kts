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
        google()
        mavenCentral()
    }
}

rootProject.name = "Sagasu"

include(":app")
// Template of the "Sagasu names" helper app that puts your names into the phone's own search.
include(":namepack")
// Test-only app with Japanese-named launcher entries, used to try Sagasu on an emulator.
include(":fixture")
