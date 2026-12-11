// Plugins come from the buildscript classpath so the Android Gradle Plugin (Google's Maven) is only
// needed when the app itself is built; `-Pcore-only` builds and tests the pure-Kotlin core alone.
buildscript {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.2.21")
        classpath("org.jetbrains.kotlin:kotlin-serialization:2.2.21")
        if (!hasProperty("core-only")) {
            classpath("com.android.tools.build:gradle:8.11.1")
            classpath("org.jetbrains.kotlin:compose-compiler-gradle-plugin:2.2.21")
            classpath("app.cash.paparazzi:paparazzi-gradle-plugin:1.3.5")
        }
    }
}
