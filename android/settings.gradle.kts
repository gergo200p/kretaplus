pluginManagement {
    // (plugin versions live in the root build.gradle.kts buildscript block)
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
rootProject.name = "KretaPlus"
include(":kretakit")
// The Android app needs the Android SDK and Google's Maven; -Pcore-only builds just the logic module.
if (!providers.gradleProperty("core-only").isPresent) include(":app")
