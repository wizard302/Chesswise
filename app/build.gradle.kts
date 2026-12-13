import java.io.File

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Release signing credentials live outside the project — in the user-global
// ~/.gradle/gradle.properties, never in the repo:
//   chesswise.signing.storeFile / .storePassword / .keyAlias / .keyPassword
// When they are absent — other machines, CI — release builds fall back to debug
// signing so the build still works.
val signingStoreFile = (findProperty("chesswise.signing.storeFile") as String?)
    ?.trim()
    ?.replaceFirst(Regex("^~"), System.getProperty("user.home"))
    ?.let(::File)
    ?.takeIf { it.isFile }
val signingStorePassword = (findProperty("chesswise.signing.storePassword") as String?)?.takeIf { it.isNotBlank() }
val signingKeyAlias = (findProperty("chesswise.signing.keyAlias") as String?)?.takeIf { it.isNotBlank() }
val signingKeyPassword = (findProperty("chesswise.signing.keyPassword") as String?)?.takeIf { it.isNotBlank() }
// All four must be present — a half-configured keystore would fail mid-build.
val hasReleaseSigning =
    signingStoreFile != null && signingStorePassword != null && signingKeyAlias != null && signingKeyPassword != null

android {
    namespace = "io.github.wizard302.chesswise"
    compileSdk = 37
    // For stripping the native libraries of the engine modules when packaging.
    ndkVersion = "30.0.16248370"

    defaultConfig {
        applicationId = "io.github.wizard302.chesswise"
        minSdk = 26
        targetSdk = 37
        versionCode = 300
        versionName = "0.3.0"
    }

    androidResources {
        // The app's languages; also generates the per-app language list for system settings.
        localeFilters += listOf("en", "ru")
        generateLocaleConfig = true
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = signingStoreFile
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
                enableV3Signing = true
                enableV4Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    packaging {
        // Engines are executables shipped as native libraries; they must be unpacked onto
        // the device to be started as processes.
        jniLibs.useLegacyPackaging = true
    }
    testOptions {
        // Android stubs (SystemClock, …) return defaults instead of throwing in JVM unit tests.
        unitTests.isReturnDefaultValues = true
        // Screen tests render real layouts on the JVM (Robolectric) and save them as images
        // under build/outputs/roborazzi.
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("roborazzi.test.record", "true")
            // Maia's C++ code built for this machine, for the tests that run a tiny network.
            it.dependsOn(":engines:maia:buildMaiaHost")
            it.systemProperty("chesswise.maia.library", rootProject.file("engines/maia/build/maia-host/libmaia.so").absolutePath)
            // Robolectric reaches into JDK internals to emulate Android's shared memory.
            it.jvmArgs(
                "--add-opens=java.base/java.io=ALL-UNNAMED",
                "--add-exports=java.base/jdk.internal.access=ALL-UNNAMED",
            )
        }
    }
}

room {
    // Every version of the database schema is kept in the repository, for writing migrations.
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(project(":core:analysis"))
    implementation(project(":core:openings"))
    implementation(project(":core:puzzles"))
    implementation(project(":core:chess"))
    implementation(project(":core:ui"))
    implementation(project(":engines:cuckoo"))
    implementation(project(":engines:maia"))
    implementation(project(":engines:stockfish"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
