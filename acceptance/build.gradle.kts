import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Acceptance tests: drive the app the way a person does, on an emulator with Google Play.
// They run against the "acceptance" build type of :app, which is the release build signed with
// the debug key. See "Acceptance tests" in README.md.
plugins {
    alias(libs.plugins.androidTest)
    alias(libs.plugins.kotlinAndroid)
    alias(libs.plugins.ktlint)
}

android {
    namespace = "com.nagopy.android.aplin.acceptance"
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
    // The same tests run against both variants. src/play and src/foss hold what only one of them does.
    flavorDimensions += "distribution"
    productFlavors {
        create("play") { dimension = "distribution" }
        create("foss") { dimension = "distribution" }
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
