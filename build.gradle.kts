buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath(libs.licenseePlugin)
        // The Android Gradle plugin compiles Kotlin by itself. This chooses the version of Kotlin.
        classpath(libs.kotlinGradlePlugin)
    }
}

@Suppress("DSL_SCOPE_VIOLATION")
plugins {
    alias(libs.plugins.androidApp) apply false
    alias(libs.plugins.androidTest) apply false
    alias(libs.plugins.kotlinPluginCompose) apply false
    alias(libs.plugins.ktlint)
}

tasks.register("clean", Delete::class) {
    delete(rootProject.buildDir)
}
