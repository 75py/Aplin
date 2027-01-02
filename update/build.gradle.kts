import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Tests of an update: use the version that is on Google Play now, install the new one over it, and look what is left.
// Both are the "acceptance" build type of :app, which is the release build signed with the debug key, a key for tests.
// See "Tests of an update" in README.md. The tests of a fresh install are in acceptance/.
plugins {
    alias(libs.plugins.androidTest)
    alias(libs.plugins.ktlint)
}

android {
    namespace = "com.nagopy.android.aplin.update"
    compileSdk =
        libs.versions.compileSdk
            .get()
            .toInt()
    defaultConfig {
        minSdk =
            libs.versions.minSdk
                .get()
                .toInt()
        targetSdk =
            libs.versions.targetSdk
                .get()
                .toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // Only the Google Play version, which most people have. Both keep their settings with the same code.
    flavorDimensions += "distribution"
    productFlavors {
        create("play") { dimension = "distribution" }
    }
    buildTypes {
        create("acceptance") {
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.toVersion(libs.versions.javaVersion.get())
        targetCompatibility = JavaVersion.toVersion(libs.versions.javaVersion.get())
    }
    targetProjectPath = ":app"
    // Run the tests in their own process, so the app under test is untouched.
    experimentalProperties["android.experimental.self-instrumenting"] = true
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.fromTarget(libs.versions.javaVersion.get()))
    }
}

androidComponents {
    beforeVariants(selector().all()) {
        it.enable = it.buildType == "acceptance"
    }
}

dependencies {
    implementation(libs.androidxTestRunner)
    implementation(libs.androidxTestExtJunit)
    implementation(libs.androidxTestUiautomator)
}
