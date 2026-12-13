import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Builds the opening assets: move statistics from the Lichess database and the courses.
// A desktop tool; nothing of it goes into the app. See README.md beside this file.
plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

application {
    applicationName = "opening-builder"
    mainClass = "io.github.wizard302.chesswise.tools.openings.MainKt"
    applicationDefaultJvmArgs = listOf("-Xmx8g")
}

dependencies {
    implementation(project(":core:openings"))
    implementation(project(":core:engine"))
}
